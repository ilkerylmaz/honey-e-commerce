package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.common.infrastructure.security.JwtConfig;
import java.io.IOException;
import java.time.Clock;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

/** Spec §5: without JWT_PRIVATE_KEY / JWT_PUBLIC_KEY only local and test start, with an ephemeral key pair. */
class JwtKeysRequiredTest {

    private static final String MISSING = "JWT_PRIVATE_KEY and JWT_PUBLIC_KEY must both be set";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(JwtConfig.class)
            .withBean(Clock.class, Clock::systemUTC)
            .withPropertyValues("app.jwt.issuer=kovan-shop", "app.jwt.access-token-ttl=15m");

    /**
     * The whole application in the prod profile, against the test database, with the keys explicitly empty. Even the
     * ephemeral-keys flag does not help in prod.
     */
    @Test
    void prodDoesNotStartWithoutKeys() {
        SpringApplicationBuilder application = new SpringApplicationBuilder(ShopApplication.class).profiles("prod");

        assertThatThrownBy(() -> application.run(
                        "--spring.datasource.url=" + IntegrationTest.POSTGRES.getJdbcUrl(),
                        "--spring.datasource.username=" + IntegrationTest.POSTGRES.getUsername(),
                        "--spring.datasource.password=" + IntegrationTest.POSTGRES.getPassword(),
                        "--server.port=0",
                        "--app.frontend.url=https://shop.example",
                        "--app.backend.url=https://api.shop.example",
                        "--app.payment.iyzico.api-key=test-api-key",
                        "--app.payment.iyzico.secret-key=test-secret-key",
                        "--spring.mail.host=smtp.example",
                        "--app.mail.from=Kovan <no-reply@shop.example>",
                        "--app.storage.supabase.url=https://project.supabase.example",
                        "--app.storage.supabase.service-key=test-service-key",
                        "--app.jwt.private-key=",
                        "--app.jwt.public-key=",
                        "--app.jwt.allow-ephemeral-keys=true"))
                .rootCause()
                .hasMessageContaining(MISSING);
    }

    /** dev reads the developer's .env, so it is not started here; it must simply not allow ephemeral keys. */
    @ParameterizedTest
    @ValueSource(strings = {"application.yml", "application-dev.yml", "application-prod.yml"})
    void onlyLocalAndTestAllowEphemeralKeys(String file) throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load(file, new ClassPathResource(file));

        assertThat(sources)
                .allSatisfy(source -> assertThat(source.getProperty("app.jwt.allow-ephemeral-keys"))
                        .isIn(null, false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"application-local.yml", "application-test.yml"})
    void localAndTestAllowEphemeralKeys(String file) throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load(file, new ClassPathResource(file));

        assertThat(sources)
                .anySatisfy(source -> assertThat(source.getProperty("app.jwt.allow-ephemeral-keys"))
                        .isEqualTo(true));
    }

    @Test
    void missingKeysFailUnlessEphemeralKeysAreAllowed() {
        runner.run(context ->
                assertThat(context).hasFailed().getFailure().rootCause().hasMessageContaining(MISSING));
        runner.withPropertyValues("app.jwt.allow-ephemeral-keys=true")
                .run(context ->
                        assertThat(context).hasSingleBean(JwtEncoder.class).hasSingleBean(JwtDecoder.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"dev", "prod"})
    void devAndProdRefuseEphemeralKeysWhateverTheFlagSays(String profile) {
        runner.withPropertyValues("app.jwt.allow-ephemeral-keys=true")
                .withInitializer(context -> context.getEnvironment().setActiveProfiles(profile))
                .run(context ->
                        assertThat(context).hasFailed().getFailure().rootCause().hasMessageContaining(MISSING));
    }

    @Test
    void keysShorterThan2048BitsAreRejected() {
        TestJwtKeys weak = TestJwtKeys.generate(1024);
        runner.withPropertyValues("app.jwt.private-key=" + weak.privatePem(), "app.jwt.public-key=" + weak.publicPem())
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("at least 2048 bits"));
    }

    /** The test profile's settings (ephemeral keys among them) must not ship in the application jar. */
    @Test
    void testConfigurationIsNotPartOfTheApplication() throws IOException {
        List<String> copies =
                Collections.list(getClass().getClassLoader().getResources("application-test.yml")).stream()
                        .map(Object::toString)
                        .toList();
        assertThat(copies).singleElement().asString().contains("/test-classes/");
    }

    @Test
    void onlyOneKeyIsNotEnoughEvenLocally() {
        TestJwtKeys keys = TestJwtKeys.generate();
        runner.withPropertyValues("app.jwt.allow-ephemeral-keys=true", "app.jwt.private-key=" + keys.privatePem())
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void configuredKeysAreUsed() {
        TestJwtKeys keys = TestJwtKeys.generate();
        runner.withInitializer(context -> context.getEnvironment()
                        .getPropertySources()
                        .addFirst(new MapPropertySource(
                                "keys",
                                Map.of(
                                        // A single-line environment variable may carry literal backslash-n.
                                        "app.jwt.private-key", keys.privatePem().replace("\n", "\\n"),
                                        "app.jwt.public-key", keys.publicPem()))))
                .run(context -> assertThat(
                                context.getBean(JwtConfig.JwtKeys.class).publicKey())
                        .isEqualTo(keys.keyPair().getPublic()));
    }

    @Test
    void keysOfDifferentPairsAreRejected() {
        runner.withPropertyValues(
                        "app.jwt.private-key=" + TestJwtKeys.generate().privatePem(),
                        "app.jwt.public-key=" + TestJwtKeys.generate().publicPem())
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("does not belong"));
    }

    @Test
    void malformedKeyIsRejectedWithoutEchoingIt() {
        runner.withPropertyValues(
                        "app.jwt.private-key=-----BEGIN PRIVATE KEY-----\\nc2VjcmV0\\n-----END PRIVATE KEY-----",
                        "app.jwt.public-key=" + TestJwtKeys.generate().publicPem())
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("JWT_PRIVATE_KEY is not")
                        .hasMessageNotContaining("c2VjcmV0"));
    }
}
