package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Acceptance criterion 30: wrong bootstrap admin settings stop the whole application at startup. The cases themselves
 * are covered by BootstrapAdminTest; each case here starts the application in prod.
 */
class BootstrapAdminStartupTest {

    @Test
    void emailWithoutPasswordStopsStartup() {
        Map<String, String> settings = ProdStartup.validSettings();
        settings.put("app.identity.bootstrap-admin.email", "admin@shop.example");

        Throwable failure = catchThrowable(() -> ProdStartup.run(settings));

        assertThat(failure).hasStackTraceContaining("must be set together");
    }

    /** The failure names the rule; the password appears nowhere in it. */
    @Test
    void passwordAgainstThePolicyStopsStartupWithoutRevealingIt() {
        Map<String, String> settings = ProdStartup.validSettings();
        String password = "password123";
        settings.put("app.identity.bootstrap-admin.email", "admin@shop.example");
        settings.put("app.identity.bootstrap-admin.password", password);

        Throwable failure = catchThrowable(() -> ProdStartup.run(settings));

        assertThat(failure).hasStackTraceContaining("PASSWORD_TOO_COMMON");
        StringWriter trace = new StringWriter();
        failure.printStackTrace(new PrintWriter(trace));
        assertThat(trace.toString()).doesNotContain(password);
    }
}
