package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.Permissions;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** {@link IdentityApi}, what identity offers to ordering (spec F4 §5.1, §8). */
class IdentityModuleApiTest extends AuthApiTest {

    @Autowired
    private IdentityApi identity;

    @Autowired
    private TransactionTemplate transaction;

    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    @Test
    void customerHasNameEmailAndVerification() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);

        assertThat(lockCustomer(userId)).isEqualTo(new CustomerAccount(userId, "Ayşe", "Yılmaz", email, false));

        assertThat(verifyEmail(verificationToken(email))).hasStatus(204);
        assertThat(lockCustomer(userId).emailVerified()).isTrue();
    }

    /** The access token outlives the account by up to 15 minutes (ADR-0003). */
    @Test
    void deletedBannedAndUnknownAccountsAreNoCustomers() {
        UUID deleted = registeredUser(uniqueEmail());
        markDeleted(deleted);
        UUID banned = registeredUser(uniqueEmail());
        setStatus(banned, "BANNED");

        assertRefused(deleted, 401, "AUTH_UNAUTHENTICATED");
        assertRefused(UUID.randomUUID(), 401, "AUTH_UNAUTHENTICATED");
        assertRefused(banned, 403, "AUTH_ACCOUNT_DISABLED");
    }

    @Test
    void customerIsFoundUnlessTheAccountIsDeleted() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        assertThat(identity.findCustomer(userId)).contains(new CustomerAccount(userId, "Ayşe", "Yılmaz", email, false));

        setStatus(userId, "BANNED");
        assertThat(identity.findCustomer(userId)).isPresent();

        UUID deleted = registeredUser(uniqueEmail());
        markDeleted(deleted);
        assertThat(identity.findCustomer(deleted)).isEmpty();
        assertThat(identity.findCustomer(UUID.randomUUID())).isEmpty();
    }

    @Test
    void manyCustomersAreFoundAtOnce() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        UUID banned = registeredUser(uniqueEmail());
        setStatus(banned, "BANNED");
        UUID deleted = registeredUser(uniqueEmail());
        markDeleted(deleted);

        assertThat(identity.findCustomers(Set.of(userId, banned, deleted, UUID.randomUUID())))
                .contains(new CustomerAccount(userId, "Ayşe", "Yılmaz", email, false))
                .extracting(CustomerAccount::id)
                .containsExactlyInAnyOrder(userId, banned);
        assertThat(identity.findCustomers(Set.of())).isEmpty();
    }

    /** Spec F5 §5: what counts is the account as it is now, not the access token. */
    @Test
    void permissionIsReadFromTheStoredRoles() {
        UUID admin = activeAdminSession().userId();
        identity.requirePermission(admin, Permissions.ORDER_MANAGE);

        assertDenied(admin, "order:unknown", 403, "AUTH_ACCESS_DENIED");
        assertDenied(registeredUser(uniqueEmail()), Permissions.ORDER_MANAGE, 403, "AUTH_ACCESS_DENIED");
        assertDenied(UUID.randomUUID(), Permissions.ORDER_MANAGE, 401, "AUTH_UNAUTHENTICATED");
        setStatus(admin, "BANNED");
        assertDenied(admin, Permissions.ORDER_MANAGE, 403, "AUTH_ACCOUNT_DISABLED");
        markDeleted(admin);
        assertDenied(admin, Permissions.ORDER_MANAGE, 401, "AUTH_UNAUTHENTICATED");
    }

    private void assertDenied(UUID userId, String permission, int status, String code) {
        assertThatThrownBy(() -> identity.requirePermission(userId, permission))
                .isInstanceOfSatisfying(DomainException.class, ex -> {
                    assertThat(ex.status().value()).isEqualTo(status);
                    assertThat(ex.code()).isEqualTo(code);
                });
    }

    @Test
    void lockNeedsTheTransactionOfTheCaller() {
        UUID userId = registeredUser(uniqueEmail());

        assertThatThrownBy(() -> identity.lockCustomer(userId)).isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void accountCannotBeDeletedWhileItsCustomerIsLocked() throws Exception {
        Session session = newSession();

        Future<MvcTestResult> deletion = transaction.execute(status -> {
            identity.lockCustomer(session.userId());
            Future<MvcTestResult> waiting = pool.submit(() -> deleteAccount(session.accessToken(), PASSWORD));
            assertThatThrownBy(() -> waiting.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            return waiting;
        });

        assertThat(deletion.get(30, TimeUnit.SECONDS)).hasStatus(204);
        assertRefused(session.userId(), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void customerCanBeLockedTwiceAtOnce() {
        UUID userId = registeredUser(uniqueEmail());

        CustomerAccount second = transaction.execute(status -> {
            identity.lockCustomer(userId);
            try {
                return pool.submit(() -> lockCustomer(userId)).get(10, TimeUnit.SECONDS);
            } catch (Exception ex) {
                throw new IllegalStateException("The second lock waited for the first", ex);
            }
        });

        assertThat(second.id()).isEqualTo(userId);
    }

    @Test
    void addressIsFoundForItsOwnerOnly() {
        Session owner = newSession();
        UUID addressId = UUID.fromString(body(postAs(owner.accessToken(), ADDRESSES, addressBody("Ev", null)))
                .get("id")
                .asString());

        assertThat(identity.address(owner.userId(), addressId))
                .contains(new CustomerAddress(
                        addressId,
                        "Ayşe Yılmaz",
                        "+905321234567",
                        "Ankara",
                        "Çankaya",
                        "Atatürk Bulvarı No: 1 Daire: 2",
                        "06420"));
        assertThat(identity.address(registeredUser(uniqueEmail()), addressId)).isEmpty();
        assertThat(identity.address(owner.userId(), UUID.randomUUID())).isEmpty();
    }

    @Test
    void personalDataStaysOutOfLogs() {
        UUID id = UUID.randomUUID();

        assertThat(new CustomerAccount(id, "Ayşe", "Yılmaz", "ayse@example.com", true))
                .hasToString("CustomerAccount[id=" + id + "]");
        assertThat(new CustomerAddress(id, "Ayşe Yılmaz", "+905321234567", "Ankara", "Çankaya", "Cadde 1", "06420"))
                .hasToString("CustomerAddress[id=" + id + "]");
    }

    private CustomerAccount lockCustomer(UUID userId) {
        return transaction.execute(status -> identity.lockCustomer(userId));
    }

    private void assertRefused(UUID userId, int status, String code) {
        assertThatThrownBy(() -> lockCustomer(userId)).isInstanceOfSatisfying(DomainException.class, ex -> {
            assertThat(ex.code()).isEqualTo(code);
            assertThat(ex.status().value()).isEqualTo(status);
        });
    }
}
