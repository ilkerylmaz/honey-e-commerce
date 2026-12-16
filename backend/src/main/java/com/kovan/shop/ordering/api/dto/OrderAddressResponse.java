package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.domain.OrderAddress;
import io.swagger.v3.oas.annotations.media.Schema;

/** The address as it was when the order was placed. */
public record OrderAddressResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String fullName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String phone,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String cityName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String districtName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String addressLine,
        String postalCode) {

    static OrderAddressResponse of(OrderAddress address) {
        return new OrderAddressResponse(
                address.fullName(),
                address.phone(),
                address.cityName(),
                address.districtName(),
                address.addressLine(),
                address.postalCode());
    }

    @Override
    public String toString() {
        return "OrderAddressResponse[personal data omitted]";
    }
}
