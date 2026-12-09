package com.kovan.shop.common.api;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.autoconfigure.WebMvcRegistrations;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.mvc.method.annotation.ExceptionHandlerExceptionResolver;

/**
 * Spring MVC logs every resolved exception ("Resolved [...]") at DEBUG, with the exception's message. For a validation
 * failure that message quotes the rejected values: passwords, phone numbers, names (spec §8: never in the logs). The
 * resolver here logs only the exception's class; the response still carries the field and code of each error, and
 * ApiExceptionHandler logs unexpected exceptions itself.
 */
@Configuration(proxyBeanMethods = false)
class ExceptionLoggingConfig {

    @Bean
    WebMvcRegistrations quietExceptionResolver() {
        return new WebMvcRegistrations() {
            @Override
            public ExceptionHandlerExceptionResolver getExceptionHandlerExceptionResolver() {
                return new ClassOnlyLoggingResolver();
            }
        };
    }

    static final class ClassOnlyLoggingResolver extends ExceptionHandlerExceptionResolver {

        @Override
        protected String buildLogMessage(Exception ex, HttpServletRequest request) {
            return "Resolved [" + ex.getClass().getName() + "]";
        }
    }
}
