package com.kovan.shop.cart.api;

import com.kovan.shop.cart.api.dto.ShippingResponse;
import com.kovan.shop.cart.application.ShippingSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What shipping costs, for the texts of the storefront (spec F5 §5.7). */
@RestController
@RequestMapping("/api/v1/shipping")
@Tag(name = "shipping")
class ShippingController {

    private final ShippingSettingsService settings;

    ShippingController(ShippingSettingsService settings) {
        this.settings = settings;
    }

    @Operation(summary = "Get the shipping fee and the free shipping threshold", description = "Needs no login.")
    @ApiResponse(responseCode = "200", description = "OK")
    @GetMapping
    ShippingResponse getShipping() {
        return ShippingResponse.of(settings.get());
    }
}
