package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.application.Place;
import io.swagger.v3.oas.annotations.media.Schema;

/** A province or district. */
public record PlaceResponse(
        @Schema(description = "Province: licence plate code", requiredMode = Schema.RequiredMode.REQUIRED)
        int id,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name) {

    public static PlaceResponse of(Place place) {
        return new PlaceResponse(place.id(), place.name());
    }
}
