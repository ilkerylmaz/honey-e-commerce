package com.kovan.shop.catalog.application.image;

import com.kovan.shop.catalog.CatalogAdminAction;
import com.kovan.shop.catalog.CatalogAdminAction.Action;
import com.kovan.shop.catalog.CatalogAdminAction.EntityType;
import com.kovan.shop.catalog.application.AdminLabels;
import com.kovan.shop.catalog.application.ImageView;
import com.kovan.shop.catalog.domain.Product;
import com.kovan.shop.catalog.domain.ProductImage;
import com.kovan.shop.catalog.infrastructure.ProductImageRepository;
import com.kovan.shop.catalog.infrastructure.ProductRepository;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.FieldValidationException;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.identity.IdentityApi;
import com.kovan.shop.storage.FileStorage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Product images (spec F2 §3 "Görsel", §6, §6.1).
 *
 * <ul>
 *   <li>At most {@link #MAX_IMAGES} per product, {@link #MAX_BYTES} per file, JPEG / PNG / WebP judged by the bytes.
 *   <li>Positions are dense, 0 is the cover. A new image goes to the end; a deletion closes the gap.
 *   <li>Storage keys are {@code products/<productId>/<random uuid>.<ext>}: the uploaded file name never reaches them.
 *   <li>The file and the row stay in step: an upload whose transaction rolls back deletes its file, a deleted row's file
 *       is removed after commit. If that removal fails the row stays deleted and the key is logged (spec §6).
 *   <li>The file is stored outside any transaction ({@link #upload}), so no connection or lock waits for the storage.
 * </ul>
 *
 * Every database write locks the product row first, then publishes a {@link CatalogAdminAction}. The product's own
 * {@code version} is not touched, so image edits never make the admin's product form stale.
 */
@Service
public class ProductImageService {

    public static final int MAX_IMAGES = 8;

    /** 5 MB, the same unit as {@code spring.servlet.multipart.max-file-size: 5MB}. */
    public static final long MAX_BYTES = 5L * 1024 * 1024;

    /** errors[].code of a reorder request whose ids are not exactly the product's images. */
    public static final String IMAGE_ORDER_MISMATCH = "IMAGE_ORDER_MISMATCH";

    static final String FILE_FIELD = "file";
    static final String IMAGE_IDS_FIELD = "imageIds";

    private static final Logger log = LoggerFactory.getLogger(ProductImageService.class);

    private final ProductImageRepository images;
    private final ProductRepository products;
    private final FileStorage storage;
    private final IdentityApi identity;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    ProductImageService(
            ProductImageRepository images,
            ProductRepository products,
            FileStorage storage,
            IdentityApi identity,
            ApplicationEventPublisher events,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.images = images;
        this.products = products;
        this.storage = storage;
        this.identity = identity;
        this.events = events;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * Not transactional on purpose: the file is checked and stored first, without a database connection or row lock,
     * because storing may be a slow network call (Supabase). Only then does a short transaction lock the product,
     * check the limit again (another upload may have won the race) and insert the row.
     *
     * <p>If the transaction rolls back, or never starts, the stored file is deleted again. If its outcome is unknown
     * (the commit failed half way), the file is kept and its key logged: the row may exist. A failed store is also
     * followed by a delete, because the file may exist although the response was lost.
     */
    public ImageView upload(UUID actorUserId, UUID productId, ImageUploadCommand command) {
        // Cheap checks first, none of them holds a lock; the transaction below repeats what can change.
        if (!products.existsById(productId)) {
            throw notFound();
        }
        if (command.size() <= 0) {
            throw new FieldValidationException(FILE_FIELD, "NotEmpty");
        }
        if (command.size() > MAX_BYTES) {
            throw new DomainException(ErrorCodes.IMAGE_TOO_LARGE, HttpStatus.CONTENT_TOO_LARGE);
        }
        ImageType type = ImageType.detect(header(command)).orElseThrow(() -> {
            log.info("Image refused for product {}: unsupported content", productId);
            return new DomainException(ErrorCodes.IMAGE_UNSUPPORTED_TYPE, HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        });
        checkLimit(productId, images.countOfProduct(productId));

        String key = ImageKeys.newKey(productId, type);
        store(key, command, type);

        AtomicBoolean cleanupRegistered = new AtomicBoolean();
        try {
            return transaction.execute(status -> {
                deleteFileUnlessCommitted(key);
                cleanupRegistered.set(true);
                return insert(actorUserId, productId, key, command.altText());
            });
        } catch (RuntimeException ex) {
            if (!cleanupRegistered.get()) {
                // No transaction began (e.g. no database connection), so no synchronization will clean up.
                deleteFile(key, "after its transaction could not start");
            }
            throw ex;
        }
    }

    private void store(String key, ImageUploadCommand command, ImageType type) {
        try (InputStream content = command.content().getInputStream()) {
            storage.put(key, content, command.size(), type.mediaType());
        } catch (IOException | RuntimeException ex) {
            deleteFile(key, "after a failed upload");
            if (ex instanceof IOException io) {
                throw new UncheckedIOException("Could not read the upload for " + key, io);
            }
            throw (RuntimeException) ex;
        }
    }

    private ImageView insert(UUID actorUserId, UUID productId, String key, String altText) {
        lockProduct(productId);
        long count = images.countOfProduct(productId);
        checkLimit(productId, count);
        ProductImage image = images.saveAndFlush(
                ProductImage.of(products.getReferenceById(productId), key, altText, (int) count, clock.instant()));
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("productId", productId.toString());
        after.put("storageKey", key);
        after.put("sortOrder", image.getSortOrder());
        putIfPresent(after, "altText", image.getAltText());
        publish(actorUserId, Action.IMAGE_ADDED, EntityType.IMAGE, image.getId(), image.getProduct(), Map.of(), after);
        log.info("Image {} added to product {} at position {}", image.getId(), productId, count);
        return ImageView.of(image, storage);
    }

    private static void checkLimit(UUID productId, long count) {
        if (count >= MAX_IMAGES) {
            log.info("Image refused for product {}: it has {} images", productId, count);
            throw new DomainException(ErrorCodes.IMAGE_LIMIT_REACHED, HttpStatus.CONFLICT);
        }
    }

    /**
     * @param imageIds every image of the product exactly once, cover first; anything else is 400 with
     *     {@link #IMAGE_ORDER_MISMATCH} on {@code imageIds}
     * @return the images in their new order
     */
    @Transactional
    public List<ImageView> reorder(UUID actorUserId, UUID productId, List<UUID> imageIds) {
        lockProduct(productId);
        List<ProductImage> current = images.findAllOfProduct(productId);
        Map<UUID, ProductImage> byId = current.stream().collect(Collectors.toMap(ProductImage::getId, image -> image));
        Set<UUID> requested = new HashSet<>(imageIds);
        if (requested.size() != imageIds.size() || !requested.equals(byId.keySet())) {
            log.info("Image order refused for product {}: not exactly its images", productId);
            throw new FieldValidationException(IMAGE_IDS_FIELD, IMAGE_ORDER_MISMATCH);
        }
        List<String> before = ids(current);
        List<ProductImage> ordered = imageIds.stream().map(byId::get).toList();
        // Positions may swap: the (product, sort_order) uniqueness is checked at commit.
        for (int position = 0; position < ordered.size(); position++) {
            ordered.get(position).moveTo(position);
        }
        images.flush();
        publish(
                actorUserId,
                Action.IMAGE_REORDERED,
                EntityType.PRODUCT,
                productId,
                products.getReferenceById(productId),
                Map.of("imageIds", before),
                Map.of("imageIds", ids(ordered)));
        log.info("Images of product {} reordered", productId);
        return ordered.stream().map(image -> ImageView.of(image, storage)).toList();
    }

    /** @param altText already trimmed; null clears it */
    @Transactional
    public ImageView changeAltText(UUID actorUserId, UUID imageId, String altText) {
        ProductImage image = lockedImage(imageId);
        String previous = image.getAltText();
        image.changeAltText(altText);
        images.flush();
        Map<String, Object> before = new LinkedHashMap<>();
        putIfPresent(before, "altText", previous);
        Map<String, Object> after = new LinkedHashMap<>();
        putIfPresent(after, "altText", altText);
        publish(actorUserId, Action.IMAGE_UPDATED, EntityType.IMAGE, imageId, image.getProduct(), before, after);
        return ImageView.of(image, storage);
    }

    /**
     * The file does not come back, so the token alone is not enough.
     *
     * @throws DomainException 401 or 403 if the admin may not do this any more, see {@link IdentityApi#requirePermission}
     */
    @Transactional
    public void delete(UUID actorUserId, UUID imageId) {
        identity.requirePermission(actorUserId, Permissions.CATALOG_WRITE);
        ProductImage image = lockedImage(imageId);
        UUID productId = image.getProduct().getId();
        List<ProductImage> remaining = images.findAllOfProduct(productId).stream()
                .filter(other -> !other.getId().equals(imageId))
                .toList();
        images.delete(image);
        for (int position = 0; position < remaining.size(); position++) {
            remaining.get(position).moveTo(position);
        }
        images.flush();
        deleteFileAfterCommit(image.getStorageKey());

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("productId", productId.toString());
        before.put("storageKey", image.getStorageKey());
        before.put("sortOrder", image.getSortOrder());
        putIfPresent(before, "altText", image.getAltText());
        publish(actorUserId, Action.IMAGE_DELETED, EntityType.IMAGE, imageId, image.getProduct(), before, Map.of());
        log.info("Image {} deleted from product {}", imageId, productId);
    }

    private void lockProduct(UUID productId) {
        if (images.lockProduct(productId).isEmpty()) {
            throw new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
        }
    }

    /**
     * Locks the image's product, then loads the image. Looking up the product id does not load the image, so it is
     * read after the lock and a concurrent delete is seen as 404.
     */
    private ProductImage lockedImage(UUID imageId) {
        UUID productId = images.findProductIdOf(imageId).orElseThrow(ProductImageService::notFound);
        lockProduct(productId);
        return images.findById(imageId).orElseThrow(ProductImageService::notFound);
    }

    private static DomainException notFound() {
        return new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
    }

    private static byte[] header(ImageUploadCommand command) {
        try (InputStream content = command.content().getInputStream()) {
            return content.readNBytes(ImageType.HEADER_LENGTH);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read the upload", ex);
        }
    }

    /**
     * The row is part of the transaction, the file is not: after a rollback the file must go too. After an unknown
     * outcome the row may exist, so the file stays and its key is logged.
     */
    private void deleteFileUnlessCommitted(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                switch (status) {
                    case STATUS_ROLLED_BACK -> deleteFile(key, "after a rollback");
                    case STATUS_UNKNOWN -> logUnknownOutcome(key, "an upload");
                    default -> {
                        // Committed: the row refers to the file.
                    }
                }
            }
        });
    }

    /** Only a committed deletion removes the file; after an unknown outcome the row may still exist. */
    private void deleteFileAfterCommit(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                switch (status) {
                    case STATUS_COMMITTED -> deleteFile(key, "after its row was deleted");
                    case STATUS_UNKNOWN -> logUnknownOutcome(key, "a deletion");
                    default -> {
                        // Rolled back: the row and the file are both still there.
                    }
                }
            }
        });
    }

    private static void logUnknownOutcome(String key, String operation) {
        log.warn("Image file {} kept: the transaction of {} ended with an unknown outcome", key, operation);
    }

    /** The row's fate is already decided; a file that cannot be removed is logged for manual cleanup. */
    private void deleteFile(String key, String when) {
        try {
            storage.delete(key);
        } catch (RuntimeException ex) {
            log.warn("Image file {} could not be deleted {}", key, when, ex);
        }
    }

    private void publish(
            UUID actorUserId,
            Action action,
            EntityType entityType,
            UUID entityId,
            Product product,
            Map<String, Object> before,
            Map<String, Object> after) {
        events.publishEvent(new CatalogAdminAction(
                actorUserId, action, entityType, entityId, AdminLabels.of(product), before, after));
    }

    private static List<String> ids(List<ProductImage> list) {
        return list.stream().map(image -> image.getId().toString()).toList();
    }

    private static void putIfPresent(Map<String, Object> map, String key, Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }
}
