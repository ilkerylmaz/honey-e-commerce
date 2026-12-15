package com.kovan.shop.cart.domain;

import static com.kovan.shop.cart.domain.CartNoticeCode.OUT_OF_STOCK;
import static com.kovan.shop.cart.domain.CartNoticeCode.QUANTITY_REDUCED;
import static com.kovan.shop.cart.domain.CartNoticeCode.UNAVAILABLE;
import static com.kovan.shop.cart.domain.Variants.byId;
import static com.kovan.shop.cart.domain.Variants.line;
import static com.kovan.shop.cart.domain.Variants.notOnSale;
import static com.kovan.shop.cart.domain.Variants.variant;
import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.VariantSnapshot;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Spec F3 §5.1, acceptance criteria 4 to 7. */
class CartCalculatorTest {

    private static final CartLimits LIMITS = new CartLimits(10, 30);

    @ParameterizedTest(name = "{0} wanted, stock {1} -> {2}, reduced: {3}")
    @CsvSource({
        "1, 1, 1, false",
        "10, 10, 10, false",
        "10, 50, 10, false",
        "11, 50, 10, true",
        "5, 3, 3, true",
        "20, 4, 4, true",
        "4, 5, 4, false"
    })
    void quantityIsCutToTheLimitAndTheStock(int wanted, int stock, int expected, boolean reduced) {
        VariantSnapshot honey = variant("12.50", stock);

        CartContents cart = CartCalculator.calculate(List.of(line(honey, wanted)), byId(honey), LIMITS);

        PricedLine line = cart.lines().getFirst();
        assertThat(line.quantity()).isEqualTo(expected);
        assertThat(line.lineTotal()).isEqualTo(new BigDecimal("12.50").multiply(BigDecimal.valueOf(expected)));
        assertThat(cart.notices())
                .isEqualTo(
                        reduced
                                ? List.of(new CartNotice(QUANTITY_REDUCED, honey.variantId(), "Bal", expected))
                                : List.of());
    }

    @Test
    void lineOutOfStockStaysWithoutCounting() {
        VariantSnapshot soldOut = variant("100.00", 0);
        VariantSnapshot honey = variant("349.90", 10);

        CartContents cart =
                CartCalculator.calculate(List.of(line(soldOut, 4), line(honey, 2)), byId(soldOut, honey), LIMITS);

        assertThat(cart.lines()).extracting(PricedLine::quantity).containsExactly(4, 2);
        assertThat(cart.lines())
                .extracting(PricedLine::lineTotal)
                .containsExactly(new BigDecimal("0.00"), new BigDecimal("699.80"));
        assertThat(cart.itemCount()).isEqualTo(2);
        assertThat(cart.subtotal()).isEqualTo(new BigDecimal("699.80"));
        assertThat(cart.notices()).containsExactly(new CartNotice(OUT_OF_STOCK, soldOut.variantId(), "Bal", null));
    }

    @Test
    void linesNotOnSaleAndUnknownOnesDisappear() {
        VariantSnapshot retired = notOnSale();
        VariantSnapshot honey = variant("10.00", 10);
        UUID unknown = UUID.randomUUID();

        CartContents cart = CartCalculator.calculate(
                List.of(line(retired, 1), new CartLine(unknown, 1), line(honey, 1)), byId(retired, honey), LIMITS);

        assertThat(cart.lines()).extracting(PricedLine::variant).containsExactly(honey);
        assertThat(cart.notices())
                .containsExactly(
                        new CartNotice(UNAVAILABLE, retired.variantId(), "Bal", null),
                        new CartNotice(UNAVAILABLE, unknown, null, null));
    }

    /** Spec §3 "Bildirimlerin tekrarı": a correction is reported once, OUT_OF_STOCK as long as it lasts. */
    @Test
    void calculatingTheResultAgainReportsOnlyWhatLasts() {
        VariantSnapshot few = variant("10.00", 3);
        VariantSnapshot soldOut = variant("10.00", 0);
        VariantSnapshot retired = notOnSale();
        Map<UUID, VariantSnapshot> variants = byId(few, soldOut, retired);

        CartContents first =
                CartCalculator.calculate(List.of(line(few, 5), line(soldOut, 12), line(retired, 1)), variants, LIMITS);
        assertThat(first.notices())
                .extracting(CartNotice::code)
                .containsExactly(QUANTITY_REDUCED, QUANTITY_REDUCED, OUT_OF_STOCK, UNAVAILABLE);

        CartContents second = CartCalculator.calculate(
                first.lines().stream()
                        .map(line -> line(line.variant(), line.quantity()))
                        .toList(),
                variants,
                LIMITS);
        assertThat(second.lines()).isEqualTo(first.lines());
        assertThat(second.notices()).extracting(CartNotice::code).containsExactly(OUT_OF_STOCK);
    }

    @Test
    void emptyCartCostsNothing() {
        CartContents cart = CartCalculator.calculate(List.of(), Map.of(), LIMITS);

        assertThat(cart.itemCount()).isZero();
        assertThat(cart.subtotal()).isEqualTo(new BigDecimal("0.00"));
    }
}
