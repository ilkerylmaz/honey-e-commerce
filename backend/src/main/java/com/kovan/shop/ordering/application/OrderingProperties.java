package com.kovan.shop.ordering.application;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.Set;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Checked at startup.
 *
 * @param reservationTtl how long an unpaid order keeps its stock
 * @param shippingTaxRate VAT in percent inside the shipping fee; copied to every order
 * @param maxUnpaidOrders how many orders a customer may leave unpaid within {@code unpaidOrderWindow}, so that
 *     stock cannot be held by ordering again and again
 * @param legal versions of the texts accepted with an order, stored with it
 */
@ConfigurationProperties("app.ordering")
@Validated
public record OrderingProperties(
        @NotNull @DurationMin(minutes = 1) Duration reservationTtl,
        int shippingTaxRate,
        @Min(1) int maxUnpaidOrders,
        @NotNull @DurationMin(minutes = 1) Duration unpaidOrderWindow,
        @NotNull @Valid Legal legal) {

    private static final Set<Integer> TAX_RATES = Set.of(0, 1, 10, 20);

    public OrderingProperties {
        if (!TAX_RATES.contains(shippingTaxRate)) {
            throw new IllegalArgumentException("app.ordering.shipping-tax-rate must be one of " + TAX_RATES);
        }
    }

    /** Each version fits legal_acceptances.document_version (varchar(20)). */
    public record Legal(
            @NotBlank @Size(max = 20) String preInformationVersion,
            @NotBlank @Size(max = 20) String distanceSalesVersion) {}
}
