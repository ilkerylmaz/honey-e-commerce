package com.kovan.shop.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Spec F2 §3 stock status rule (acceptance criterion 12), including its boundaries. */
class StockStatusTest {

    @ParameterizedTest(name = "stock {0}, threshold {1} -> {2}")
    @CsvSource({
        "-1, 5, OUT_OF_STOCK",
        "0, 5, OUT_OF_STOCK",
        "0, 0, OUT_OF_STOCK",
        "1, 5, LOW_STOCK",
        "5, 5, LOW_STOCK",
        "6, 5, IN_STOCK",
        "1, 0, IN_STOCK",
        "1000000, 5, IN_STOCK"
    })
    void variantStatus(int stock, int threshold, StockStatus expected) {
        assertThat(StockStatus.ofVariant(stock, threshold)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "any active variant in stock: {0} -> {1}")
    @CsvSource({"true, IN_STOCK", "false, OUT_OF_STOCK"})
    void productStatus(boolean anyInStock, StockStatus expected) {
        assertThat(StockStatus.ofProduct(anyInStock)).isEqualTo(expected);
    }
}
