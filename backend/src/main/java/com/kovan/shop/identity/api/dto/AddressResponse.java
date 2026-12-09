package com.kovan.shop.identity.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kovan.shop.identity.application.AddressView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** An address with its district and province (spec §6 "Adres"). */
public record AddressResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String fullName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String phone,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int districtId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String districtName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int cityId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String cityName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String addressLine,
        String postalCode,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @JsonProperty("isDefault")
        boolean isDefault) {

    public static AddressResponse of(AddressView view) {
        return new AddressResponse(
                view.id(),
                view.title(),
                view.fullName(),
                view.phone(),
                view.districtId(),
                view.districtName(),
                view.cityId(),
                view.cityName(),
                view.addressLine(),
                view.postalCode(),
                view.isDefault());
    }

    @Override
    public String toString() {
        return "AddressResponse[id=" + id + "]";
    }
}
