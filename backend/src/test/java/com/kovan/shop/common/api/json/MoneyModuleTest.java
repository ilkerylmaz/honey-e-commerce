package com.kovan.shop.common.api.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.json.JsonMapper;

/** Money in JSON (ADR-0006): a string with two decimals out, a string or a number in, never through double. */
class MoneyModuleTest {

    private final JsonMapper mapper =
            JsonMapper.builder().addModule(new MoneyModule()).build();

    record Priced(BigDecimal price, BigDecimal compareAtPrice) {}

    @ParameterizedTest
    @CsvSource({"349.9, 349.90", "349.90, 349.90", "1, 1.00", "0.005, 0.01", "9999999.99, 9999999.99", "1E+3, 1000.00"})
    void writesAStringWithTwoDecimals(String value, String json) {
        assertThat(mapper.writeValueAsString(new BigDecimal(value))).isEqualTo("\"" + json + "\"");
    }

    @Test
    void writesNullAsNull() {
        assertThat(mapper.writeValueAsString(new Priced(new BigDecimal("349.9"), null)))
                .isEqualTo("{\"price\":\"349.90\",\"compareAtPrice\":null}");
    }

    @Test
    void readsAString() {
        assertThat(mapper.readValue("{\"price\":\"349.9\"}", Priced.class).price())
                .isEqualByComparingTo("349.9")
                .hasToString("349.9");
    }

    @Test
    void readsAStringWithSurroundingSpaces() {
        assertThat(mapper.readValue("{\"price\":\" 12.50 \"}", Priced.class).price())
                .hasToString("12.50");
    }

    /** Lenient clients may send numbers; they are parsed from the JSON text, so no binary rounding creeps in. */
    @ParameterizedTest
    @ValueSource(strings = {"349.9", "0.1", "12345678.91", "7"})
    void readsANumberExactly(String number) {
        assertThat(mapper.readValue("{\"price\":" + number + "}", Priced.class).price())
                .hasToString(number);
    }

    @Test
    void readsABlankStringAsNull() {
        assertThat(mapper.readValue("{\"price\":\"1.00\",\"compareAtPrice\":\"  \"}", Priced.class)
                        .compareAtPrice())
                .isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"abc\"", "\"12,50\"", "true", "{}", "[1]"})
    void rejectsWhatIsNotADecimal(String value) {
        assertThatThrownBy(() -> mapper.readValue("{\"price\":" + value + "}", Priced.class))
                .isInstanceOf(DatabindException.class);
    }

    /** Huge or oddly scaled values never reach the application: toPlainString of 1e999999999 is a billion digits. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "\"1e999999999\"",
                "1e999999999",
                "\"1e-999999999\"",
                "1e-11",
                "\"1e11\"",
                "123456789012345678901",
                "\"123456789012345678901\"",
                "\"0.00000000001\"",
                "\"1e-2147483648\""
            })
    void rejectsValuesOutOfRange(String value) {
        assertThatThrownBy(() -> mapper.readValue("{\"price\":" + value + "}", Priced.class))
                .isInstanceOf(DatabindException.class);
    }

    @Test
    void rejectsVeryLongStrings() {
        String digits = "1".repeat(100_000);

        assertThatThrownBy(() -> mapper.readValue("{\"price\":\"" + digits + "\"}", Priced.class))
                .isInstanceOf(DatabindException.class);
        assertThatThrownBy(() -> mapper.readValue("{\"price\":\"" + " ".repeat(40) + "1\"}", Priced.class))
                .isInstanceOf(DatabindException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"12345678901234567890\"", "\"1e10\"", "\"0.0000000001\"", "99999999.99"})
    void acceptsValuesAtTheBounds(String value) {
        assertThat(mapper.readValue("{\"price\":" + value + "}", Priced.class).price())
                .isNotNull();
    }

    @Test
    void roundTrips() {
        Priced priced = new Priced(new BigDecimal("349.90"), new BigDecimal("400"));

        String json = mapper.writeValueAsString(priced);

        assertThat(json).isEqualTo("{\"price\":\"349.90\",\"compareAtPrice\":\"400.00\"}");
        assertThat(mapper.readValue(json, Priced.class))
                .isEqualTo(new Priced(new BigDecimal("349.90"), new BigDecimal("400.00")));
    }
}
