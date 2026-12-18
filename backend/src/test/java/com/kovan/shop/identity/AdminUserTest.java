package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** Admins ban accounts and hand out the admin role (spec F5 §5.4). Acceptance criteria 19–22, 26 and 28. */
@ExtendWith(OutputCaptureExtension.class)
class AdminUserTest extends AuthApiTest {

    private static final String USERS = "/api/v1/admin/users";
    private static final String REASON = "Sahte siparişler veriyor";

    @Autowired
    private JwtEncoder jwtEncoder;

    private Session admin;
    private Session member;

    @BeforeEach
    void signIn() {
        admin = activeAdminSession();
        member = newSession();
    }

    // --- criterion 19: ban ---

    @Test
    void aBannedAccountIsLockedOutUntilTheBanIsLifted() {
        assertThat(verifyEmail(verificationToken(member.email()))).hasStatus(204);
        int mailsBefore = mailsTo(member.email()).size();

        assertThat(ban(member.userId(), REASON)).hasStatus(204);

        assertProblem(postWithCookie("/refresh", member.refreshToken()), 401, "AUTH_REFRESH_INVALID");
        assertProblem(login(member.email(), PASSWORD), 403, "AUTH_ACCOUNT_DISABLED");
        JsonNode banned = detail(member.userId());
        assertThat(banned.path("status").asString()).isEqualTo("BANNED");
        assertThat(banned.path("ban").path("reason").asString()).isEqualTo(REASON);
        assertThat(banned.path("ban").path("bannedBy").asString()).isEqualTo(admin.email());
        assertThat(banned.path("ban").path("bannedAt").asString()).isNotEmpty();
        // The user is not told.
        assertThat(mailsTo(member.email())).hasSize(mailsBefore);

        assertThat(unban(member.userId())).hasStatus(204);

        JsonNode free = detail(member.userId());
        assertThat(free.path("status").asString()).isEqualTo("ACTIVE");
        assertThat(free.path("ban").isObject()).isFalse();
        assertThat(postWithCookie("/refresh", member.refreshToken())).hasStatus(401);
        assertThat(login(member.email(), PASSWORD)).hasStatusOk();
        assertThat(logs(member.userId()))
                .containsExactly(
                        "USER_BANNED {\"status\": \"ACTIVE\"} {\"status\": \"BANNED\"}",
                        "USER_UNBANNED {\"status\": \"BANNED\"} {\"status\": \"ACTIVE\"}");
    }

    @Test
    void anUnverifiedAccountStillHasToVerifyAfterABan() {
        assertThat(ban(member.userId(), REASON)).hasStatus(204);
        assertThat(unban(member.userId())).hasStatus(204);

        assertThat(userStatus(member.userId())).isEqualTo("PENDING_VERIFICATION");
    }

    @Test
    void aBanIsNeitherRepeatedNorLiftedTwice() {
        assertProblem(unban(member.userId()), 409, "USER_STATUS_CONFLICT");
        assertThat(ban(member.userId(), REASON)).hasStatus(204);
        assertProblem(ban(member.userId(), "Başka bir neden"), 409, "USER_STATUS_CONFLICT");

        assertThat(detail(member.userId()).path("ban").path("reason").asString())
                .isEqualTo(REASON);
        assertThat(logs(member.userId())).hasSize(1);
    }

    @Test
    void theReasonIsOneLineOfText() {
        assertReasonRefused(" ab ", "Size");
        assertReasonRefused("a".repeat(501), "Size");
        assertReasonRefused("bir\niki", "REASON_INVALID_CHARACTERS");
        assertReasonRefused(null, "NotNull");
        assertThat(userStatus(member.userId())).isEqualTo("PENDING_VERIFICATION");

        assertThat(ban(member.userId(), "  " + "a".repeat(500) + "  ")).hasStatus(204);
    }

    private void assertReasonRefused(String reason, String code) {
        MvcTestResult result = ban(member.userId(), reason);
        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("reason");
        assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo(code);
    }

    // --- criterion 20: role ---

    @Test
    void aNewAdminSeesThePanelAfterTheNextRefresh() {
        setStatus(member.userId(), "ACTIVE");

        assertThat(grant(member.userId())).hasStatus(204);
        assertThat(grant(member.userId())).hasStatus(204);

        assertProblem(getAs(member.accessToken(), USERS), 403, "AUTH_ACCESS_DENIED");
        String token = accessToken(postWithCookie("/refresh", member.refreshToken()));
        assertThat(getAs(token, USERS)).hasStatusOk();
        assertThat(roles(member.userId())).containsExactly("ADMIN", "CUSTOMER");
        assertThat(logs(member.userId()))
                .containsExactly(
                        "ADMIN_ROLE_GRANTED {\"roles\": [\"CUSTOMER\"]} {\"roles\": [\"ADMIN\", \"CUSTOMER\"]}");
    }

