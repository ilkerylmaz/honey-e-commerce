package com.kovan.shop.payment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.payment.application.PaymentGateway;
import com.kovan.shop.payment.application.ThreeDsSimulator;
import com.kovan.shop.payment.domain.CardRules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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

    @Test
    void iyzicoHasNoSimulatedBank() {
        runner.withPropertyValues("app.payment.provider=iyzico")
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
