package com.kovan.shop.common.domain;

import java.util.Map;
import java.util.UUID;

/**
 * An admin changed something (spec F5 §5.5). A module publishes its own implementation as an event, inside the writing
 * transaction and after the change; the audit module stores every one of them in that transaction, so the change and its
 * log exist together or not at all.
 *
 * <p>Nothing here may be personal data or secret (names, e-mail and postal addresses, phone numbers, the reason of a ban
 * or a refund): the log keeps it for good.
 */
public interface AdminAction {

    /** The admin, from the access token's subject. */
    UUID actorUserId();

    /** Stored by name, at most 60 characters: do not rename a constant. */
    Enum<?> action();

    /** Stored by name, at most 40 characters: do not rename a constant. */
    Enum<?> entityType();

    UUID entityId();

    /** What an admin knows the entity by, e.g. a product's name or an order's number. Null for a user. */
    String entityLabel();

    /**
     * The state before, with JSON friendly values: strings, numbers, booleans, lists of them; money as a string. Empty,
     * never null, if there was none. Fields that are the same in {@link #after} may be included, they are not stored. If
     * all of them are the same, nothing has changed and nothing is stored.
     */
    Map<String, Object> before();

    /** The state after, like {@link #before}. */
    Map<String, Object> after();
}
