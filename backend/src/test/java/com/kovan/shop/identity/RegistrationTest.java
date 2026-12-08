package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.RecordingMailSender.RecordedMail;
import com.kovan.shop.identity.domain.ConsentType;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** POST /api/v1/auth/register — spec §6.1 "Kayıt", §6.2, acceptance criteria 1–4 and 14. */
@RecordApplicationEvents
class RegistrationTest extends AuthApiTest {

    @Autowired
    private ApplicationEvents events;

    /** Criterion 1 (the verification mail itself: EmailVerificationTest). */
    @Test
    void newEmailCreatesPendingCustomerWithConsents() {
        String email = uniqueEmail();

        MvcTestResult result =
                post("/register", registerBody("  " + email.toUpperCase() + " ", PASSWORD, true, true, false));

        assertThat(result).hasStatus(202);
        assertThat(result.getResponse().getContentAsByteArray()).isEmpty();
        Map<String, Object> user = jdbc.sql(
                        "SELECT id, email::text AS email, status, password_hash, first_name, last_name FROM shop.users WHERE email = :email")
                .param("email", email)
                .query()
                .singleRow();
        UUID userId = (UUID) user.get("id");
        assertThat(user)
                .containsEntry("email", email)
                .containsEntry("status", "PENDING_VERIFICATION")
                .containsEntry("first_name", "Ayşe")
                .containsEntry("last_name", "Yılmaz");
        assertThat((String) user.get("password_hash")).startsWith("{bcrypt}").doesNotContain(PASSWORD);
        assertThat(roles(userId)).containsExactly("CUSTOMER");
        assertThat(consents(userId))
                .extracting(c -> c.get("type"), c -> c.get("document_version"), c -> c.get("ip"))
                .containsExactlyInAnyOrder(
                        tuple("MEMBERSHIP_AGREEMENT", "1.0", "127.0.0.1"), tuple("PRIVACY_NOTICE", "1.0", "127.0.0.1"));
        assertThat(events.stream(UserRegistered.class)).containsExactly(new UserRegistered(userId));
        assertThat(mailsTo(email))
                .singleElement()
                .satisfies(mail -> assertThat(mail.subject()).isEqualTo(VERIFICATION_SUBJECT));
    }

    @Test
    void commercialMessageConsentIsStoredWhenGiven() {
        String email = uniqueEmail();

        assertThat(post("/register", registerBody(email, PASSWORD, true, true, true)))
                .hasStatus(202);

        assertThat(consents(userId(email)))
                .extracting(c -> c.get("type"))
                .containsExactlyInAnyOrder(
                        ConsentType.MEMBERSHIP_AGREEMENT.name(),
                        ConsentType.PRIVACY_NOTICE.name(),
                        ConsentType.COMMERCIAL_MESSAGE.name());
    }