    @Test
    void aFormerAdminLogsInAsACustomer() {
        Session other = activeAdminSession();
        jdbc.sql("""
                        DELETE FROM shop.user_roles WHERE user_id = :id
                          AND role_id = (SELECT id FROM shop.roles WHERE code = 'CUSTOMER')
                        """).param("id", other.userId()).update();

        assertThat(revoke(other.userId())).hasStatus(204);
        assertThat(revoke(other.userId())).hasStatus(204);

        assertProblem(postWithCookie("/refresh", other.refreshToken()), 401, "AUTH_REFRESH_INVALID");
        Session customer = loginSession(other.email(), other.userId());
        assertProblem(getAs(customer.accessToken(), USERS), 403, "AUTH_ACCESS_DENIED");
        assertThat(roles(other.userId())).containsExactly("CUSTOMER");
        assertThat(logs(other.userId()))
                .containsExactly("ADMIN_ROLE_REVOKED {\"roles\": [\"ADMIN\"]} {\"roles\": [\"CUSTOMER\"]}");
    }

    @Test
    void onlyAnActiveAccountBecomesAnAdmin() {
        assertProblem(grant(member.userId()), 409, "USER_STATUS_CONFLICT");
        assertThat(ban(member.userId(), REASON)).hasStatus(204);
        assertProblem(grant(member.userId()), 409, "USER_STATUS_CONFLICT");

        assertThat(roles(member.userId())).containsExactly("CUSTOMER");
    }

    @Test
    void aBannedAdminLosesTheRoleOnlyIfItIsTaken() {
        Session other = activeAdminSession();
        assertThat(ban(other.userId(), REASON)).hasStatus(204);
        assertThat(roles(other.userId())).contains("ADMIN");

        assertThat(revoke(other.userId())).hasStatus(204);

        assertThat(roles(other.userId())).containsExactly("CUSTOMER");
        assertThat(userStatus(other.userId())).isEqualTo("BANNED");
    }

    // --- criterion 21: protection ---

    @Test
    void nobodyBansOrDemotesThemselves() {
        assertProblem(ban(admin.userId(), REASON), 409, "USER_SELF_CHANGE");
        assertProblem(revoke(admin.userId()), 409, "USER_SELF_CHANGE");

        assertThat(userStatus(admin.userId())).isEqualTo("ACTIVE");
        assertThat(roles(admin.userId())).contains("ADMIN");
        assertThat(logs(admin.userId())).isEmpty();
    }

    /** Only an admin who is not ACTIVE can meet the last one who is. */
    @Test
    void theLastActiveAdminStays() {
        Session last = activeAdminSession();
        setStatus(admin.userId(), "PENDING_VERIFICATION");
        retireActiveAdminsBut(last.userId());

        assertProblem(ban(last.userId(), REASON), 409, "ACCOUNT_LAST_ADMIN");
        assertProblem(revoke(last.userId()), 409, "ACCOUNT_LAST_ADMIN");

        assertThat(userStatus(last.userId())).isEqualTo("ACTIVE");
        assertThat(roles(last.userId())).contains("ADMIN");
    }

    @Test
    void ofTwoAdminsWhoBanEachOtherOneStays() throws Exception {
        for (int round = 0; round < 5; round++) {
            resetLimits();
            Session first = activeAdminSession();
            Session second = activeAdminSession();

            List<MvcTestResult> results = together(
                    () -> ban(first.accessToken(), second.userId(), REASON),
                    () -> ban(second.accessToken(), first.userId(), REASON));

            assertOneRefused(results);
            assertThat(List.of(userStatus(first.userId()), userStatus(second.userId())))
                    .containsExactlyInAnyOrder("ACTIVE", "BANNED");
        }
    }

    @Test
    void ofTwoAdminsWhoDemoteEachOtherOneStays() throws Exception {
        Session second = activeAdminSession();

        List<MvcTestResult> results = together(
                () -> deleteAs(admin.accessToken(), USERS + "/" + second.userId() + "/admin-role"),
                () -> deleteAs(second.accessToken(), USERS + "/" + admin.userId() + "/admin-role"));

        assertOneRefused(results);
    }

    private static void assertOneRefused(List<MvcTestResult> results) {
        assertThat(results)
                .extracting(result -> result.getResponse().getStatus())
                .containsExactlyInAnyOrder(204, 403);
    }

    // --- criteria 22 and 28: access ---

