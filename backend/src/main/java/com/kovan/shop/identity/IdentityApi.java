package com.kovan.shop.identity;

import com.kovan.shop.common.domain.DomainException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** What identity offers to other modules (ADR-0010, spec F4 §8): the customer of an order and where to send it. */
public interface IdentityApi {

    /**
     * The customer, unchangeable until the caller's transaction ends: deleting or banning the account and changing its
     * profile or addresses wait. Others may read and lock the same customer meanwhile. Comes first in the lock order
     * (spec F4 §5.7); needs a transaction.
     *
     * @throws DomainException 401 AUTH_UNAUTHENTICATED if the account is deleted or unknown, 403 AUTH_ACCOUNT_DISABLED
     *     if it is banned; its access token may still be valid (ADR-0003)
     */
    CustomerAccount lockCustomer(UUID userId);

    /**
     * Whether the account may do this right now. An access token keeps its permissions for up to 15 minutes after the
     * account was banned or lost its role (ADR-0003); admin endpoints that change something ask here first (spec F5 §5).
     *
     * @param permission one of {@link com.kovan.shop.common.domain.Permissions}
     * @throws DomainException 401 AUTH_UNAUTHENTICATED if the account is deleted or unknown, 403 AUTH_ACCOUNT_DISABLED
     *     if it is banned, 403 AUTH_ACCESS_DENIED if none of its roles has the permission any more
     */
    void requirePermission(UUID userId, String permission);

    /** The customer as stored now, a banned one too; empty if the account is deleted or unknown. Locks nothing. */
    Optional<CustomerAccount> findCustomer(UUID userId);

    /** Like {@link #findCustomer} for many accounts at once, in no order; deleted and unknown ones are left out. */
    List<CustomerAccount> findCustomers(Set<UUID> userIds);

    /** The address if it is one of this user's; empty for an unknown one and for another user's. */
    Optional<CustomerAddress> address(UUID userId, UUID addressId);
}
