package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.domain.AdminUserFilter;
import com.kovan.shop.identity.domain.UserStatus;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Query of GET /admin/users (spec F5 §5.4). {@code q} is trimmed; blank counts as none. */
public record AdminUserListParams(
        @Parameter(description = "Default all but the deleted accounts")
        UserStatus status,

        @Parameter(description = "A role's code, e.g. ADMIN") @Size(max = 50) @Pattern(regexp = "[A-Z_]*")
        String role,

        @Parameter(description = "Part of the name or of the e-mail")
        @Size(min = 2, max = 100)
        @Pattern(regexp = AddressRequest.PLAIN_TEXT)
        String q,

        @Parameter(description = "0-1000; default 0") @Min(0) @Max(MAX_PAGE)
        Integer page,

        @Parameter(description = "1-100; default 20") @Min(1) @Max(MAX_SIZE)
        Integer size) {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;
    public static final int MAX_PAGE = 1000;

    public AdminUserListParams {
        role = role == null || role.isEmpty() ? null : role;
        q = q == null || q.isBlank() ? null : q.strip();
    }

    /** Only after validation. */
    public AdminUserFilter toFilter() {
        return new AdminUserFilter(status, role, q);
    }

    public int pageOrDefault() {
        return page == null ? 0 : page;
    }

    public int sizeOrDefault() {
        return size == null ? DEFAULT_SIZE : size;
    }

    /** The searched text is a name or an address. */
    @Override
    public String toString() {
        return "AdminUserListParams[personal data omitted]";
    }
}
