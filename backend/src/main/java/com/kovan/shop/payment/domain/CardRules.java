package com.kovan.shop.payment.domain;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.regex.Pattern;

/** What can be said about a card without asking the bank (spec F4 §5.8). */
public final class CardRules {

    private static final ZoneId SHOP_ZONE = ZoneId.of("Europe/Istanbul");

    private static final Pattern NUMBER = Pattern.compile("[0-9]{13,19}");
    private static final Pattern AMEX = Pattern.compile("3[47][0-9]{13}");
    private static final Pattern MONTH = Pattern.compile("0?[1-9]|1[0-2]");
    private static final Pattern YEAR = Pattern.compile("[0-9]{4}");

    private CardRules() {}

    /** 13 to 19 digits, the last of which is the right check digit (Luhn). */
    public static boolean isNumber(String text) {
        if (!NUMBER.matcher(text).matches()) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < text.length(); i++) {
            int digit = text.charAt(text.length() - 1 - i) - '0';
            if (i % 2 == 1) {
                digit *= 2;
                digit = digit > 9 ? digit - 9 : digit;
            }
            sum += digit;
        }
        return sum % 10 == 0;
    }

    /** American Express prints four digits on its cards, the others three. */
    public static boolean isCvc(String cvc, String cardNumber) {
        int length = AMEX.matcher(cardNumber).matches() ? 4 : 3;
        return cvc.matches("[0-9]{" + length + "}");
    }

    public static boolean isMonth(String text) {
        return MONTH.matcher(text).matches();
    }

    public static boolean isYear(String text) {
        return YEAR.matcher(text).matches();
    }

    /** A card is good until the end of the month printed on it. For a month and a year that are valid themselves. */
    public static boolean isExpired(String month, String year, Instant now) {
        try {
            return YearMonth.of(Integer.parseInt(year), Integer.parseInt(month))
                    .isBefore(YearMonth.from(now.atZone(SHOP_ZONE)));
        } catch (NumberFormatException | DateTimeException ex) {
            // Without the cause: its message has the date.
            throw new IllegalArgumentException("Not a month of a year");
        }
    }
}
