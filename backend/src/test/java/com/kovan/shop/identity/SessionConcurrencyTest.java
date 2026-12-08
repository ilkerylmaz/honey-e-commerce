package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.identity.application.AuthService;
import com.kovan.shop.identity.application.ClientInfo;
import com.kovan.shop.identity.application.IssuedTokens;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Revocations must not miss a token that a concurrent rotation has inserted but not yet committed. A rotation is held
 * open in its own transaction after it inserted the successor; the revocation runs in another transaction meanwhile.
 * Every session mutation locks the user row first, so the revocation waits and then sees the successor.
 */
class SessionConcurrencyTest extends AuthApiTest {

    private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "concurrency-test");
    private static final long WAIT_SECONDS = 20;

    @Autowired
    private AuthService auth;

    @Autowired
    private TransactionTemplate transaction;

    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    @Test
    void logoutEverywhereWaitsForAnInFlightRotationAndRevokesItsResult() throws Exception {
        Session session = newSession();

        InFlight rotation = rotateAndHold(session.refreshToken());
        Future<?> logoutAll = pool.submit(() -> auth.logoutEverywhere(session.userId()));

        assertBlocked(logoutAll);
        assertThat(rotation.commit()).isPresent();
        logoutAll.get(WAIT_SECONDS, TimeUnit.SECONDS);

        assertThat(activeTokensOfUser(session.userId())).isZero();
    }

    @Test
    void reuseDetectionWaitsForAnInFlightRotationAndRevokesItsResult() throws Exception {
        Session session = newSession();
        String older = session.refreshToken();
        String current = refreshCookieValue(postWithCookie("/refresh", older));

        InFlight rotation = rotateAndHold(current);
        Future<Optional<IssuedTokens>> reuse = pool.submit(() -> auth.refresh(older, CLIENT));

        assertBlocked(reuse);
        assertThat(rotation.commit()).isPresent();
        assertThat(reuse.get(WAIT_SECONDS, TimeUnit.SECONDS)).isEmpty();

        assertThat(activeTokensOfUser(session.userId())).isZero();
    }

    @Test
    void logoutWaitsForAnInFlightRotationAndRevokesItsResult() throws Exception {
        Session session = newSession();
        String older = session.refreshToken();
        String current = refreshCookieValue(postWithCookie("/refresh", older));

        InFlight rotation = rotateAndHold(current);
        Future<?> logout = pool.submit(() -> auth.logout(older));

        assertBlocked(logout);
        assertThat(rotation.commit()).isPresent();
        logout.get(WAIT_SECONDS, TimeUnit.SECONDS);

        assertThat(activeTokensOfUser(session.userId())).isZero();
    }

    /** Starts a rotation in its own transaction and holds the transaction open after the successor was inserted. */
    private InFlight rotateAndHold(String refreshToken) throws InterruptedException {
        CountDownLatch rotated = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<Optional<IssuedTokens>> result = pool.submit(() -> transaction.execute(status -> {
            Optional<IssuedTokens> issued = auth.refresh(refreshToken, CLIENT);
            rotated.countDown();
            await(release);
            return issued;
        }));
        assertThat(rotated.await(WAIT_SECONDS, TimeUnit.SECONDS))
                .as("rotation started")
                .isTrue();
        return new InFlight(release, () -> {
            try {
                return result.get(WAIT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        });
    }

    /** The competing operation must be waiting for the user lock, not finished. */
    private static void assertBlocked(Future<?> operation) {
        assertThatThrownBy(() -> operation.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
    }

    private int activeTokensOfUser(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM shop.refresh_tokens WHERE user_id = :userId AND revoked_at IS NULL")
                .param("userId", userId)
                .query(Integer.class)
                .single();
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("not released");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private record InFlight(CountDownLatch release, Supplier<Optional<IssuedTokens>> result) {

        /** Lets the rotation commit and returns its result. */
        Optional<IssuedTokens> commit() {
            release.countDown();
            return result.get();
        }
    }
}
