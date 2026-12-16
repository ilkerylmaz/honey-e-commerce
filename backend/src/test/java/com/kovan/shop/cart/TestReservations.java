package com.kovan.shop.cart;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Pending orders as a test sets them, instead of those of the ordering module. */
class TestReservations implements ReservedStock {

    private final Map<UUID, Map<UUID, Integer>> byUser = new ConcurrentHashMap<>();
    private Runnable beforeRead = () -> {};

    void reserve(UUID userId, Map<UUID, Integer> quantities) {
        byUser.put(userId, quantities);
    }

    void release(UUID userId) {
        byUser.remove(userId);
    }

    /** Something that happens right before the cart reads the reservation. */
    void beforeRead(Runnable action) {
        beforeRead = action;
    }

    void reset() {
        byUser.clear();
        beforeRead = () -> {};
    }

    @Override
    public Map<UUID, Integer> quantities(UUID userId) {
        beforeRead.run();
        return byUser.getOrDefault(userId, Map.of());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        @Primary
        TestReservations testReservations() {
            return new TestReservations();
        }
    }
}