    /** Criterion 2: same response, nothing created, the owner gets the "you already have an account" mail. */
    @Test
    void existingEmailGetsTheSameResponseAndCreatesNothing() {
        String email = uniqueEmail();
        MvcTestResult first = register(email, PASSWORD);
        UUID userId = userId(email);
        events.clear();

        MvcTestResult second =
                post("/register", registerBody(" " + email.toUpperCase(), "Another-Password-42", true, true, true));

        assertThat(second).hasStatus(first.getResponse().getStatus());
        assertThat(second.getResponse().getContentAsByteArray())
                .isEqualTo(first.getResponse().getContentAsByteArray());
        assertThat(jdbc.sql("SELECT count(*) FROM shop.users WHERE email = :email")
                        .param("email", email)
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
        assertThat(consents(userId)).hasSize(2);
        assertThat(events.stream(UserRegistered.class)).isEmpty();
        assertThat(mailsTo(email))
                .extracting(mail -> mail.subject())
                .containsExactlyInAnyOrder(VERIFICATION_SUBJECT, EXISTING_ACCOUNT_SUBJECT);
        RecordedMail notice = lastMailTo(email, EXISTING_ACCOUNT_SUBJECT);
        // The account is not verified yet: its name may not be the address owner's, so it is not used.
        assertThat(notice.text())
                .startsWith("Merhaba,")
                .doesNotContain("Ayşe")
                .contains("http://localhost:5173/giris")
                .contains("http://localhost:5173/sifremi-unuttum")
                .doesNotContain("token=");
        assertThat(notice.html()).contains("href=\"http://localhost:5173/giris\"");
    }

    /** Once the address is verified, mails to the stored owner use the stored name. */
    @Test
    void noticeToAVerifiedAccountUsesItsName() {
        String email = uniqueEmail();
        registeredUser(email);
        assertThat(verifyEmail(verificationToken(email))).hasStatus(204);

        assertThat(register(email, PASSWORD)).hasStatus(202);

        assertThat(lastMailTo(email, EXISTING_ACCOUNT_SUBJECT).text()).startsWith("Merhaba Ayşe,");
    }

    /** Spec §6.2: names are letters (any script, with marks), spaces and . ' - only. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"Çağrı", "Şükrü-Öz", "O'Neil", "İlkay Gündoğan", "J. R.", "Zoë", "Ñandú"})
    void turkishAndOtherNamesAreAccepted(String name) {
        String email = uniqueEmail();
        String body = registerBody(email, PASSWORD, true, true, false)
                .replace("\"Ayşe\"", quoted(name))
                .replace("\"Yılmaz\"", quoted(name));

        assertThat(post("/register", body)).hasStatus(202);
    }

    /** Names reach mails: no line breaks, links, digits or markup. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "Ayşe\nVisit https://evil.example",
                "https://evil.example",
                "evil.example/x",
                "Ayşe2",
                "<b>Ayşe</b>",
                "Ayşe\tYılmaz",
                "Ayşe@evil"
            })
    void namesWithOtherCharactersAreRejected(String name) {
        for (String field : List.of("firstName", "lastName")) {
            String email = uniqueEmail();
            String original = field.equals("firstName") ? "\"Ayşe\"" : "\"Yılmaz\"";
            MvcTestResult result = post(
                    "/register",
                    registerBody(email, PASSWORD, true, true, false).replace(original, quoted(name)));

            assertProblem(result, 400, "VALIDATION_FAILED");
            assertThat(result)
                    .bodyJson()
                    .extractingPath("$.errors")
                    .asArray()
                    .extracting("field", "code")
                    .containsExactly(tuple(field, "NAME_INVALID_CHARACTERS"));
            assertNoUser(email);
        }
    }

    /** Criterion 2: a deleted account gets no mail (its address is anonymised; this guards the status as well). */
    @Test
    void deletedAccountGetsNoExistingAccountMail() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        markDeleted(userId);
        int before = mailsTo(email).size();

        assertThat(register(email, PASSWORD)).hasStatus(202);

        assertThat(mailsTo(email)).hasSize(before);
        assertThat(jdbc.sql("SELECT count(*) FROM shop.users WHERE email = :email")
                        .param("email", email)
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
    }

    /** Criterion 3. */
    @ParameterizedTest(name = "membership={0}, privacy={1}")
    @MethodSource("missingConsents")
    void requiredConsentsMustBeTrue(Object membership, Object privacy, String field, String code) {
        String email = uniqueEmail();

        MvcTestResult result = post("/register", registerBody(email, PASSWORD, membership, privacy, false));

        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactly(tuple(field, code));
        assertNoUser(email);
    }

    static Stream<Arguments> missingConsents() {
        return Stream.of(
                Arguments.of(false, true, "acceptMembershipAgreement", "AssertTrue"),
                Arguments.of(null, true, "acceptMembershipAgreement", "NotNull"),
                Arguments.of(true, false, "acceptPrivacyNotice", "AssertTrue"),
                Arguments.of(true, null, "acceptPrivacyNotice", "NotNull"));
    }

    /** Criterion 4 and the other rules of spec §6.2 for passwords. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("badPasswords")
    void passwordPolicyIsEnforced(String description, String password, String code) {
        String email = uniqueEmail();

        MvcTestResult result = register(email, password == null ? email.toUpperCase() : password);

        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactly(tuple("password", code));
        assertNoUser(email);
    }

    static Stream<Arguments> badPasswords() {
        return Stream.of(
                Arguments.of("9 characters", "Kısa-1234", "PASSWORD_TOO_SHORT"),
                Arguments.of("73 UTF-8 bytes", "ş".repeat(36) + "a", "PASSWORD_TOO_LONG"),
                Arguments.of("common, any case", "QwertyUIOP", "PASSWORD_TOO_COMMON"),
                Arguments.of("common Turkish", "Galatasaray1905", "PASSWORD_TOO_COMMON"),
                Arguments.of("common with dotted capital I", "İSTANBUL1453", "PASSWORD_TOO_COMMON"),
                Arguments.of("the e-mail itself", null, "PASSWORD_TOO_COMMON"));
    }

    @Test
    void passwordOfExactly72BytesIsAccepted() {
        assertThat(register(uniqueEmail(), "ş".repeat(36))).hasStatus(202);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("badFields")
    void otherFieldsAreValidated(String body, String field, String code) {
        MvcTestResult result = post("/register", body);

        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .contains(tuple(field, code));
    }

    static Stream<Arguments> badFields() {
        String valid = registerBody("someone@example.com", PASSWORD, true, true, false);
        return Stream.of(
                Arguments.of(valid.replace("someone@example.com", "not-an-email"), "email", "Email"),
                Arguments.of(valid.replace("someone@example.com", "   "), "email", "NotBlank"),
                Arguments.of(valid.replace("someone@example.com", "a".repeat(250) + "@example.com"), "email", "Size"),
                Arguments.of(valid.replace("\"Ayşe\"", "\"   \""), "firstName", "NotBlank"),
                Arguments.of(valid.replace("\"Yılmaz\"", "\"" + "y".repeat(51) + "\""), "lastName", "Size"),
                Arguments.of(valid.replace("\"" + PASSWORD + "\"", "null"), "password", "NotNull"));
    }

    @Test
    void namesAreTrimmed() {
        String email = uniqueEmail();
        String body = registerBody(email, PASSWORD, true, true, false).replace("\"Ayşe\"", "\"  Ayşe  \"");

        assertThat(post("/register", body)).hasStatus(202);
        assertThat(jdbc.sql("SELECT first_name FROM shop.users WHERE email = :email")
                        .param("email", email)
                        .query(String.class)
                        .single())
                .isEqualTo("Ayşe");
    }

    /** Criterion 14. */
    @Test
    void withoutXRequestedWithIsRejected() {
        String email = uniqueEmail();

        MvcTestResult result = mvc.post()
                .uri(AUTH + "/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody(email, PASSWORD, true, true, false))
                .exchange();

        assertProblem(result, 403, "AUTH_CSRF_CHECK_FAILED");
        assertNoUser(email);
    }

    private void assertNoUser(String email) {
        assertThat(jdbc.sql("SELECT count(*) FROM shop.users WHERE email = :email")
                        .param("email", email)
                        .query(Integer.class)
                        .single())
                .isZero();
    }

    private List<String> roles(UUID userId) {
        return jdbc.sql("""
                        SELECT r.code FROM shop.roles r JOIN shop.user_roles ur ON ur.role_id = r.id
                        WHERE ur.user_id = :userId
                        """).param("userId", userId).query(String.class).list();
    }

    private List<Map<String, Object>> consents(UUID userId) {
        return jdbc.sql("SELECT type, document_version, ip, granted_at FROM shop.user_consents WHERE user_id = :userId")
                .param("userId", userId)
                .query()
                .listOfRows();
    }
}
