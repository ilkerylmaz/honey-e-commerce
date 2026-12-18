package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.domain.AdminOrderFilter;
import com.kovan.shop.ordering.domain.OrderStatus;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;

/** Query of GET /admin/orders (spec F5 §5.1). {@code q} is trimmed; blank counts as none. */
public record AdminOrderListParams(
        @Parameter(description = "Any of these; default all but the orders closed without a payment") @Size(max = 20)
        List<OrderStatus> status,

        @Parameter(description = "First day, in Istanbul") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate from,

        @Parameter(description = "Last day, included") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate to,

        @Parameter(description = "The customer") UUID userId,

        @Parameter(description = "true for only those with an open refund; default all")
        Boolean refundOpen,

        @Parameter(description = "Part of the order number or of the recipient's name")
        @Size(min = 2, max = 100)
        @Pattern(regexp = CheckoutRequest.PLAIN_TEXT)
        String q,

        @Parameter(description = "0-1000; default 0") @Min(0) @Max(MAX_PAGE)
        Integer page,

        @Parameter(description = "1-100; default 20") @Min(1) @Max(MAX_SIZE)
        Integer size) {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;
    public static final int MAX_PAGE = 1000;

    public AdminOrderListParams {
        q = q == null || q.isBlank() ? null : q.strip();
    }

    /** Only after validation. */
    public AdminOrderFilter toFilter() {
        Set<OrderStatus> statuses = EnumSet.noneOf(OrderStatus.class);
        if (status != null) {
            status.stream().filter(Objects::nonNull).forEach(statuses::add);
        }
        return new AdminOrderFilter(statuses, from, to, userId, Boolean.TRUE.equals(refundOpen), q);
    }

    public int pageOrDefault() {
        return page == null ? 0 : page;
    }

    public int sizeOrDefault() {
        return size == null ? DEFAULT_SIZE : size;
    }

    /** The searched text is usually a name. */
    @Override
    public String toString() {
        return "AdminOrderListParams[personal data omitted]";
    }
}
