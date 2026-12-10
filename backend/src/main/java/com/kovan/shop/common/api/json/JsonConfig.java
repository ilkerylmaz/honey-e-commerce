package com.kovan.shop.common.api.json;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.JacksonModule;

/** Spring Boot registers every {@link JacksonModule} bean with its auto-configured JsonMapper. */
@Configuration(proxyBeanMethods = false)
public class JsonConfig {

    @Bean
    JacksonModule moneyModule() {
        return new MoneyModule();
    }
}
