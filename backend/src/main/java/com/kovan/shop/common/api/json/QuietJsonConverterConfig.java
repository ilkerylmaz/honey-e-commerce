package com.kovan.shop.common.api.json;

import java.io.IOException;
import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverters;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.json.JsonMapper;

/**
 * Jackson's message about a body it cannot read quotes the part it stumbled over, which can be a card number or a
 * password, and Spring MVC logs that message at DEBUG ("Could not resolve parameter"). The converter here replaces the
 * exception by one that only names the expected type (spec F4 §8.2). The response is the same 400 VALIDATION_FAILED.
 */
@Configuration(proxyBeanMethods = false)
class QuietJsonConverterConfig implements WebMvcConfigurer {

    private final JsonMapper mapper;

    QuietJsonConverterConfig(JsonMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void configureMessageConverters(HttpMessageConverters.ServerBuilder builder) {
        builder.withJsonConverter(new QuietJsonConverter(mapper));
    }

    static final class QuietJsonConverter extends JacksonJsonHttpMessageConverter {

        QuietJsonConverter(JsonMapper mapper) {
            super(mapper);
        }

        @Override
        public Object read(ResolvableType type, HttpInputMessage message, Map<String, Object> hints)
                throws IOException {
            try {
                return super.read(type, message, hints);
            } catch (HttpMessageNotReadableException ex) {
                throw quiet(type.toClass(), message);
            }
        }

        @Override
        protected Object readInternal(Class<?> type, HttpInputMessage message) throws IOException {
            try {
                return super.readInternal(type, message);
            } catch (HttpMessageNotReadableException ex) {
                throw quiet(type, message);
            }
        }

        /** Deliberately without the cause. */
        private static HttpMessageNotReadableException quiet(Class<?> type, HttpInputMessage message) {
            return new HttpMessageNotReadableException("Unreadable JSON for " + type.getSimpleName(), message);
        }
    }
}
