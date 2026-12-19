package com.kovan.shop;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test code only: stand-ins for endpoints of later phases (spec §10 criterion 29). Top-level, because Spring Boot's test
 * scanning skips classes nested in test classes; it is therefore present in every integration test context. The
 * architecture rules only check production code, so the unannotated admin probe is allowed here on purpose.
 */
@RestController
public class TestProbeController {

    public static final String ADMIN = "/api/v1/admin/test-probe";
    /** An admin endpoint that forgot @PreAuthorize: the URL rule in SecurityConfig must still keep customers out. */
    public static final String ADMIN_UNANNOTATED = "/api/v1/admin/test-unannotated";
    /** An ordinary authenticated endpoint without annotations. */
    public static final String AUTHENTICATED = "/api/v1/test-probe";

    /** Fails in a way nobody expected. */
    public static final String FAILING = "/api/v1/test-failure";

    @GetMapping(ADMIN)
    @PreAuthorize("hasAuthority('dashboard:read')")
    String admin() {
        return "ok";
    }

    @GetMapping(ADMIN_UNANNOTATED)
    String adminUnannotated() {
        return "ok";
    }

    @GetMapping(FAILING)
    String failing() {
        throw new IllegalStateException("test failure");
    }

    @GetMapping(AUTHENTICATED)
    String authenticated() {
        return "ok";
    }
}
