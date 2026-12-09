package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggerConfiguration;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Acceptance criterion 32: the auth flows, the e-mail flows included, leave no password, token or e-mail address in the
 * logs; the lockout and rate limit flows (1.4) included. Debug logging of the
 * application, Spring MVC and Spring Security is switched on for this test only (and restored afterwards), so that
 * request and response bodies would show up if they leaked.
 */
@ExtendWith(OutputCaptureExtension.class)
class AuthLoggingTest extends AuthApiTest {

    private static final List<String> DEBUG_LOGGERS =
            List.of("com.kovan.shop", "org.springframework.web", "org.springframework.security");

    private final LoggingSystem logging = LoggingSystem.get(getClass().getClassLoader());
    private final Map<String, LogLevel> originalLevels = new LinkedHashMap<>();

    /** After the context has started: Spring Boot's logging initialisation would otherwise reset the levels. */
    @BeforeEach
    void enableDebugLogging() {
        for (String logger : DEBUG_LOGGERS) {
            LoggerConfiguration configuration = logging.getLoggerConfiguration(logger);
            originalLevels.put(logger, configuration == null ? null : configuration.getConfiguredLevel());
            logging.setLogLevel(logger, LogLevel.DEBUG);
        }
    }

    @AfterEach
    void restoreLogLevels() {
        originalLevels.forEach(logging::setLogLevel);
    }

    @Test
    void secretsDoNotReachTheLogs(CapturedOutput output) {
        String email = uniqueEmail();
        String otherEmail = uniqueEmail();
        List<String> secrets = new ArrayList<>(List.of(PASSWORD, "Wrong-Password-123", email, otherEmail));

        register(email, PASSWORD);
        register(email, PASSWORD);
        login(email, "Wrong-Password-123");
        login(otherEmail, "Wrong-Password-123");
        MvcTestResult first = login(email, PASSWORD);
        secrets.add(accessToken(first));
        secrets.add(refreshCookieValue(first));
        MvcTestResult second = postWithCookie("/refresh", refreshCookieValue(first));
        secrets.add(accessToken(second));
        secrets.add(refreshCookieValue(second));
        postWithCookie("/refresh", refreshCookieValue(first)); // reuse
        MvcTestResult third = login(email, PASSWORD);
        secrets.add(accessToken(third));
        secrets.add(refreshCookieValue(third));
        postWithCookie("/logout", refreshCookieValue(third));
        MvcTestResult fourth = login(email, PASSWORD);
        secrets.add(accessToken(fourth));
        secrets.add(refreshCookieValue(fourth));
        MvcTestResult logoutAll = mvc.post()
                .uri(AUTH + "/logout-all")
                .header(X_REQUESTED_WITH, "XMLHttpRequest")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(fourth))
                .exchange();
        assertThat(logoutAll).hasStatus(204);

        // E-mail flows (1.3): verification, resend, forgot and reset password.
        String verification = verificationToken(email);
        secrets.add(verification);
        MvcTestResult fifth = login(email, PASSWORD);
        secrets.add(accessToken(fifth));
        secrets.add(refreshCookieValue(fifth));
        assertThat(resendVerification(accessToken(fifth))).hasStatus(202);
        String resent = verificationToken(email);
        secrets.add(resent);
        assertThat(verifyEmail(verification)).hasStatus(400);
        String wrongVerifyPassword = "Yanlış-Doğrulama-Şifresi-5";
        secrets.add(wrongVerifyPassword);
        assertThat(verifyEmail(resent, wrongVerifyPassword)).hasStatus(400);
        assertThat(verifyEmail(resent, PASSWORD)).hasStatus(204);
        assertThat(forgotPassword(email)).hasStatus(202);
        assertThat(forgotPassword(otherEmail)).hasStatus(202);
        String reset = resetToken(email);
        secrets.add(reset);
        String newPassword = "Yeni-Petek-Şifresi-7";
        secrets.add(newPassword);
        assertThat(resetPassword(reset, email)).hasStatus(400);
        assertThat(resetPassword(reset, newPassword)).hasStatus(204);

