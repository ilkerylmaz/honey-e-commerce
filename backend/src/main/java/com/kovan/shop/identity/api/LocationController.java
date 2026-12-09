package com.kovan.shop.identity.api;

import com.kovan.shop.identity.api.dto.PlaceResponse;
import com.kovan.shop.identity.application.LocationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Provinces and districts (spec §6). Public; fixed data, so responses may be cached for a day. Turkish alphabetical
 * order.
 */
@RestController
@RequestMapping("/api/v1/locations")
@Tag(name = "locations")
class LocationController {

    private static final CacheControl ONE_DAY =
            CacheControl.maxAge(Duration.ofDays(1)).cachePublic();

    private final LocationService locations;

    LocationController(LocationService locations) {
        this.locations = locations;
    }

    @Operation(summary = "List the provinces")
    @ApiResponse(responseCode = "200", description = "OK")
    @GetMapping("/cities")
    ResponseEntity<List<PlaceResponse>> cities() {
        return cached(locations.cities().stream().map(PlaceResponse::of).toList());
    }

    @Operation(summary = "List the districts of a province")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (id is not a number)")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND (unknown province)")
    @GetMapping("/cities/{id}/districts")
    ResponseEntity<List<PlaceResponse>> districts(@PathVariable int id) {
        return cached(locations.districts(id).stream().map(PlaceResponse::of).toList());
    }

    private static ResponseEntity<List<PlaceResponse>> cached(List<PlaceResponse> body) {
        return ResponseEntity.ok().cacheControl(ONE_DAY).body(body);
    }
}
