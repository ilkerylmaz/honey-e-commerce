package com.kovan.shop.common.infrastructure.seed;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * A component that adds sample accounts, orders or payments to a developer's database (spec F6 §9). Exists only under
 * the local profile, and only if {@code app.seed.orders} is true.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Component
@Profile("local")
@ConditionalOnBooleanProperty(SampleData.PROPERTY)
public @interface SampleData {

    String PROPERTY = "app.seed.orders";
}
