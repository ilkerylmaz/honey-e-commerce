package com.kovan.shop.ordering.api.dto;

import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Query of GET /orders. */
public record OrderListParams(
        @Parameter(description = "0-1000; default 0") @Min(0) @Max(MAX_PAGE)
        Integer page,

        @Parameter(description = "1-50; default 10") @Min(1) @Max(MAX_SIZE)
        Integer size) {

    public static final int DEFAULT_SIZE = 10;
    public static final int MAX_SIZE = 50;
    public static final int MAX_PAGE = 1000;

    public int pageOrDefault() {
        return page == null ? 0 : page;
    }

    public int sizeOrDefault() {
        return size == null ? DEFAULT_SIZE : size;
    }
}
