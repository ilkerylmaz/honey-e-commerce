package com.kovan.archfixtures.api;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Violation: an admin handler without @PreAuthorize (the class-level mapping puts it under /api/v1/admin). */
@RestController
@RequestMapping("/api/v1/admin/things")
public class UnprotectedAdminController {

    @GetMapping
    public String list() {
        return "";
    }

    @PostMapping
    @PreAuthorize("hasAuthority('catalog:write')")
    public String create() {
        return "";
    }
}
