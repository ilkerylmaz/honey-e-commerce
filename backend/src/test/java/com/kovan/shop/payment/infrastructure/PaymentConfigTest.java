package com.kovan.shop.payment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.payment.application.PaymentGateway;
import com.kovan.shop.payment.application.ThreeDsSimulator;
import com.kovan.shop.payment.domain.CardRules;
import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.util.ReflectionTestUtils;

/** app.payment.provider picks the adapter. */
class PaymentConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PaymentConfig.class)
            .withPropertyValues("app.backend.url=https://api.shop.example/");

    @Test
    void mock() {
        runner.withPropertyValues("app.payment.provider=mock").run(context -> {
            assertThat(context).hasSingleBean(PaymentGateway.class);
            assertThat(context.getBean(ThreeDsSimulator.class).callbackUrl())
                    .isEqualTo("https://api.shop.example/api/v1/payments/iyzico/callback");
        });
    }

    private static final String[] IYZICO = {
        "app.payment.provider=iyzico",
        "app.payment.iyzico.base-url=https://sandbox-api.iyzipay.com/",
        "app.payment.iyzico.api-key=test-api-key",
        "app.payment.iyzico.secret-key=very-secret-key",
        "app.payment.iyzico.identity-number=74300864791",
        "app.payment.iyzico.connect-timeout=5s",
        "app.payment.iyzico.read-timeout=30s"
    };

    /** The shop never takes real money (ADR-0004): no setting may lead to another iyzico than the sandbox. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://api.iyzipay.com",
                "http://sandbox-api.iyzipay.com",
                "https://sandbox-api.iyzipay.com.evil.example",
                "https://sandbox-api.iyzipay.com@api.iyzipay.com",
                "https://api.iyzipay.com/?sandbox-api.iyzipay.com"
            })
    void onlyTheSandboxIsAccepted(String url) {
        runner.withPropertyValues(IYZICO)
                .withPropertyValues("app.payment.iyzico.base-url=" + url)
                .run(
                        context -> assertThat(context)
                                .getFailure()
                                .hasStackTraceContaining(
                                        "(IYZICO_BASE_URL) must be https://sandbox-api.iyzipay.com: payments only ever run in"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"base-url", "api-key", "secret-key", "identity-number"})
    void iyzicoNeedsAllSettings(String setting) {
        runner.withPropertyValues(IYZICO)
                .withPropertyValues("app.payment.iyzico." + setting + "=")
                .run(context -> assertThat(context)
                        .getFailure()
                        .hasStackTraceContaining("app.payment.iyzico")
                        .satisfies(ex -> {
                            StringWriter report = new StringWriter();
                            ex.printStackTrace(new PrintWriter(report));
                            assertThat(report.toString()).doesNotContain("very-secret-key");
                        }));
    }

    @Test
    void theKeysCannotBePrinted() {
        runner.withPropertyValues(IYZICO)
                .run(context -> assertThat(
                                context.getBean(IyzicoProperties.class).toString())
                        .contains("https://sandbox-api.iyzipay.com,")
                        .doesNotContain("very-secret-key", "test-api-key"));
    }

    @Test
    void iyzicoHasNoSimulatedBank() {
        runner.withPropertyValues(IYZICO)
                .run(context -> assertThat(context)
                        .hasSingleBean(IyzicoPaymentGateway.class)
                        .hasSingleBean(PaymentGateway.class)
                        .doesNotHaveBean(ThreeDsSimulator.class));
    }

    /** No silent default: it would be payments that charge nobody. */
    @Test
    void aMissingOrUnknownProviderFailsFast() {
        runner.run(context -> assertThat(context).getFailure().hasStackTraceContaining("app.payment"));
        runner.withPropertyValues("app.payment.provider=paypal")
                .run(context -> assertThat(context).getFailure().hasStackTraceContaining("app.payment"));
    }

    @Test
    void theRequiredProviderRefusesAnyOther() {
        runner.withPropertyValues("app.payment.provider=mock", "app.payment.required-provider=iyzico")
                .run(context -> assertThat(context)
                        .getFailure()
                        .hasStackTraceContaining("app.payment.provider (APP_PAYMENT_PROVIDER) must be iyzico"));
    }

    @ParameterizedTest
    @EnumSource(MockCard.class)
    void simulatedCardsPassTheCardForm(MockCard card) {
        assertThat(CardRules.isNumber((String) ReflectionTestUtils.getField(card, "number")))
                .isTrue();
    }
}
