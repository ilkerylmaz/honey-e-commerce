package com.kovan.shop.cart.domain;

import static com.kovan.shop.cart.domain.CartNoticeCode.LINE_LIMIT;
import static com.kovan.shop.cart.domain.CartNoticeCode.UNAVAILABLE;
import static com.kovan.shop.cart.domain.Variants.byId;
import static com.kovan.shop.cart.domain.Variants.line;
import static com.kovan.shop.cart.domain.Variants.notOnSale;
import static com.kovan.shop.cart.domain.Variants.variant;
import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.VariantSnapshot;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Spec F3 §5.2, acceptance criteria 9 and 11. */
class CartMergeTest {

    private final VariantSnapshot a = variant("10.00", 50);
    private final VariantSnapshot b = variant("10.00", 50);
    private final VariantSnapshot c = variant("10.00", 50);
    private final VariantSnapshot retired = notOnSale();

    @Test
    void quantitiesAddUpAndNewLinesFollowInTheGuestsOrder() {
        CartMerge merge = CartMerge.of(
                List.of(line(a, 3)),
                List.of(line(c, 2), line(a, 9), line(b, 1), line(retired, 1)),
                byId(a, b, c, retired),
                new CartLimits(10, 30));

        assertThat(merge.lines()).containsExactly(line(a, 12), line(c, 2), line(b, 1));
        assertThat(merge.notices()).containsExactly(new CartNotice(UNAVAILABLE, retired.variantId(), "Bal", null));
    }

    @Test
    void guestLinesThatDoNotFitAreDropped() {
        CartMerge merge = CartMerge.of(
                List.of(line(a, 1)), List.of(line(b, 1), line(c, 1), line(a, 1)), byId(a, b, c), new CartLimits(10, 2));

        assertThat(merge.lines()).containsExactly(line(a, 2), line(b, 1));
        assertThat(merge.notices()).containsExactly(new CartNotice(LINE_LIMIT, c.variantId(), "Bal", null));
    }

    @Test
    void storedLineNotOnSaleTakesNoRoom() {
        CartMerge merge = CartMerge.of(
                List.of(line(retired, 1), line(a, 1)), List.of(line(b, 1)), byId(a, b, retired), new CartLimits(10, 2));

        assertThat(merge.lines()).containsExactly(line(retired, 1), line(a, 1), line(b, 1));
        assertThat(merge.notices()).isEmpty();
    }

    /** Both stay for the calculator, which reports each of them once. */
    @Test
    void sharedLinesAreAddedUpWhateverTheirState() {
        VariantSnapshot soldOut = variant("10.00", 0);

        CartMerge merge = CartMerge.of(
                List.of(line(retired, 2), line(soldOut, 8)),
                List.of(line(soldOut, 5), line(retired, 3)),
                byId(retired, soldOut),
                new CartLimits(10, 30));

        assertThat(merge.lines()).containsExactly(line(retired, 5), line(soldOut, 13));
        assertThat(merge.notices()).isEmpty();
    }

    /** The guest's variant without stock takes a place like any other. */
    @Test
    void guestLineOutOfStockIsTaken() {
        VariantSnapshot soldOut = variant("10.00", 0);

        CartMerge merge = CartMerge.of(
                List.of(line(a, 1)), List.of(line(soldOut, 1), line(b, 1)), byId(a, b, soldOut), new CartLimits(10, 2));

        assertThat(merge.lines()).containsExactly(line(a, 1), line(soldOut, 1));
        assertThat(merge.notices()).containsExactly(new CartNotice(LINE_LIMIT, b.variantId(), "Bal", null));
    }

    /** The limit was lowered: what is stored stays, nothing new comes in. */
    @Test
    void cartOverTheLimitKeepsItsLines() {
        CartMerge merge = CartMerge.of(
                List.of(line(a, 1), line(b, 1)), List.of(line(c, 1)), byId(a, b, c), new CartLimits(10, 1));

        assertThat(merge.lines()).containsExactly(line(a, 1), line(b, 1));
        assertThat(merge.notices()).extracting(CartNotice::code).containsExactly(LINE_LIMIT);
    }
}
