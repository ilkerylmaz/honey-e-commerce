package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.payment.domain.PaymentProvider;
import jakarta.validation.constraints.NotNull;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Which {@link com.kovan.shop.payment.application.PaymentGateway} runs ({@code app.payment.provider}, env
 * {@code APP_PAYMENT_PROVIDER}). An unknown or missing value stops the application at startup.
 *
 * @param requiredProvider set by a profile that allows only one provider (prod: iyzico); any other {@code provider}
 *     stops the application at startup
 */
@ConfigurationProperties("app.payment")
@Validated
public record PaymentProperties(@NotNull PaymentProvider provider, PaymentProvider requiredProvider) {

    public PaymentProperties {
        if (requiredProvider != null && provider != requiredProvider) {
            throw new IllegalArgumentException("app.payment.provider (APP_PAYMENT_PROVIDER) must be "
                    + requiredProvider.name().toLowerCase(Locale.ROOT) + " in this profile");
        }
    }
}