    @Test
    void anOldTokenChangesNothing() {
        Session banned = activeAdminSession();
        Session demoted = activeAdminSession();
        assertThat(ban(banned.userId(), REASON)).hasStatus(204);
        assertThat(revoke(demoted.userId())).hasStatus(204);
        setStatus(member.userId(), "ACTIVE");

        assertRefusedEverywhere(banned.accessToken(), "AUTH_ACCOUNT_DISABLED");
        assertRefusedEverywhere(demoted.accessToken(), "AUTH_ACCESS_DENIED");

        assertThat(userStatus(member.userId())).isEqualTo("ACTIVE");
        assertThat(roles(member.userId())).containsExactly("CUSTOMER");
        assertThat(logs(member.userId())).isEmpty();
    }

    private void assertRefusedEverywhere(String token, String code) {
        String path = USERS + "/" + member.userId();
        assertProblem(ban(token, member.userId(), REASON), 403, code);
        assertProblem(deleteAs(token, path + "/ban"), 403, code);
        assertProblem(putAs(token, path + "/admin-role", null), 403, code);
        assertProblem(deleteAs(token, path + "/admin-role"), 403, code);
    }

    @ParameterizedTest
    @CsvSource({
        "GET,''",
        "GET,/{id}",
        "POST,/{id}/ban",
        "DELETE,/{id}/ban",
        "PUT,/{id}/admin-role",
        "DELETE,/{id}/admin-role"
    })
    void onlyUserManagersGetIn(String method, String path) {
        HttpMethod verb = HttpMethod.valueOf(method);
        String uri = USERS + path.replace("{id}", member.userId().toString());
        String body = verb == HttpMethod.POST ? "{\"reason\":\"" + REASON + "\"}" : null;
        String otherAdmin = token(admin.userId(), "order:manage", "dashboard:read");

        assertProblem(bearer(verb, uri, null, body), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(bearer(verb, uri, member.accessToken(), body), 403, "AUTH_ACCESS_DENIED");
        assertProblem(bearer(verb, uri, otherAdmin, body), 403, "AUTH_ACCESS_DENIED");
        assertThat(logs(member.userId())).isEmpty();
    }

    @Test
    void aDeletedOrUnknownAccountIsNotChanged() {
        assertThat(deleteAccount(member.accessToken(), PASSWORD)).hasStatus(204);

        for (UUID id : List.of(member.userId(), UUID.randomUUID())) {
            assertProblem(ban(id, REASON), 404, "RESOURCE_NOT_FOUND");
            assertProblem(unban(id), 404, "RESOURCE_NOT_FOUND");
            assertProblem(grant(id), 404, "RESOURCE_NOT_FOUND");
            assertProblem(revoke(id), 404, "RESOURCE_NOT_FOUND");
        }
        assertProblem(getAs(admin.accessToken(), USERS + "/" + UUID.randomUUID()), 404, "RESOURCE_NOT_FOUND");
        JsonNode deleted = detail(member.userId());
        assertThat(deleted.path("status").asString()).isEqualTo("DELETED");
        assertThat(deleted.path("email").asString("")).isEmpty();
        assertThat(deleted.path("roles").size()).isZero();
    }

    // --- detail ---

    @Test
    void theDetailShowsTheAccount() {
        assertThat(patchAs(member.accessToken(), ME, "{\"phone\":\"+905321234567\",\"commercialMessageConsent\":true}"))
                .hasStatusOk();

        JsonNode user = detail(member.userId());

        assertThat(user.path("email").asString()).isEqualTo(member.email());
        assertThat(user.path("firstName").asString()).isEqualTo("Ayşe");
        assertThat(user.path("lastName").asString()).isEqualTo("Yılmaz");
        assertThat(user.path("phone").asString()).isEqualTo("+905321234567");
        assertThat(user.path("status").asString()).isEqualTo("PENDING_VERIFICATION");
        assertThat(user.path("commercialMessageConsent").asBoolean()).isTrue();
        assertThat(user.path("createdAt").asString()).isNotEmpty();
        assertThat(user.path("emailVerifiedAt").asString("")).isEmpty();
        assertThat(user.path("lockedUntil").asString("")).isEmpty();
    }

    @Test
    void aLoginLockIsShownWhileItLasts() {
        for (int i = 0; i < 5; i++) {
            login(member.email(), "Yanlis-Sifre-2026!");
        }
        assertThat(detail(member.userId()).path("lockedUntil").asString("")).isNotEmpty();

        clock.advance(Duration.ofHours(2));
        MvcTestResult later = getAs(token(admin.userId(), "user:manage"), USERS + "/" + member.userId());

        assertThat(later).hasStatusOk();
        assertThat(body(later).path("lockedUntil").asString("")).isEmpty();
    }

    /** The account of the admin is named as long as it exists. */
    @Test
    void theAdminWhoBannedMayBeGone() {
        Session other = activeAdminSession();
        assertThat(ban(other.accessToken(), member.userId(), REASON)).hasStatus(204);
        assertThat(deleteAccount(other.accessToken(), PASSWORD)).hasStatus(204);

        JsonNode ban = detail(member.userId()).path("ban");

        assertThat(ban.path("reason").asString()).isEqualTo(REASON);
        assertThat(ban.path("bannedBy").asString("")).isEmpty();
    }

    // --- criterion 26 ---

    @Test
    void neitherLogNamesTheUser(CapturedOutput output) {
        setStatus(member.userId(), "ACTIVE");
        assertThat(getAs(admin.accessToken(), USERS + "?q=" + member.email())).hasStatusOk();
        assertThat(grant(member.userId())).hasStatus(204);
        assertThat(revoke(member.userId())).hasStatus(204);
        assertThat(ban(member.userId(), REASON)).hasStatus(204);
        assertThat(unban(member.userId())).hasStatus(204);

        assertThat(output.getAll())
                .contains("USER_BANNED: user " + member.userId())
                .doesNotContain(member.email(), REASON, "Yılmaz");
        assertThat(logs(member.userId())).hasSize(4);
        assertThat(jdbc.sql("SELECT to_jsonb(l)::text FROM shop.audit_logs l WHERE entity_id = :id")
                        .param("id", member.userId())
                        .query(String.class)
                        .list())
                .hasSize(4)
                .allSatisfy(entry -> assertThat(entry)
                        .contains("\"entity_label\": null")
                        .doesNotContain(member.email(), REASON, "Ayşe", "Yılmaz"));
    }

    // --- helpers ---

    private MvcTestResult ban(UUID userId, String reason) {
        return ban(admin.accessToken(), userId, reason);
    }

    private MvcTestResult ban(String token, UUID userId, String reason) {
        return postAs(token, USERS + "/" + userId + "/ban", "{\"reason\":" + quoted(reason) + "}");
    }

    private MvcTestResult unban(UUID userId) {
        return deleteAs(admin.accessToken(), USERS + "/" + userId + "/ban");
    }

    private MvcTestResult grant(UUID userId) {
        return putAs(admin.accessToken(), USERS + "/" + userId + "/admin-role", null);
    }

    private MvcTestResult revoke(UUID userId) {
        return deleteAs(admin.accessToken(), USERS + "/" + userId + "/admin-role");
    }

    private JsonNode detail(UUID userId) {
        MvcTestResult result = getAs(admin.accessToken(), USERS + "/" + userId);
        assertThat(result).hasStatusOk();
        return body(result);
    }

    private List<String> roles(UUID userId) {
        return jdbc.sql("""
                        SELECT r.code FROM shop.user_roles ur JOIN shop.roles r ON r.id = ur.role_id
                        WHERE ur.user_id = :id ORDER BY r.code
                        """).param("id", userId).query(String.class).list();
    }

    /** "ACTION before after" of what was logged about the account, oldest first. */
    private List<String> logs(UUID userId) {
        return jdbc.sql("""
                        SELECT action || ' ' || before::text || ' ' || after::text FROM shop.audit_logs
                        WHERE entity_type = 'USER' AND entity_id = :id ORDER BY created_at
                        """).param("id", userId).query(String.class).list();
    }

    /** The database is shared with other tests, which leave admins behind. */
    private void retireActiveAdminsBut(UUID userId) {
        jdbc.sql("""
                        UPDATE shop.users SET status = 'BANNED'
                        WHERE status = 'ACTIVE' AND id <> :id AND id IN (
                            SELECT ur.user_id FROM shop.user_roles ur
                            JOIN shop.roles r ON r.id = ur.role_id WHERE r.code = 'ADMIN')
                        """).param("id", userId).update();
    }

    private String token(UUID userId, String... permissions) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("kovan-shop")
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(15)))
                .claim("sid", UUID.randomUUID().toString())
                .claim("roles", List.of("ADMIN"))
                .claim("perms", List.of(permissions))
                .build();
        return jwtEncoder
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();
    }

    private static List<MvcTestResult> together(Callable<MvcTestResult> first, Callable<MvcTestResult> second)
            throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<MvcTestResult> one = pool.submit(() -> {
                start.await();
                return first.call();
            });
            Future<MvcTestResult> two = pool.submit(() -> {
                start.await();
                return second.call();
            });
            start.countDown();
            return List.of(one.get(30, TimeUnit.SECONDS), two.get(30, TimeUnit.SECONDS));
        }
    }
}
