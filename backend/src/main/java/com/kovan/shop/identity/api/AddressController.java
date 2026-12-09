package com.kovan.shop.identity.api;

import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.identity.api.dto.AddressRequest;
import com.kovan.shop.identity.api.dto.AddressResponse;
import com.kovan.shop.identity.application.AddressService;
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

/**
 * The current user's addresses (spec §6, §6.1 "Adresler"). Another user's address answers 404 RESOURCE_NOT_FOUND, like
 * an unknown one.
 */
@RestController
@RequestMapping(AddressController.PATH)
@Tag(name = "addresses")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class AddressController {

    static final String PATH = MeController.PATH + "/addresses";

    private final AddressService addresses;

    AddressController(AddressService addresses) {
        this.addresses = addresses;
    }

    @Operation(summary = "List the addresses", description = "Default first, then newest first.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @GetMapping
    List<AddressResponse> listAddresses(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal) {
        return addresses.list(MeController.userId(principal)).stream()
                .map(AddressResponse::of)
                .toList();
    }

    @Operation(
            summary = "Add an address",
            description = "At most 10. The first address becomes the default; isDefault true moves the default here.")
    @ApiResponse(responseCode = "201", description = "Created, with Location")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (unknown districtId: DISTRICT_NOT_FOUND)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @ApiResponse(responseCode = "409", description = "ADDRESS_LIMIT_REACHED")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<AddressResponse> createAddress(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody AddressRequest request) {
        AddressResponse created =
                AddressResponse.of(addresses.create(MeController.userId(principal), request.toCommand()));
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @Operation(
            summary = "Replace an address",
            description = "isDefault true makes it the default; false on the default address is ignored.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (unknown districtId: DISTRICT_NOT_FOUND)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    AddressResponse updateAddress(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable UUID id,
            @Valid @RequestBody AddressRequest request) {
        return AddressResponse.of(addresses.update(MeController.userId(principal), id, request.toCommand()));
    }

    @Operation(
            summary = "Delete an address",
            description = "If it was the default, the newest remaining address becomes the default.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAddress(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        addresses.delete(MeController.userId(principal), id);
    }
}
