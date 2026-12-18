package com.kovan.shop.notification.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.notification.OrderConfirmation;
import com.kovan.shop.notification.OrderProgress;
import com.kovan.shop.notification.OrderRefund;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Every mail renders in both forms, with all its texts resolved. */
class MailComposerTest {

    private static final String LINK = "https://shop.example/eposta-dogrula?token=abc&x=<y>";

    private final MailComposer composer = new MailComposer();

    @ParameterizedTest
    @EnumSource(MailTemplate.class)
    void everyTemplateRendersWithoutMissingTexts(MailTemplate template) {
        ComposedMail mail = composer.compose(
                template,
                "Ayşe",
                Map.ofEntries(
                        Map.entry("link", LINK),
                        Map.entry("loginLink", LINK),
                        Map.entry("resetLink", LINK),
                        Map.entry("validity", composer.describe(Duration.ofHours(24))),
                        Map.entry("lockDuration", composer.describe(Duration.ofMinutes(15))),
                        Map.entry("orderNumber", "KV-2026-000001"),
                        Map.entry("lines", List.of()),
                        Map.entry("subtotal", "₺1,00"),
                        Map.entry("shippingFee", "₺1,00"),
                        Map.entry("grandTotal", "₺2,00"),
                        Map.entry("taxTotal", "₺0,20"),
                        Map.entry("address", List.of())),
                "KV-2026-000001");

        assertThat(mail.subject()).isNotBlank().doesNotContain("??");
        assertThat(mail.text()).startsWith("Merhaba Ayşe,").doesNotContain("??", "[(", "th:");
        assertThat(mail.html()).contains("Merhaba Ayşe,", "lang=\"tr\"").doesNotContain("??");
        // Thymeleaf attributes and tags; "width:" in a style is fine.
        assertThat(mail.html()).doesNotContainPattern("[\\s<]th:");
    }

    @Test
    void apostrophesAndArgumentsAreFormatted() {
        ComposedMail mail = composer.compose(
                MailTemplate.EMAIL_VERIFICATION,
                null,
                Map.of("link", LINK, "validity", composer.describe(Duration.ofHours(24))));

        assertThat(mail.text())
                .startsWith("Merhaba,")
                .contains("Kovan'a hoş geldiniz!")
                .contains("Bu bağlantı 24 saat boyunca geçerlidir")
                .contains(LINK);
        // The HTML escapes the link in the attribute and in the text.
        assertThat(mail.html()).contains("href=\"https://shop.example/eposta-dogrula?token=abc&amp;x=&lt;y&gt;\"");
    }

    @Test
    void accountLockedNamesTheDurationAndLinksToTheForgotPasswordPage() {
        String resetLink = "https://shop.example/sifremi-unuttum";
        ComposedMail mail = composer.compose(
                MailTemplate.ACCOUNT_LOCKED,
                null,
                Map.of("lockDuration", composer.describe(Duration.ofMinutes(15)), "resetLink", resetLink));

        assertThat(mail.subject()).isEqualTo("Hesabınız geçici olarak kilitlendi");
        assertThat(mail.text())
                .startsWith("Merhaba,")
                .contains("15 dakika boyunca")
                .contains(resetLink);
        assertThat(mail.html()).contains("href=\"" + resetLink + "\"").contains("15 dakika boyunca");
    }

    @Test
    void nameIsEscapedInHtml() {
        ComposedMail mail = composer.compose(MailTemplate.PASSWORD_CHANGED, "<b>Ali</b>", Map.of());

        assertThat(mail.html()).contains("Merhaba &lt;b&gt;Ali&lt;/b&gt;,").doesNotContain("<b>Ali</b>");
    }

    /**
     * The plain-text part is not escaped. Names are validated at registration; as a second line of defence, control
     * characters cannot add lines to the mail.
     */
    @Test
    void nameCannotAddLinesToThePlainTextPart() {
        ComposedMail mail =
                composer.compose(MailTemplate.PASSWORD_CHANGED, "Ali\r\nhttps://evil.example\tx\u0000", Map.of());

        String firstLine = mail.text().lines().findFirst().orElseThrow();
        assertThat(firstLine).isEqualTo("Merhaba Ali  https://evil.example x,");
        assertThat(mail.text().lines())
                .filteredOn(line -> line.contains("evil.example"))
                .hasSize(1);
        assertThat(mail.html()).doesNotContain("\r", "\t", "\u0000");
    }

    @Test
    void blankNameAfterCleaningGreetsWithoutName() {
        assertThat(composer.compose(MailTemplate.PASSWORD_CHANGED, " \n ", Map.of())
                        .text())
                .startsWith("Merhaba,");
    }

