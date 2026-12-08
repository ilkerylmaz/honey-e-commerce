package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.kovan.shop.notification.NotificationApi;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * The mail queue is bounded (spring.task.execution.pool.queue-capacity). When it is full, handing a mail to the executor
 * throws TaskRejectedException after the transaction has committed. That is logged without the address and the request
 * still succeeds. NotificationApi is replaced, as the @Async proxy would throw, so the queue need not really fill up.
 */
@ExtendWith(OutputCaptureExtension.class)
class MailRejectionTest extends AuthApiTest {

    @MockitoBean
    private NotificationApi notifications;

    @Test
    void rejectedMailIsLoggedAndTheRequestSucceeds(CapturedOutput output) {
        doThrow(new TaskRejectedException("Executor did not accept the task"))
                .when(notifications)
                .sendEmailVerification(any(), any(), any());
        String email = uniqueEmail();

        assertThat(register(email, PASSWORD)).hasStatus(202);

        UUID userId = userId(email);
        assertThat(userStatus(userId)).isEqualTo("PENDING_VERIFICATION");
        assertThat(output.getAll())
                .contains("Could not dispatch the email verification mail for user " + userId + ": "
                        + TaskRejectedException.class.getName())
                .doesNotContain(email);
    }
}
