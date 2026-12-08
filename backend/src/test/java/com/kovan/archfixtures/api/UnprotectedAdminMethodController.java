package com.kovan.archfixtures.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Violation: an admin handler without @PreAuthorize (the method-level mapping puts it under /api/v1/admin). */
@RestController
public class UnprotectedAdminMethodController {

    @GetMapping(path = "/api/v1/admin/reports")
    public String reports() {
        return "";
    }
}
