package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.common.infrastructure.web.BackendProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Selects the {@link com.kovan.shop.payment.application.PaymentGateway} adapter by {@code app.payment.provider}. There
 * is deliberately no default here: a forgotten setting must not end in payments that charge nobody.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({PaymentProperties.class, BackendProperties.class})
class PaymentConfig {

    @Bean
    @ConditionalOnProperty(name = "app.payment.provider", havingValue = "mock")
    MockPaymentGateway mockPaymentGateway(BackendProperties backend) {
        return new MockPaymentGateway(backend.url());
    }

    @Bean
    @ConditionalOnProperty(name = "app.payment.provider", havingValue = "iyzico")
    IyzicoPaymentGateway iyzicoPaymentGateway() {
        return new IyzicoPaymentGateway();
    }
}
