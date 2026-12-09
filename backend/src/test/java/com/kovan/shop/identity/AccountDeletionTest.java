package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

/** POST /me/deletion — spec §6.1 "Hesap silme", acceptance criteria 27 and 28. */
@RecordApplicationEvents
@ExtendWith(OutputCaptureExtension.class)
class AccountDeletionTest extends AuthApiTest {

    @Autowired
    private ApplicationEvents events;

    @Autowired
    private TransactionTemplate transaction;

    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    /** Criterion 27. */
    @Test
    void deletionAnonymisesTheAccountAndRemovesItsData() {
        String email = uniqueEmail();
        assertThat(post("/register", registerBody(email, PASSWORD, true, true, true)))
                .hasStatus(202);
        UUID userId = userId(email);
        Session session = loginSession(email, userId);
        Session otherDevice = loginSession(email, userId);
        assertThat(patchAs(session.accessToken(), ME, "{\"phone\":\"+905321234567\"}"))
                .hasStatusOk();
        assertThat(postAs(session.accessToken(), ADDRESSES, addressBody("Ev", true)))
                .hasStatus(201);
        assertThat(forgotPassword(email)).hasStatus(202);

        MvcTestResult result = deleteAccount(session.accessToken(), PASSWORD);

        assertThat(result).hasStatus(204);
        assertCookieCleared(result);
        Map<String, Object> row = jdbc.sql("""
                        SELECT email::text AS email, first_name, last_name, phone, status, deleted_at IS NOT NULL AS deleted
                        FROM shop.users WHERE id = :id
                        """).param("id", userId).query().singleRow();
        assertThat(row)
                .containsEntry("email", "deleted:" + userId)
                .containsEntry("first_name", null)
                .containsEntry("last_name", null)
                .containsEntry("phone", null)
                .containsEntry("status", "DELETED")
                .containsEntry("deleted", true);
        assertThat(count("SELECT count(*) FROM shop.user_roles WHERE user_id = :id", userId))
                .isZero();
        assertThat(count("SELECT count(*) FROM shop.addresses WHERE user_id = :id", userId))
                .isZero();
        assertThat(count("SELECT count(*) FROM shop.user_tokens WHERE user_id = :id", userId))
                .isZero();
        assertThat(count("SELECT count(*) FROM shop.refresh_tokens WHERE user_id = :id", userId))
                .isZero();
        // Legal evidence stays: membership, privacy, commercial messages. The commercial message consent ends.
        assertThat(jdbc.sql("""
                        SELECT type, revoked_at IS NOT NULL AS revoked FROM shop.user_consents
                        WHERE user_id = :id ORDER BY type
                        """).param("id", userId).query().listOfRows())
                .extracting(c -> c.get("type"), c -> c.get("revoked"))
                .containsExactly(
                        tuple("COMMERCIAL_MESSAGE", true),
                        tuple("MEMBERSHIP_AGREEMENT", false),
                        tuple("PRIVACY_NOTICE", false));
        assertThat(events.stream(UserDeleted.class)).containsExactly(new UserDeleted(userId));

        assertProblem(login(email, PASSWORD), 401, "AUTH_INVALID_CREDENTIALS");
        assertProblem(postWithCookie("/refresh", otherDevice.refreshToken()), 401, "AUTH_REFRESH_INVALID");
        assertProblem(getAs(session.accessToken(), ME), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(getAs(session.accessToken(), ADDRESSES), 401, "AUTH_UNAUTHENTICATED");

        // The address is free again.
        UUID newUser = registeredUser(email);
        assertThat(newUser).isNotEqualTo(userId);
        assertThat(mailsTo(email)).noneMatch(mail -> mail.subject().equals(EXISTING_ACCOUNT_SUBJECT));
        // The anonymised value is no address: it can be neither registered nor used to log in or reset.
        String anonymised = "deleted:" + userId;
        ProfileTest.assertFieldError(
                post("/register", registerBody(anonymised, PASSWORD, true, true, false)), "email", "Email");
        assertProblem(login(anonymised, PASSWORD), 401, "AUTH_INVALID_CREDENTIALS");
        assertThat(forgotPassword(anonymised)).hasStatus(400);
    }

    /**
     * The user becomes an admin while the deletion waits for the user row (after it found no admin role). The
     * deletion must not then lock the ADMIN role after the user row: it rolls back and starts again in the role → user
     * order, and the last-admin rule applies.
     */
    @Test
    void accountThatBecomesAdminDuringTheDeletionIsCheckedAsAdmin(CapturedOutput output) throws Exception {
        retireOtherActiveAdmins();
        Session session = newSession();
        setStatus(session.userId(), "ACTIVE");
        CountDownLatch rowLocked = new CountDownLatch(1);
        CountDownLatch grant = new CountDownLatch(1);
        Future<?> promotion = pool.submit(() -> transaction.executeWithoutResult(status -> {
            jdbc.sql("SELECT id FROM shop.users WHERE id = :id FOR UPDATE")
                    .param("id", session.userId())
                    .query(UUID.class)
                    .single();
            rowLocked.countDown();
            awaitLatch(grant);
            jdbc.sql(
                            "INSERT INTO shop.user_roles (user_id, role_id) SELECT :id, id FROM shop.roles WHERE code = 'ADMIN'")
                    .param("id", session.userId())
                    .update();
        }));
        assertThat(rowLocked.await(30, TimeUnit.SECONDS)).isTrue();

        Future<MvcTestResult> deletion = pool.submit(() -> deleteAccount(session.accessToken(), PASSWORD));
        // It has read the roles and waits for the row lock.
        assertThatThrownBy(() -> deletion.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
        grant.countDown();
        promotion.get(30, TimeUnit.SECONDS);

        assertProblem(deletion.get(30, TimeUnit.SECONDS), 409, "ACCOUNT_LAST_ADMIN");
        assertThat(userStatus(session.userId())).isEqualTo("ACTIVE");
        assertThat(output.getAll()).contains("Account deletion of user " + session.userId() + " restarted");
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("latch timed out");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void wrongPasswordChangesNothing() {
        Session session = newSession();

        assertProblem(
                deleteAccount(session.accessToken(), "Wrong-Password-123"), 400, "AUTH_CURRENT_PASSWORD_INCORRECT");

        assertThat(userStatus(session.userId())).isEqualTo("PENDING_VERIFICATION");
        assertThat(events.stream(UserDeleted.class)).isEmpty();
        assertThat(postWithCookie("/refresh", session.refreshToken())).hasStatusOk();
        assertThat(jdbc.sql("SELECT failed_login_count FROM shop.users WHERE id = :id")
                        .param("id", session.userId())
                        .query(Integer.class)
                        .single())
                .isZero();
    }

    @Test
    void invalidRequestsAreRejected() {
        Session session = newSession();

        ProfileTest.assertFieldError(postAs(session.accessToken(), ME + "/deletion", "{}"), "password", "NotBlank");
        assertProblem(deleteAccount(null, PASSWORD), 401, "AUTH_UNAUTHENTICATED");
        Session banned = newSession();
        setStatus(banned.userId(), "BANNED");
        assertProblem(deleteAccount(banned.accessToken(), PASSWORD), 403, "AUTH_ACCOUNT_DISABLED");
        assertThat(userStatus(session.userId())).isEqualTo("PENDING_VERIFICATION");
    }

    /**
     * Criterion 28: the last ACTIVE admin cannot delete itself. A banned admin does not count; another active one does.
     */
    @Test
    void lastActiveAdminCannotDeleteItself() {
        retireOtherActiveAdmins();
        Session admin = activeAdminSession();

        assertProblem(deleteAccount(admin.accessToken(), PASSWORD), 409, "ACCOUNT_LAST_ADMIN");

        Session banned = activeAdminSession();
        setStatus(banned.userId(), "BANNED");
        assertProblem(deleteAccount(admin.accessToken(), PASSWORD), 409, "ACCOUNT_LAST_ADMIN");
        assertThat(userStatus(admin.userId())).isEqualTo("ACTIVE");

        Session second = activeAdminSession();
        assertThat(deleteAccount(admin.accessToken(), PASSWORD)).hasStatus(204);
        assertThat(userStatus(admin.userId())).isEqualTo("DELETED");
        assertProblem(deleteAccount(second.accessToken(), PASSWORD), 409, "ACCOUNT_LAST_ADMIN");
    }

    /** Two admins delete each other at once: the ADMIN role lock lets one through, the other is then the last. */
    @Test
    void concurrentDeletionOfTheLastTwoAdminsLeavesOne() throws Exception {
        retireOtherActiveAdmins();
        Session first = activeAdminSession();
        Session second = activeAdminSession();
        CountDownLatch start = new CountDownLatch(1);

        Future<MvcTestResult> a = pool.submit(() -> {
            start.await();
            return deleteAccount(first.accessToken(), PASSWORD);
        });
        Future<MvcTestResult> b = pool.submit(() -> {
            start.await();
            return deleteAccount(second.accessToken(), PASSWORD);
        });
        start.countDown();

        List<Integer> statuses = List.of(
                a.get(30, TimeUnit.SECONDS).getResponse().getStatus(),
                b.get(30, TimeUnit.SECONDS).getResponse().getStatus());
        assertThat(statuses).containsExactlyInAnyOrder(204, 409);
        assertThat(List.of(userStatus(first.userId()), userStatus(second.userId())))
                .containsExactlyInAnyOrder("ACTIVE", "DELETED");
    }

    /**
     * The database is shared with other tests, which leave admins behind. Banning them keeps them admins (the
     * first-admin creation still sees one) but takes them out of the "other active admin" count.
     */
    private void retireOtherActiveAdmins() {
        jdbc.sql("""
                        UPDATE shop.users SET status = 'BANNED'
                        WHERE status = 'ACTIVE' AND id IN (
                            SELECT ur.user_id FROM shop.user_roles ur
                            JOIN shop.roles r ON r.id = ur.role_id WHERE r.code = 'ADMIN')
                        """).update();
    }

    private int count(String sql, UUID userId) {
        return jdbc.sql(sql).param("id", userId).query(Integer.class).single();
    }
}
