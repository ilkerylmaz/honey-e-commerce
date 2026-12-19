package com.kovan.shop.ordering.infrastructure.seed;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * The sample orders (spec F6 §9): about a month of sales with every state an order can end in, so that neither the admin
 * dashboard nor the first customer's order list is empty. Oldest first. The products are those of the sample catalog.
 */
final class SampleOrders {

    /** How far an order has come. Each needs a minimum age, see {@link SampleOrdersSeeder}. */
    enum Outcome {
        EXPIRED,
        PAID,
        PREPARING,
        SHIPPED,
        DELIVERED,
        /** Paid, then cancelled before it left. */
        CANCELLED,
        /** Delivered, then returned. */
        RETURNED
    }

    record SampleLine(String sku, int quantity) {}

    /**
     * @param age how long ago the order was placed
     * @param customer index into the sample customers
     */
    record SampleOrder(Duration age, int customer, Outcome outcome, List<SampleLine> lines) {}

    private static final String KESTANE_250 = "SEED-KESTANE-250G-GLASS";
    private static final String KESTANE_450 = "SEED-KESTANE-450G-GLASS";
    private static final String KESTANE_850 = "SEED-KESTANE-850G-TIN";
    private static final String CICEK_250 = "SEED-CICEK-250G-GLASS";
    private static final String CICEK_460 = "SEED-CICEK-460G-GLASS";
    private static final String CAM_450 = "SEED-CAM-450G-GLASS";
    private static final String CAM_850 = "SEED-CAM-850G-GLASS";
    private static final String ANZER_250 = "SEED-ANZER-250G-GLASS";
    private static final String KARAKOVAN_500 = "SEED-KARAKOVAN-500G-COMB";
    private static final String IHLAMUR_450 = "SEED-IHLAMUR-450G-GLASS";
    private static final String TAZE_POLEN_100 = "SEED-TAZEPOLEN-100G-GLASS";
    private static final String KURU_POLEN_250 = "SEED-KURUPOLEN-250G-PLASTIC";
    private static final String PROPOLIS_20 = "SEED-PROPDAMLA-20ML-GLASS";
    private static final String PROPOLIS_50 = "SEED-PROPDAMLA-50ML-GLASS";
    private static final String SPREY_20 = "SEED-PROPSPREY-20ML-PLASTIC";

    static final List<SampleOrder> ALL = List.of(
            order(29, 3, 1, Outcome.DELIVERED, KESTANE_450, 1, CICEK_250, 1),
            order(28, 7, 2, Outcome.DELIVERED, CAM_450, 2),
            order(26, 2, 0, Outcome.DELIVERED, KESTANE_450, 2, PROPOLIS_20, 1),
            order(25, 9, 3, Outcome.DELIVERED, TAZE_POLEN_100, 1, CICEK_460, 1),
            order(24, 1, 4, Outcome.DELIVERED, KESTANE_250, 3),
            order(22, 6, 5, Outcome.DELIVERED, KARAKOVAN_500, 1),
            order(21, 4, 1, Outcome.EXPIRED, ANZER_250, 1),
            order(21, 3, 1, Outcome.DELIVERED, CAM_850, 1, SPREY_20, 2),
            order(19, 8, 2, Outcome.DELIVERED, KESTANE_450, 1),
            order(18, 5, 4, Outcome.DELIVERED, ANZER_250, 1),
            order(17, 2, 3, Outcome.DELIVERED, CICEK_460, 2, PROPOLIS_50, 1),
            order(16, 7, 0, Outcome.RETURNED, KURU_POLEN_250, 1, IHLAMUR_450, 1),
            order(15, 1, 5, Outcome.DELIVERED, KESTANE_850, 1),
            order(13, 9, 2, Outcome.DELIVERED, CAM_450, 1, CICEK_250, 2),
            order(12, 4, 1, Outcome.DELIVERED, KESTANE_450, 2, TAZE_POLEN_100, 1),
            order(11, 6, 3, Outcome.CANCELLED, KARAKOVAN_500, 2),
            order(10, 3, 4, Outcome.DELIVERED, PROPOLIS_20, 3),
            order(9, 8, 5, Outcome.DELIVERED, CICEK_460, 1, KESTANE_250, 1),
            order(8, 2, 2, Outcome.DELIVERED, KARAKOVAN_500, 1, KESTANE_450, 1),
            order(7, 5, 0, Outcome.DELIVERED, CAM_850, 1, KURU_POLEN_250, 1),
            order(6, 1, 1, Outcome.DELIVERED, IHLAMUR_450, 2),
            order(5, 7, 4, Outcome.DELIVERED, KESTANE_450, 1, SPREY_20, 1),
            order(4, 3, 3, Outcome.DELIVERED, CICEK_460, 3),
            order(2, 9, 5, Outcome.SHIPPED, KESTANE_850, 1, PROPOLIS_50, 1),
            order(2, 1, 0, Outcome.SHIPPED, KESTANE_450, 1, CICEK_460, 1, PROPOLIS_20, 1),
            order(1, 6, 2, Outcome.SHIPPED, CAM_450, 2),
            order(0, 22, 4, Outcome.PREPARING, TAZE_POLEN_100, 2),
            order(0, 14, 1, Outcome.PREPARING, KESTANE_250, 2, KURU_POLEN_250, 1),
            order(0, 5, 3, Outcome.PAID, CICEK_460, 1, CAM_450, 1),
            order(0, 2, 0, Outcome.PAID, KESTANE_450, 1, TAZE_POLEN_100, 1));

    private SampleOrders() {}

    /** @param lines SKU and quantity in turn */
    private static SampleOrder order(int days, int hours, int customer, Outcome outcome, Object... lines) {
        List<SampleLine> sampleLines = new ArrayList<>();
        for (int i = 0; i < lines.length; i += 2) {
            sampleLines.add(new SampleLine((String) lines[i], (int) lines[i + 1]));
        }
        return new SampleOrder(Duration.ofDays(days).plusHours(hours), customer, outcome, List.copyOf(sampleLines));
    }
}
