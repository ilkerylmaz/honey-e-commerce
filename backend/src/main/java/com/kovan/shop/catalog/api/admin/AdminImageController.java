package com.kovan.shop.catalog.api.admin;

import static com.kovan.shop.catalog.api.validation.CatalogConstraints.ALT_TEXT_MAX;

import com.kovan.shop.catalog.api.admin.dto.AdminImageResponse;
import com.kovan.shop.catalog.api.admin.dto.ImageOrderRequest;
import com.kovan.shop.catalog.api.admin.dto.ImageUpdateRequest;
import com.kovan.shop.catalog.api.admin.dto.ImageUpload;
import com.kovan.shop.catalog.application.image.ImageUploadCommand;
import com.kovan.shop.catalog.application.image.ProductImageService;
import com.kovan.shop.common.api.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Product images (spec F2 §3 "Görsel", §6, §6.1). At most 8 per product; the first one is the cover. */
@RestController
@RequestMapping(AdminCatalogPaths.ADMIN)
@PreAuthorize(AdminCatalogPaths.CATALOG_WRITE)
@Tag(name = AdminCatalogPaths.TAG)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class AdminImageController {

    static final String IMAGES = AdminCatalogPaths.ADMIN + "/images";

    private final ProductImageService images;

    AdminImageController(ProductImageService images) {
        this.images = images;
    }

    @Operation(
            summary = "Upload an image",
            description = "JPEG, PNG or WebP, judged by the file's first bytes; at most 5 MB. Added at the end.")
    @ApiResponse(responseCode = "201", description = "Created, with Location")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND (product)")
    @ApiResponse(responseCode = "409", description = "IMAGE_LIMIT_REACHED")
    @ApiResponse(responseCode = "413", description = "IMAGE_TOO_LARGE")
    @ApiResponse(responseCode = "415", description = "IMAGE_UNSUPPORTED_TYPE")
    @PostMapping(path = "/products/{productId}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<AdminImageResponse> adminUploadImage(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable UUID productId,
            @RequestPart("file") MultipartFile file,
            @Parameter(description = "Image description for screen readers")
                    @RequestPart(value = "altText", required = false)
                    @Size(max = ALT_TEXT_MAX)
                    String altText) {
        // Trimmed like PATCH /images/{id}. Unlike there, the 200 limit above applies to the text as sent: moving it
        // after the trim would change the OpenAPI contract (spec F2 review G6, open).
        ImageUpload upload = new ImageUpload(file, altText);
        // The client's file name and Content-Type are not passed on: the service judges the bytes.
        ImageUploadCommand command =
                new ImageUploadCommand(upload.file(), upload.file().getSize(), upload.altText());
        AdminImageResponse created =
                AdminImageResponse.of(images.upload(AdminActor.userId(principal), productId, command));
        return ResponseEntity.created(URI.create(IMAGES + "/" + created.id())).body(created);
    }

    @Operation(summary = "Reorder the images of a product", description = "The first one becomes the cover.")
    @ApiResponse(responseCode = "200", description = "OK, the images in the new order")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (not exactly the product's images)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND (product)")
    @PutMapping(path = "/products/{productId}/images/order", consumes = MediaType.APPLICATION_JSON_VALUE)
    List<AdminImageResponse> adminReorderImages(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable UUID productId,
            @Valid @RequestBody ImageOrderRequest request) {
        return images.reorder(AdminActor.userId(principal), productId, request.imageIds()).stream()
                .map(AdminImageResponse::of)
                .toList();
    }

    @Operation(summary = "Change the description of an image")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @PatchMapping(path = "/images/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    AdminImageResponse adminUpdateImage(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable UUID id,
            @Valid @RequestBody ImageUpdateRequest request) {
        return AdminImageResponse.of(images.changeAltText(AdminActor.userId(principal), id, request.altText()));
    }

    @Operation(
            summary = "Delete an image",
            description = "Removes the row and the file; the remaining images close the gap.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @DeleteMapping("/images/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void adminDeleteImage(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        images.delete(AdminActor.userId(principal), id);
    }
}