    @Test
    void orderConfirmationAsPlainText() {
        ComposedMail mail = composer.composeOrderConfirmation(
                "Ayşe",
                order(
                        "49.00",
                        "Atatürk Bulvarı No: 1",
                        line("Kestane Balı", 1500, null, "TIN", 1, "1349.90"),
                        line("Propolis", null, 20, null, 2, "100.00"),
                        line("Mum", null, null, null, 1, "10.00")));

        assertThat(mail.subject()).isEqualTo("Siparişinizi aldık: KV-2026-000001");
        assertThat(mail.text().replace("\r\n", "\n")).isEqualTo("""
                        Merhaba Ayşe,

                        Siparişiniz için teşekkür ederiz. Ödemenizi aldık, siparişinizi hazırlamaya başlıyoruz.

                        Sipariş no: KV-2026-000001

                        - Kestane Balı (1,5 kg · Teneke), 1 adet × ₺1.349,90: ₺1.349,90
                        - Propolis (20 ml), 2 adet × ₺100,00: ₺200,00
                        - Mum, 1 adet × ₺10,00: ₺10,00

                        Ara toplam: ₺1.559,90
                        Kargo: ₺49,00
                        Toplam (KDV dahil): ₺1.608,90
                        Toplamın içindeki KDV: ₺23,61

                        Teslimat adresi:
                        Ayşe Yılmaz
                        Atatürk Bulvarı No: 1
                        06420 Çankaya Ankara

                        Siparişimi görüntüle:
                        https://shop.example/hesabim/siparisler/KV-2026-000001

                        --
                        Bu e-posta Kovan tarafından otomatik olarak gönderildi. Lütfen yanıtlamayın.
                        """);
    }

    @Test
    void freeShippingIsNamed() {
        ComposedMail mail = composer.composeOrderConfirmation(
                null, order("0.00", "Cadde 1", line("Bal", 250, null, "GLASS", 1, "10.00")));

        assertThat(mail.text()).contains("Kargo: Ücretsiz");
        assertThat(mail.html()).contains("Ücretsiz").doesNotContain("₺0,00");
    }

    @Test
    void shippedOrderAsPlainText() {
        ComposedMail mail = composer.composeOrderProgress(
                MailTemplate.ORDER_SHIPPED, "Ayşe", new OrderProgress("KV-2026-000001", "Arı Kargo", "TR 12", LINK));

        assertThat(mail.subject()).isEqualTo("Siparişiniz kargoya verildi: KV-2026-000001");
        assertThat(mail.text().replace("\r\n", "\n")).isEqualTo("""
                        Merhaba Ayşe,

                        Siparişinizi hazırladık ve kargoya verdik.

                        Sipariş no: KV-2026-000001
                        Kargo firması: Arı Kargo
                        Takip numarası: TR 12

                        Siparişimi görüntüle:
                        %s

                        --
                        Bu e-posta Kovan tarafından otomatik olarak gönderildi. Lütfen yanıtlamayın.
                        """.formatted(LINK));
        assertThat(mail.html()).contains("Kargo firması: Arı Kargo", "Takip numarası: TR 12");
    }

    @Test
    void shippedOrderWithoutCarrierAndTrackingNumber() {
        ComposedMail mail = composer.composeOrderProgress(
                MailTemplate.ORDER_SHIPPED, null, new OrderProgress("KV-2026-000001", null, null, LINK));

        assertThat(mail.text()).doesNotContain("Kargo firması", "Takip numarası", "null");
        assertThat(mail.html()).doesNotContain("Kargo firması", "Takip numarası", "null");
    }

    @Test
    void deliveredOrder() {
        ComposedMail mail = composer.composeOrderProgress(
                MailTemplate.ORDER_DELIVERED, "Ayşe", new OrderProgress("KV-2026-000001", "Arı Kargo", "12", LINK));

        assertThat(mail.subject()).isEqualTo("Siparişiniz teslim edildi: KV-2026-000001");
        assertThat(mail.text())
                .contains("Siparişiniz teslim edildi. Kovan'ı tercih ettiğiniz için teşekkür ederiz.")
                .contains("Sipariş no: KV-2026-000001")
                .contains(LINK)
                .doesNotContain("Arı Kargo");
    }

