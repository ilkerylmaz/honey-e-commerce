package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.identity.application.AuthService;
import com.kovan.shop.identity.application.ClientInfo;
import com.kovan.shop.identity.application.IssuedTokens;
import com.kovan.shop.identity.application.PasswordResetService;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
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
    private PasswordResetService passwordReset;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private UserRepository users;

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

    /** Criterion 20 under concurrency: a refresh in flight during a password reset cannot escape the revocation. */
    @Test
    void passwordResetWaitsForAnInFlightRotationAndRevokesItsResult() throws Exception {
        Session session = newSession();
        assertThat(forgotPassword(session.email())).hasStatus(202);
        String resetToken = resetToken(session.email());

        InFlight rotation = rotateAndHold(session.refreshToken());
        Future<?> reset = pool.submit(() -> passwordReset.reset(resetToken, "Yeni-Petek-Şifresi-7"));

        assertBlocked(reset);
        assertThat(rotation.commit()).isPresent();
        reset.get(WAIT_SECONDS, TimeUnit.SECONDS);

        assertThat(activeTokensOfUser(session.userId())).isZero();
    }

    /**
     * A login with the old password passes bcrypt against the row as it was before a reset committed. It must not start
     * a session after the reset revoked them all: after taking the user lock it reads the committed hash again.
     */
    @Test
    void loginWithTheOldPasswordDuringAResetFails() throws Exception {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        assertThat(forgotPassword(email)).hasStatus(202);
        String resetToken = resetToken(email);

        CountDownLatch release = holdOpen(() -> passwordReset.reset(resetToken, "Yeni-Petek-Şifresi-7"));
        Future<IssuedTokens> login = pool.submit(() -> auth.login(email, PASSWORD, CLIENT));

        assertBlocked(login);
        release.countDown();
        assertFailsWith(login, "AUTH_INVALID_CREDENTIALS");
        assertThat(activeTokensOfUser(userId)).isZero();
        assertThat(login(email, "Yeni-Petek-Şifresi-7")).hasStatusOk();
    }

    /** The same re-check covers a ban that commits while a login with the right password waits for the lock. */
    @Test
    void loginDuringABanFails() throws Exception {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);

        CountDownLatch release = holdOpen(() -> {
            users.lockById(userId);
            setStatus(userId, "BANNED");
        });
        Future<IssuedTokens> login = pool.submit(() -> auth.login(email, PASSWORD, CLIENT));

        assertBlocked(login);
        release.countDown();
        assertFailsWith(login, "AUTH_ACCOUNT_DISABLED");
        assertThat(activeTokensOfUser(userId)).isZero();
    }

    /** Runs {@code action} in a transaction that stays open until the returned latch is released. */
    private CountDownLatch holdOpen(Runnable action) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        pool.submit(() -> transaction.executeWithoutResult(status -> {
            action.run();
            done.countDown();
            await(release);
        }));
        assertThat(done.await(WAIT_SECONDS, TimeUnit.SECONDS))
                .as("held action done")
                .isTrue();
        return release;
    }

    private static void assertFailsWith(Future<?> operation, String code) {
        assertThatThrownBy(() -> operation.get(WAIT_SECONDS, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .cause()
                .isInstanceOf(DomainException.class)
                .hasMessage(code);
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
