package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.identity.CustomerAccount;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** Whose order it is, as the account is now. */
public record AdminOrderCustomerResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,

        @Schema(description = "Not every account has a name")
        String firstName,

        String lastName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String email) {

    /** @param customer null for a deleted account */
    static AdminOrderCustomerResponse of(CustomerAccount customer) {
        return customer == null
                ? null
                : new AdminOrderCustomerResponse(
                        customer.id(), customer.firstName(), customer.lastName(), customer.email());
    }

    @Override
    public String toString() {
        return "AdminOrderCustomerResponse[id=" + id + "]";
    }
}
