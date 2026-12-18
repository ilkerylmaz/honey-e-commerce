package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.domain.LegalAcceptance;
import com.kovan.shop.ordering.domain.LegalDocumentType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** A legal text the customer accepted with the order. */
public record LegalAcceptanceResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LegalDocumentType document,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant acceptedAt) {

    static LegalAcceptanceResponse of(LegalAcceptance acceptance) {
        return new LegalAcceptanceResponse(
                acceptance.getDocumentType(), acceptance.getDocumentVersion(), acceptance.getAcceptedAt());
    }
}
