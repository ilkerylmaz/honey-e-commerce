package com.kovan.shop.payment;

import com.kovan.shop.payment.infrastructure.MockPaymentGateway;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Lets integration tests decide what the payment provider answers. Without an instruction it is the simulation. */
@TestConfiguration(proxyBeanMethods = false)
public class TestPaymentConfiguration {

    @Bean
    @Primary
    ScriptedPaymentGateway scriptedPaymentGateway(ObjectProvider<MockPaymentGateway> mock) {
        return new ScriptedPaymentGateway(mock);
    }
}
