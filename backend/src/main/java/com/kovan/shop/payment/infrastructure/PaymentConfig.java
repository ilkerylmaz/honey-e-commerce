package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.common.infrastructure.web.BackendProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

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

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "app.payment.provider", havingValue = "iyzico")
    @EnableConfigurationProperties(IyzicoProperties.class)
    static class Iyzico {

        @Bean
        IyzicoPaymentGateway iyzicoPaymentGateway(IyzicoProperties iyzico, BackendProperties backend) {
            IyzicoClient client = new IyzicoClient(
                    iyzico.baseUrl(),
                    iyzico.apiKey(),
                    iyzico.secretKey(),
                    restClient(iyzico.connectTimeout(), iyzico.readTimeout()));
            return new IyzicoPaymentGateway(client, iyzico.secretKey(), iyzico.identityNumber(), backend.url());
        }

        static RestClient.Builder restClient(Duration connectTimeout, Duration readTimeout) {
            HttpClient httpClient = HttpClient.newBuilder()
                    .connectTimeout(connectTimeout)
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(readTimeout);
            // Spring would ask for gzip and deflate in two headers; iyzico answers that with 200 and an empty body.
            factory.enableCompression(false);
            return RestClient.builder().requestFactory(factory);
        }
    }
}
