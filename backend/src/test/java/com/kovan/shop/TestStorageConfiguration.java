package com.kovan.shop;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Integration tests store files in memory. {@code @Primary}, so it wins over the adapter the configuration selects;
 * adapter tests build their adapter themselves.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestStorageConfiguration {

    @Bean
    @Primary
    InMemoryFileStorage inMemoryFileStorage() {
        return new InMemoryFileStorage();
    }
}
