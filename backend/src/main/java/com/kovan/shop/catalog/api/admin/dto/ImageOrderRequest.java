package com.kovan.shop.catalog.api.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** PUT /admin/products/{id}/images/order (spec §6). */
public record ImageOrderRequest(
        @Schema(description = "Every image of the product, each once, cover first; otherwise 400")
        @NotEmpty
        @Size(max = 8)
        List<@NotNull UUID> imageIds) {}
