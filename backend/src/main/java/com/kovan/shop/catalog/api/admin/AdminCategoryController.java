package com.kovan.shop.catalog.api.admin;

import com.kovan.shop.catalog.api.admin.dto.AdminCategoryResponse;
import com.kovan.shop.catalog.api.admin.dto.CategoryCreateRequest;
import com.kovan.shop.catalog.api.admin.dto.CategoryUpdateRequest;
import com.kovan.shop.catalog.application.AdminCategoryService;
import com.kovan.shop.common.api.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Category management (spec F2 §6). Inactive categories are included. */
@RestController
@RequestMapping(AdminCategoryController.PATH)
@PreAuthorize(AdminCatalogPaths.CATALOG_WRITE)
@Tag(name = AdminCatalogPaths.TAG)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class AdminCategoryController {

    static final String PATH = AdminCatalogPaths.ADMIN + "/categories";

    private final AdminCategoryService categories;

    AdminCategoryController(AdminCategoryService categories) {
        this.categories = categories;
    }

    @Operation(summary = "List all categories", description = "Inactive ones included, by sortOrder.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @GetMapping
    List<AdminCategoryResponse> adminListCategories() {
        return categories.list().stream().map(AdminMapping::category).toList();
    }

    @Operation(summary = "Create a category")
    @ApiResponse(responseCode = "201", description = "Created, with Location")
    @ApiResponse(
            responseCode = "400",
            description = "VALIDATION_FAILED (translations other than tr: LOCALE_UNSUPPORTED)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "409", description = "CATEGORY_SLUG_TAKEN")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<AdminCategoryResponse> adminCreateCategory(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody CategoryCreateRequest request) {
        AdminCategoryResponse created = AdminMapping.category(categories.create(
                AdminActor.userId(principal),
                AdminMapping.categoryCommand(request.sortOrder(), request.isActive(), request.translations())));
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @Operation(summary = "Update a category")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(
            responseCode = "400",
            description = "VALIDATION_FAILED (translations other than tr: LOCALE_UNSUPPORTED)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "CATEGORY_SLUG_TAKEN, CONCURRENT_MODIFICATION")
    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    AdminCategoryResponse adminUpdateCategory(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable UUID id,
            @Valid @RequestBody CategoryUpdateRequest request) {
        return AdminMapping.category(categories.update(
                AdminActor.userId(principal),
                id,
                AdminMapping.categoryCommand(request.sortOrder(), request.isActive(), request.translations()),
                request.version()));
    }

    @Operation(
            summary = "Delete a category",
            description = "Only an empty category; one with products, even inactive ones, can only be deactivated.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "CATEGORY_NOT_EMPTY")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void adminDeleteCategory(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        categories.delete(AdminActor.userId(principal), id);
    }
}
