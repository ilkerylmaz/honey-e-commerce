package com.kovan.shop.notification.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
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
                Map.of(
                        "link",
                        LINK,
                        "loginLink",
                        LINK,
                        "resetLink",
                        LINK,
                        "validity",
                        composer.describe(Duration.ofHours(24)),
                        "lockDuration",
                        composer.describe(Duration.ofMinutes(15))));

        assertThat(mail.subject()).isNotBlank().doesNotContain("??");
        assertThat(mail.text()).startsWith("Merhaba Ayşe,").doesNotContain("??", "[(", "th:");
        assertThat(mail.html()).contains("Merhaba Ayşe,", "lang=\"tr\"").doesNotContain("??", "th:");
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
    void validityIsDescribedInHoursOrMinutes() {
        assertThat(composer.describe(Duration.ofHours(1))).isEqualTo("1 saat");
        assertThat(composer.describe(Duration.ofMinutes(90))).isEqualTo("90 dakika");
    }
}
