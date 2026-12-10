package com.kovan.shop.catalog;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * An admin changed catalog content (spec F2 §8). Published inside the writing transaction after the change; the audit
 * module will listen in Faz 5, until then nothing does.
 *
 * <p>{@code before} and {@code after} hold only the fields that matter for the action, with JSON friendly values
 * (strings, numbers, booleans; money as a string), e.g. {@code {"stockQuantity": 12}} → {@code {"stockQuantity": 40}}
 * for {@link Action#VARIANT_STOCK_CHANGED}. Either is empty, never null, when there is no such state (creation,
 * deletion). No secrets exist in the catalog, so the maps may be stored as they are.
 *
 * @param actorUserId the admin, from the access token's subject
 * @param entityId the id of the changed category, product, variant or image
 */
public record CatalogAdminAction(
        UUID actorUserId,
        Action action,
        EntityType entityType,
        UUID entityId,
        Map<String, Object> before,
        Map<String, Object> after) {

    public CatalogAdminAction {
        Objects.requireNonNull(actorUserId, "actorUserId");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(entityType, "entityType");
        Objects.requireNonNull(entityId, "entityId");
        before = before == null ? Map.of() : Map.copyOf(before);
        after = after == null ? Map.of() : Map.copyOf(after);
    }

    public enum Action {
        CATEGORY_CREATED,
        CATEGORY_UPDATED,
        CATEGORY_DELETED,
        PRODUCT_CREATED,
        PRODUCT_UPDATED,
        PRODUCT_ACTIVATED,
        PRODUCT_DEACTIVATED,
        VARIANT_CREATED,
        VARIANT_UPDATED,
        VARIANT_STOCK_CHANGED,
        IMAGE_ADDED,
        IMAGE_UPDATED,
        IMAGE_REORDERED,
        IMAGE_DELETED
    }

    public enum EntityType {
        CATEGORY,
        PRODUCT,
        VARIANT,
        IMAGE
    }
}
