package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.common.infrastructure.web.FrontendConfig;
import com.kovan.shop.common.infrastructure.web.FrontendProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * APP_FRONTEND_URL: e-mail links point there. The prod startup checks (required, https) are in ProdSettingsRequiredTest.
 */
class FrontendUrlRequiredTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(FrontendConfig.class);

    @Test
    void trailingSlashIsDropped() {
        runner.withPropertyValues("app.frontend.url=https://shop.example/")
                .run(context -> assertThat(context.getBean(FrontendProperties.class)
                                .link("/sifre-sifirla")
                                .queryParam("token", "abc")
                                .build()
                                .toUriString())
                        .isEqualTo("https://shop.example/sifre-sifirla?token=abc"));
    }

    @Test
    void httpsCanBeRequired() {
        runner.withPropertyValues("app.frontend.url=http://shop.example", "app.frontend.require-https=true")
                .run(context -> assertThat(context).hasFailed().getFailure().hasStackTraceContaining("must use https"));
        runner.withPropertyValues("app.frontend.url=https://shop.example", "app.frontend.require-https=true")
                .run(context -> assertThat(context).hasNotFailed());
        runner.withPropertyValues("app.frontend.url=http://localhost:5173")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "   ",
                "localhost:5173",
                "ftp://shop.example",
                "https://shop.example/?x=1",
                "https://user@shop.example",
                "https://shop.example@evil.example"
            })
    void invalidUrlsAreRejected(String url) {
        runner.withPropertyValues("app.frontend.url=" + url)
                .run(context -> assertThat(context).hasFailed());
    }
}
