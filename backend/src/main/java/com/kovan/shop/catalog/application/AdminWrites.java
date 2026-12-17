package com.kovan.shop.catalog.application;

import com.kovan.shop.catalog.CatalogAdminAction;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.FieldValidationException;
import com.kovan.shop.common.infrastructure.persistence.ConstraintViolations;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * What every admin catalog write shares (spec F2 §3 "Eşzamanlı düzenleme", §6.1, §8): the version check, turning a lost
 * unique-key race into the same 409 as the pre-check, and the {@link CatalogAdminAction} event.
 */
@Component
class AdminWrites {

    /** Unique keys of V8 and the error each one means (spec §6.1). */
    private static final Map<String, String> UNIQUE_KEYS = Map.of(
            "category_translations_locale_slug_uk", ErrorCodes.CATEGORY_SLUG_TAKEN,
            "product_translations_locale_slug_uk", ErrorCodes.PRODUCT_SLUG_TAKEN,
            "product_variants_sku_uk", ErrorCodes.SKU_TAKEN,
            "product_variants_size_uk", ErrorCodes.VARIANT_DUPLICATE);

    /** products → categories. What a violation means depends on the write, so the caller picks the translation. */
    static final String CATEGORY_FK = "products_category_fk";

    private final ApplicationEventPublisher events;

    AdminWrites(ApplicationEventPublisher events) {
        this.events = events;
    }

    /**
     * "Now" at the database's precision (timestamptz keeps microseconds), so that a write's response shows the same
     * createdAt / updatedAt as a later read.
     */
    static Instant now(Clock clock) {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    /** The client edited what it read; anything else is 409 CONCURRENT_MODIFICATION. */
    static void checkVersion(long current, long sent) {
        if (current != sent) {
            throw conflict(ErrorCodes.CONCURRENT_MODIFICATION);
        }
    }

    static DomainException conflict(String code) {
        return new DomainException(code, HttpStatus.CONFLICT);
    }

    static DomainException notFound() {
        return new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
    }

    /**
     * The database caught what the pre-check could not see (a concurrent request): the same 409 as the pre-check for a
     * unique key. Any other integrity failure, the category foreign key included, is returned as it is.
     */
    static RuntimeException translate(DataIntegrityViolationException ex) {
        for (Map.Entry<String, String> key : UNIQUE_KEYS.entrySet()) {
            if (ConstraintViolations.violates(ex, key.getKey())) {
                return conflict(key.getValue());
            }
        }
        return ex;
    }

    /**
     * Product create or update: the category was deleted after the pre-check found it, so the request names no
     * category, the same field error as the pre-check ({@code categoryId} / CATEGORY_NOT_FOUND).
     */
    static RuntimeException translateProductWrite(DataIntegrityViolationException ex) {
        if (ConstraintViolations.violates(ex, CATEGORY_FK)) {
            return new FieldValidationException("categoryId", AdminProductService.CATEGORY_NOT_FOUND);
        }
        return translate(ex);
    }

    /**
     * Category delete: a product was added after the pre-check counted none, so the category is not empty, the same
     * 409 CATEGORY_NOT_EMPTY as the pre-check.
     */
    static RuntimeException translateCategoryDelete(DataIntegrityViolationException ex) {
        if (ConstraintViolations.violates(ex, CATEGORY_FK)) {
            return conflict(ErrorCodes.CATEGORY_NOT_EMPTY);
        }
        return translate(ex);
    }

    void publish(
            UUID actor,
            CatalogAdminAction.Action action,
            CatalogAdminAction.EntityType entityType,
            UUID entityId,
            String entityLabel,
            Map<String, Object> before,
            Map<String, Object> after) {
        events.publishEvent(new CatalogAdminAction(actor, action, entityType, entityId, entityLabel, before, after));
    }

    /**
     * Event state from alternating keys and values. Null values are left out (the event's maps cannot hold null);
     * enums become their names, money a two-decimal string (ADR-0006), UUIDs strings.
     */
    static Map<String, Object> state(Object... keysAndValues) {
        Map<String, Object> state = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            Object value = keysAndValues[i + 1];
            if (value != null) {
                state.put((String) keysAndValues[i], jsonFriendly(value));
            }
        }
        return state;
    }

    private static Object jsonFriendly(Object value) {
        return switch (value) {
            case BigDecimal money -> money.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
            case Enum<?> constant -> constant.name();
            case UUID id -> id.toString();
            default -> value;
        };
    }
}
