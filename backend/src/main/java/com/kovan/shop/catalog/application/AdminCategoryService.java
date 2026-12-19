package com.kovan.shop.catalog.application;

import static com.kovan.shop.catalog.application.AdminWrites.state;

import com.kovan.shop.catalog.CatalogAdminAction.Action;
import com.kovan.shop.catalog.CatalogAdminAction.EntityType;
import com.kovan.shop.catalog.application.AdminCommands.CategoryCommand;
import com.kovan.shop.catalog.application.AdminCommands.CategoryTexts;
import com.kovan.shop.catalog.application.AdminViews.AdminCategoryView;
import com.kovan.shop.catalog.domain.Category;
import com.kovan.shop.catalog.domain.CategoryTranslation;
import com.kovan.shop.catalog.infrastructure.CategoryRepository;
import com.kovan.shop.catalog.infrastructure.ProductRepository;
import com.kovan.shop.catalog.infrastructure.StorefrontQueries;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.FieldValidationException;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.identity.IdentityApi;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Category management (spec F2 §6). Slugs are unique per locale (409 CATEGORY_SLUG_TAKEN, also when a concurrent request
 * wins the unique key); a category with products, even inactive ones, cannot be deleted (409 CATEGORY_NOT_EMPTY).
 * Every write publishes a CatalogAdminAction.
 */
@Service
public class AdminCategoryService {

    /** errors[].code of a translations map without tr (spec §6.1); the request validation already catches it. */
    static final String LOCALE_UNSUPPORTED = "LOCALE_UNSUPPORTED";

    private static final Logger log = LoggerFactory.getLogger(AdminCategoryService.class);

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final AdminWrites writes;
    private final IdentityApi identity;
    private final Clock clock;

    AdminCategoryService(
            CategoryRepository categories,
            ProductRepository products,
            AdminWrites writes,
            IdentityApi identity,
            Clock clock) {
        this.categories = categories;
        this.products = products;
        this.writes = writes;
        this.identity = identity;
        this.clock = clock;
    }

    /** All categories by sortOrder, inactive ones included. */
    @Transactional(readOnly = true)
    public List<AdminCategoryView> list() {
        Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : products.countPerCategory()) {
            counts.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return categories.findAllWithTranslations().stream()
                .map(category -> AdminCategoryView.of(category, counts.getOrDefault(category.getId(), 0L)))
                .toList();
    }

    @Transactional
    public AdminCategoryView create(UUID actor, CategoryCommand command) {
        requireTr(command);
        for (Map.Entry<String, CategoryTexts> texts : command.translations().entrySet()) {
            if (categories.existsSlug(texts.getKey(), texts.getValue().slug())) {
                throw AdminWrites.conflict(ErrorCodes.CATEGORY_SLUG_TAKEN);
            }
        }
        Instant now = AdminWrites.now(clock);
        Category category = new Category(command.sortOrder(), command.active(), now);
        translate(category, command, now);
        try {
            categories.saveAndFlush(category);
        } catch (DataIntegrityViolationException ex) {
            throw AdminWrites.translate(ex);
        }
        writes.publish(
                actor,
                Action.CATEGORY_CREATED,
                EntityType.CATEGORY,
                category.getId(),
                AdminLabels.of(category),
                null,
                snapshot(category));
        log.info("Category {} created by {}", category.getId(), actor);
        return AdminCategoryView.of(category, 0);
    }

    @Transactional
    public AdminCategoryView update(UUID actor, UUID categoryId, CategoryCommand command, long version) {
        requireTr(command);
        Category category = categories.findById(categoryId).orElseThrow(AdminWrites::notFound);
        AdminWrites.checkVersion(category.getVersion(), version);
        for (Map.Entry<String, CategoryTexts> texts : command.translations().entrySet()) {
            if (categories.existsSlugOfOther(texts.getKey(), texts.getValue().slug(), categoryId)) {
                throw AdminWrites.conflict(ErrorCodes.CATEGORY_SLUG_TAKEN);
            }
        }
        Map<String, Object> before = snapshot(category);
        Instant now = AdminWrites.now(clock);
        category.update(command.sortOrder(), command.active(), now);
        translate(category, command, now);
        try {
            categories.flush();
        } catch (DataIntegrityViolationException ex) {
            throw AdminWrites.translate(ex);
        }
        writes.publish(
                actor,
                Action.CATEGORY_UPDATED,
                EntityType.CATEGORY,
                categoryId,
                AdminLabels.of(category),
                before,
                snapshot(category));
        log.info("Category {} updated by {}", categoryId, actor);
        return AdminCategoryView.of(category, products.countByCategory(categoryId));
    }

    /**
     * Only an empty category; its translations go with it. Cannot be undone, so the token alone is not enough.
     *
     * @throws DomainException 401 or 403 if the admin may not do this any more, see {@link IdentityApi#requirePermission}
     */
    @Transactional
    public void delete(UUID actor, UUID categoryId) {
        identity.requirePermission(actor, Permissions.CATALOG_WRITE);
        Category category = categories.findById(categoryId).orElseThrow(AdminWrites::notFound);
        if (products.countByCategory(categoryId) > 0) {
            throw AdminWrites.conflict(ErrorCodes.CATEGORY_NOT_EMPTY);
        }
        Map<String, Object> before = snapshot(category);
        String label = AdminLabels.of(category);
        categories.delete(category);
        try {
            categories.flush();
        } catch (DataIntegrityViolationException ex) {
            throw AdminWrites.translateCategoryDelete(ex);
        }
        writes.publish(actor, Action.CATEGORY_DELETED, EntityType.CATEGORY, categoryId, label, before, null);
        log.info("Category {} deleted by {}", categoryId, actor);
    }

    private static void requireTr(CategoryCommand command) {
        if (!command.translations().containsKey(StorefrontQueries.LOCALE)) {
            throw new FieldValidationException("translations", LOCALE_UNSUPPORTED);
        }
    }

    private static void translate(Category category, CategoryCommand command, Instant now) {
        command.translations()
                .forEach((locale, texts) ->
                        category.translate(locale, texts.slug(), texts.name(), texts.description(), now));
    }

    private static Map<String, Object> snapshot(Category category) {
        CategoryTranslation tr = category.translation(StorefrontQueries.LOCALE).orElse(null);
        return state(
                "sortOrder", category.getSortOrder(),
                "isActive", category.isActive(),
                "slug", tr == null ? null : tr.getSlug(),
                "name", tr == null ? null : tr.getName(),
                "description", tr == null ? null : tr.getDescription());
    }
}
