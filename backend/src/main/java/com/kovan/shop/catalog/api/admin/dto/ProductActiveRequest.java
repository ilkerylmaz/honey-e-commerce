package com.kovan.shop.catalog.api.admin.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** PATCH /admin/products/{id}/active (spec §6). */
public record ProductActiveRequest(
        @NotNull @JsonProperty("isActive") Boolean isActive,

        @Schema(description = "Version that was read; a mismatch is 409 CONCURRENT_MODIFICATION") @NotNull
        Long version) {}
