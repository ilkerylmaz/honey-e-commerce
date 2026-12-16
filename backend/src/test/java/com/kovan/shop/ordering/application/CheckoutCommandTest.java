package com.kovan.shop.ordering.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.InetAddress;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Which requests count as the same one (spec F4 §5.1 step 3). */
class CheckoutCommandTest {

    private static final UUID SHIPPING = UUID.randomUUID();
    private static final UUID BILLING = UUID.randomUUID();

    @Test
    void sameRequestInAnotherNotationHasTheSameHash() {
        String hash = hash(SHIPPING, null, null, "149.90", "10.0.0.1");

        assertThat(hash).matches("[0-9a-f]{64}");
        assertThat(hash(SHIPPING, SHIPPING, null, "149.9", "10.0.0.2")).isEqualTo(hash);
    }

    @Test
    void everyFieldCounts() {
        String hash = hash(SHIPPING, BILLING, "Zile basma", "149.90", "10.0.0.1");

        assertThat(hash(BILLING, BILLING, "Zile basma", "149.90", "10.0.0.1")).isNotEqualTo(hash);
        assertThat(hash(SHIPPING, SHIPPING, "Zile basma", "149.90", "10.0.0.1")).isNotEqualTo(hash);
        assertThat(hash(SHIPPING, BILLING, null, "149.90", "10.0.0.1")).isNotEqualTo(hash);
        assertThat(hash(SHIPPING, BILLING, "Zile basma", "149.91", "10.0.0.1")).isNotEqualTo(hash);
    }

    @Test
    void toStringHasNoPersonalData() {
        assertThat(command(SHIPPING, BILLING, "Zile basma", "149.90", "10.0.0.1")
                        .toString())
                .doesNotContain("Zile", "10.0.0.1");
    }

    private static String hash(UUID shipping, UUID billing, String note, String total, String ip) {
        return command(shipping, billing, note, total, ip).requestHash();
    }

    private static CheckoutCommand command(UUID shipping, UUID billing, String note, String total, String ip) {
        return new CheckoutCommand(
                UUID.randomUUID(),
                UUID.randomUUID(),
                shipping,
                billing,
                note,
                new BigDecimal(total),
                InetAddress.ofLiteral(ip));
    }
}