    @Test
    void cancelledOrder() {
        ComposedMail mail = composer.composeOrderRefund(
                MailTemplate.ORDER_CANCELLED,
                "Ayşe",
                new OrderRefund("KV-2026-000001", new BigDecimal("1349.90"), "0008", LINK));

        assertThat(mail.subject()).isEqualTo("Siparişiniz iptal edildi: KV-2026-000001");
        assertThat(mail.text().replace("\r\n", "\n"))
                .isEqualTo("""
                        Merhaba Ayşe,

                        Siparişiniz iptal edildi ve ödemeniz iade edildi.

                        Sipariş no: KV-2026-000001
                        İade edilen tutar: ₺1.349,90, **** 0008 numaralı kartınıza
                        Tutarın hesabınıza yansıması bankanıza göre birkaç gün sürebilir.

                        Siparişimi görüntüle:
                        """ + LINK + """


                        --
                        Bu e-posta""" + mail.text().replace("\r\n", "\n").split("Bu e-posta", 2)[1]);
        assertThat(mail.html()).contains("İade edilen tutar: ₺1.349,90, **** 0008 numaralı kartınıza");
    }

    @Test
    void refundedOrder() {
        ComposedMail mail = composer.composeOrderRefund(
                MailTemplate.ORDER_REFUNDED,
                null,
                new OrderRefund("KV-2026-000001", new BigDecimal("249.00"), null, LINK));

        assertThat(mail.subject()).isEqualTo("Siparişiniz iade edildi: KV-2026-000001");
        for (String part : List.of(mail.text(), mail.html())) {
            assertThat(part)
                    .contains("Siparişinizin iadesi tamamlandı", "İade edilen tutar: ₺249,00", "birkaç gün sürebilir")
                    .doesNotContain("****", "null");
        }
    }

    /** An admin types them in. */
    @Test
    void shipmentTextsAreEscapedInHtmlAndStayOnTheirLineInPlainText() {
        ComposedMail mail = composer.composeOrderProgress(
                MailTemplate.ORDER_SHIPPED, null, new OrderProgress("KV-2026-000001", "<b>Arı</b>", "1\n2", LINK));

        assertThat(mail.html())
                .contains("&lt;b&gt;Arı&lt;/b&gt;", "Takip numarası: 1 2")
                .doesNotContain("<b>");
        assertThat(mail.text().lines()).contains("Takip numarası: 1 2");
    }

    /** Product names come from admins and addresses from customers. */
    @Test
    void orderTextsAreEscapedInHtmlAndStayOnTheirLineInPlainText() {
        ComposedMail mail = composer.composeOrderConfirmation(
                null,
                order(
                        "0.00",
                        "Cadde 1\r\nhttps://evil.example",
                        line("<b>Bal</b>\nx", 250, null, "GLASS", 1, "10.00")));

        assertThat(mail.html())
                .contains("&lt;b&gt;Bal&lt;/b&gt; x (250 g · Cam)")
                .doesNotContain("<b>");
        assertThat(mail.text().lines())
                .contains("- <b>Bal</b> x (250 g · Cam), 1 adet × ₺10,00: ₺10,00")
                .contains("Cadde 1  https://evil.example");
    }

    /** The module gets the name only and knows nothing about the catalog's enum. */
    @ParameterizedTest
    @EnumSource(Packaging.class)
    void everyPackagingHasAText(Packaging packaging) {
        ComposedMail mail = composer.composeOrderConfirmation(
                null, order("0.00", "Cadde 1", line("Bal", 250, null, packaging.name(), 1, "10.00")));

        assertThat(mail.text()).contains("Bal (250 g · ").doesNotContain("mail.packaging", "??");
    }

    private static OrderConfirmation order(String shippingFee, String addressLine, OrderConfirmation.Line... lines) {
        BigDecimal subtotal =
                List.of(lines).stream().map(OrderConfirmation.Line::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new OrderConfirmation(
                "KV-2026-000001",
                List.of(lines),
                subtotal,
                new BigDecimal(shippingFee),
                subtotal.add(new BigDecimal(shippingFee)),
                new BigDecimal("23.61"),
                new OrderConfirmation.Address("Ayşe Yılmaz", addressLine, "Çankaya", "Ankara", "06420"),
                "https://shop.example/hesabim/siparisler/KV-2026-000001");
    }

    private static OrderConfirmation.Line line(
            String name, Integer grams, Integer milliliters, String packaging, int quantity, String unitPrice) {
        BigDecimal price = new BigDecimal(unitPrice);
        return new OrderConfirmation.Line(
                name, grams, milliliters, packaging, quantity, price, price.multiply(BigDecimal.valueOf(quantity)));
    }

    @Test
    void validityIsDescribedInHoursOrMinutes() {
        assertThat(composer.describe(Duration.ofHours(1))).isEqualTo("1 saat");
        assertThat(composer.describe(Duration.ofMinutes(90))).isEqualTo("90 dakika");
    }
}
