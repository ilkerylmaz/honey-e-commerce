package com.kovan.shop.catalog.api.admin.dto;

import com.kovan.shop.catalog.domain.AdminProductStatus;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Query of GET /admin/products (spec §6). Newest first. {@code q} is trimmed; blank counts as none. */
public record AdminProductSearchParams(
        @Parameter(description = "Part of the name or SKU") @Size(max = 100)
        String q,

        @Parameter(description = "Category id") UUID category,
        @Parameter(description = "Default all") AdminProductStatus status,

        @Parameter(description = "0-1000; default 0") @Min(0) @Max(MAX_PAGE)
        Integer page,

        @Parameter(description = "1-100; default 20") @Min(1) @Max(MAX_SIZE)
        Integer size) {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;
    public static final int MAX_PAGE = 1000;

    public AdminProductSearchParams {
        q = Texts.stripToNull(q);
    }
}