        // Lockout (1.4): a registered and an unknown e-mail locked, the lock mail, a locked login.
        String lockedEmail = uniqueEmail();
        String unknownEmail = uniqueEmail();
        secrets.add(lockedEmail);
        secrets.add(unknownEmail);
        register(lockedEmail, PASSWORD);
        for (int attempt = 1; attempt <= 5; attempt++) {
            login(lockedEmail, "Wrong-Password-123");
            login(unknownEmail, "Wrong-Password-123");
        }
        assertThat(login(lockedEmail, PASSWORD)).hasStatus(429);
        assertThat(login(unknownEmail, PASSWORD)).hasStatus(429);

        // Rate limit (1.4): forgot-password per e-mail.
        for (int attempt = 1; attempt <= 4; attempt++) {
            forgotPassword(lockedEmail);
        }
        assertThat(forgotPassword(lockedEmail)).hasStatus(429);

        // Account (1.5): profile, address, password change, deletion.
        MvcTestResult sixth = login(email, newPassword);
        String accountToken = accessToken(sixth);
        secrets.add(accountToken);
        secrets.add(refreshCookieValue(sixth));
        String phone = "+905321234567";
        secrets.add(phone);
        assertThat(patchAs(accountToken, ME, "{\"phone\":\"%s\",\"commercialMessageConsent\":true}".formatted(phone)))
                .hasStatusOk();
        assertThat(postAs(accountToken, ADDRESSES, addressBody("Ev", true))).hasStatus(201);
        assertThat(getAs(accountToken, ADDRESSES)).hasStatusOk();
        String wrongCurrent = "Yanlış-Mevcut-Şifre-3";
        secrets.add(wrongCurrent);
        assertThat(changePassword(accountToken, wrongCurrent, "Başka-Petek-Şifresi-8"))
                .hasStatus(400);
        // Invalid bodies: the rejected values must not reach the logs (Spring logs resolved exceptions at DEBUG).
        String commonPassword = "qwerty12345";
        String longPassword = "Çok-Uzun-Bir-Şifre-".repeat(5);
        String invalidPhone = "+9053212ABCDE";
        String invalidName = "Ayşe<script>9";
        String deletionTooLong = "Silme-Şifresi-".repeat(10);
        secrets.addAll(List.of(commonPassword, longPassword, invalidPhone, invalidName, deletionTooLong));
        assertThat(changePassword(accountToken, newPassword, commonPassword)).hasStatus(400);
        assertThat(changePassword(accountToken, newPassword, longPassword)).hasStatus(400);
        assertThat(changePassword(accountToken, longPassword, "Başka-Petek-Şifresi-8"))
                .hasStatus(400);
        assertThat(deleteAccount(accountToken, deletionTooLong)).hasStatus(400);
        assertThat(patchAs(
                        accountToken,
                        ME,
                        "{\"phone\":\"%s\",\"firstName\":\"%s\"}".formatted(invalidPhone, invalidName)))
                .hasStatus(400);
        assertThat(post("/register", registerBody(uniqueEmail(), commonPassword, true, true, false)))
                .hasStatus(400);
        String changedPassword = "Başka-Petek-Şifresi-8";
        secrets.add(changedPassword);
        assertThat(changePassword(accountToken, newPassword, changedPassword)).hasStatus(204);
        assertThat(deleteAccount(accountToken, wrongCurrent)).hasStatus(400);
        assertThat(deleteAccount(accountToken, changedPassword)).hasStatus(204);
        asyncTasks.awaitIdle();

        assertThat(output.getAll())
                .contains("Account locked after 5 failed logins")
                .contains("Unknown account locked after 5 failed logins")
                .contains("Login refused: user")
                .contains("Mail ACCOUNT_LOCKED sent to MailRecipient[u***@example.com]")
                .contains("Rate limit forgot-password-email reached")
                .contains("Profile updated: user")
                .contains("Password change refused: wrong current password")
                .contains("Password changed: user")
                .contains("Account deletion refused: wrong current password")
                .contains("Account deleted: user")
                .contains("Resolved [org.springframework.web.bind.MethodArgumentNotValidException]");
        assertThat(output.getAll())
                .contains("Login succeeded")
                .contains("Revoked refresh token reused")
                .contains("Logout everywhere")
                .contains("E-mail verification refused: wrong password")
                .contains("E-mail verified")
                .contains("Password reset: user")
                .contains("Mail PASSWORD_CHANGED sent to MailRecipient[u***@example.com]")
                // Proves that debug logging was really on.
                .contains("DEBUG");
        secrets.forEach(secret -> assertThat(output.getAll()).doesNotContain(secret));
    }
}
