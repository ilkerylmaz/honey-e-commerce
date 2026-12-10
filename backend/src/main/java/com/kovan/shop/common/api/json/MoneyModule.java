package com.kovan.shop.common.api.json;

import java.math.BigDecimal;
import java.math.RoundingMode;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.deser.std.StdScalarDeserializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.StdSerializer;

/**
 * Money in JSON (ADR-0006). Every {@link BigDecimal} in the API is an amount of money, so the rule applies to the type:
 * written as a string with exactly two decimals ({@code "349.90"}); read from a string ({@code "349.9"}) or, for lenient
 * clients, a JSON number, both parsed exactly without going through {@code double}. A blank string reads as null.
 *
 * <p>Input is bounded before anything else touches it: a string longer than {@value #MAX_TEXT_LENGTH} characters, and a
 * value with more than {@value #MAX_PRECISION} significant digits or an exponent beyond ±{@value #MAX_SCALE}, is
 * rejected (400 VALIDATION_FAILED). Otherwise {@code 1e999999999} would turn into a billion-digit string or number in
 * later arithmetic. The real limits of a price (Digits 7,2) are Bean Validation's job.
 *
 * <p>Registered with Spring Boot's JsonMapper by {@link JsonConfig}; the OpenAPI schema is set in OpenApiConfig.
 */
public final class MoneyModule extends SimpleModule {

    public static final int SCALE = 2;

    static final int MAX_TEXT_LENGTH = 32;
    static final int MAX_PRECISION = 20;
    static final int MAX_SCALE = 10;

    public MoneyModule() {
        super("kovan-money");
        addSerializer(BigDecimal.class, new MoneySerializer());
        addDeserializer(BigDecimal.class, new MoneyDeserializer());
    }

    static final class MoneySerializer extends StdSerializer<BigDecimal> {

        MoneySerializer() {
            super(BigDecimal.class);
        }

        @Override
        public void serialize(BigDecimal value, JsonGenerator generator, SerializationContext context)
                throws JacksonException {
            generator.writeString(value.setScale(SCALE, RoundingMode.HALF_UP).toPlainString());
        }
    }

    static final class MoneyDeserializer extends StdScalarDeserializer<BigDecimal> {

        MoneyDeserializer() {
            super(BigDecimal.class);
        }

        @Override
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context) throws JacksonException {
            return switch (parser.currentToken()) {
                case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT -> fromNumber(parser, context);
                case VALUE_STRING -> fromString(parser.getString(), context);
                default -> (BigDecimal) context.handleUnexpectedToken(BigDecimal.class, parser);
            };
        }

        private static BigDecimal fromNumber(JsonParser parser, DeserializationContext context)
                throws JacksonException {
            // Jackson's StreamReadConstraints already cap the length of a number token.
            BigDecimal value = parser.getDecimalValue();
            return withinBounds(value)
                    ? value
                    : (BigDecimal) context.handleWeirdNumberValue(BigDecimal.class, value, "out of range for money");
        }

        private static BigDecimal fromString(String text, DeserializationContext context) throws JacksonException {
            if (text.length() > MAX_TEXT_LENGTH) {
                return (BigDecimal) context.handleWeirdStringValue(
                        BigDecimal.class, text.substring(0, MAX_TEXT_LENGTH) + "...", "too long for money");
            }
            String value = text.strip();
            if (value.isEmpty()) {
                return null;
            }
            BigDecimal parsed;
            try {
                parsed = new BigDecimal(value);
            } catch (NumberFormatException e) {
                return (BigDecimal) context.handleWeirdStringValue(BigDecimal.class, value, "not a decimal number");
            }
            return withinBounds(parsed)
                    ? parsed
                    : (BigDecimal) context.handleWeirdStringValue(BigDecimal.class, value, "out of range for money");
        }

        private static boolean withinBounds(BigDecimal value) {
            // No Math.abs: it leaves Integer.MIN_VALUE negative.
            int scale = value.scale();
            return value.precision() <= MAX_PRECISION && scale >= -MAX_SCALE && scale <= MAX_SCALE;
        }
    }
}
