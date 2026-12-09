package com.kovan.shop.identity.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.common.api.ratelimit.RateLimiter;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.identity.application.IdentityProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;

/**
 * Every limit of spec §6.3 with the values of application.yml. The endpoint tests (RateLimitTest) cover the wiring.
 */
class AuthRateLimitsTest {

    private final AuthRateLimits limits = new AuthRateLimits(new RateLimiter(), properties());

    static Stream<Arguments> policies() {
        return Stream.of(
                Arguments.of("login per IP", 20, (Consumer<AuthRateLimits>) l -> l.login("10.0.0.1")),
                Arguments.of("register per IP", 5, (Consumer<AuthRateLimits>) l -> l.register("10.0.0.1")),
                Arguments.of("forgot-password per IP", 10, (Consumer<AuthRateLimits>)
                        l -> l.forgotPassword("10.0.0.1", UUID.randomUUID() + "@x.com")),
                Arguments.of("forgot-password per e-mail", 3, (Consumer<AuthRateLimits>)
                        l -> l.forgotPassword(UUID.randomUUID().toString(), "a@x.com")),
                Arguments.of("resend-verification per user", 3, (Consumer<AuthRateLimits>)
                        l -> l.resendVerification(new UUID(0, 1))),
                Arguments.of("refresh per IP", 60, (Consumer<AuthRateLimits>) l -> l.refresh("10.0.0.1")),
                Arguments.of("verify-email per IP", 20, (Consumer<AuthRateLimits>) l -> l.verifyEmail("10.0.0.1")),
                Arguments.of("reset-password per IP", 20, (Consumer<AuthRateLimits>) l -> l.resetPassword("10.0.0.1")),
                Arguments.of("change-password per user", 5, (Consumer<AuthRateLimits>)
                        l -> l.changePassword(new UUID(0, 1))),
                Arguments.of("deletion per user", 5, (Consumer<AuthRateLimits>) l -> l.deletion(new UUID(0, 1))),
                Arguments.of(
                        "profile update per user", 30, (Consumer<AuthRateLimits>) l -> l.profileUpdate(new UUID(0, 1))),
                Arguments.of("logout per IP", 30, (Consumer<AuthRateLimits>) l -> l.logout("10.0.0.1")),
                Arguments.of("logout-all per IP", 30, (Consumer<AuthRateLimits>) l -> l.logoutAll("10.0.0.1")),
                Arguments.of("login per IPv6 /64", 20, (Consumer<AuthRateLimits>) l -> l.login("2001:db8:1:2:"
                        + Integer.toHexString(
                                java.util.concurrent.ThreadLocalRandom.current().nextInt(1, 0xffff))
                        + "::1")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("policies")
    void eachLimitAllowsItsCapacityThenRefuses(String name, int capacity, Consumer<AuthRateLimits> call) {
        for (int i = 0; i < capacity; i++) {
            call.accept(limits);
        }

        assertThatThrownBy(() -> call.accept(limits)).isInstanceOfSatisfying(DomainException.class, ex -> {
            assertThat(ex.code()).isEqualTo("RATE_LIMITED");
            assertThat(ex.status().value()).isEqualTo(429);
            assertThat(ex.headers().getFirst(HttpHeaders.RETRY_AFTER)).matches("[1-9][0-9]*");
        });
    }

    /** The rate limits as application.yml sets them (spec §6.3); the rest does not matter here. */
    private static IdentityProperties properties() {
        try {
            List<PropertySource<?>> yaml =
                    new YamlPropertySourceLoader().load("application.yml", new ClassPathResource("application.yml"));
            IdentityProperties.RateLimits rateLimits = new Binder(ConfigurationPropertySources.from(yaml))
                    .bind("app.identity.rate-limits", IdentityProperties.RateLimits.class)
                    .get();
            Duration hour = Duration.ofHours(1);
            return new IdentityProperties(
                    Duration.ofDays(30),
                    Duration.ofDays(90),
                    Duration.ofHours(24),
                    hour,
                    new IdentityProperties.Legal("1.0", "1.0", "1.0"),
                    new IdentityProperties.Lockout(5, Duration.ofMinutes(15), Duration.ofHours(24)),
                    rateLimits,
                    null);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
