package com.kovan.shop.cart;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import com.kovan.shop.identity.UserDeleted;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpMethod;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

/** The cart and the favorites go with the account, in its transaction (spec F3 §8, acceptance criterion 20). */
class CartAccountDeletionTest extends CartApiTest {

    private static final String PASSWORD = "Bal-Kovani-2026!";

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    void deletingTheAccountRemovesCartAndFavorites() {
        fill(userId);
        UUID bystander = customer();
        fill(bystander);
        jdbc.sql("UPDATE shop.users SET password_hash = :hash WHERE id = :id")
                .param("hash", passwordEncoder.encode(PASSWORD))
                .param("id", userId)
                .update();

        assertThat(call(HttpMethod.POST, "/api/v1/me/deletion", userId, "{\"password\":\"" + PASSWORD + "\"}"))
                .hasStatus(204);

        assertThat(count("carts", userId)).isZero();
        assertThat(count("favorites", userId)).isZero();
        assertThat(count("carts", bystander)).isEqualTo(1);
        assertThat(count("favorites", bystander)).isEqualTo(1);
    }

    @Test
    void deletionThatIsRolledBackKeepsThem() {
        fill(userId);

        transaction.executeWithoutResult(status -> {
            events.publishEvent(new UserDeleted(userId));
            assertThat(count("carts", userId)).isZero();
            status.setRollbackOnly();
        });

        assertThat(count("carts", userId)).isEqualTo(1);
        assertThat(count("favorites", userId)).isEqualTo(1);
    }

    private void fill(UUID user) {
        ProductRow product = product("10.00", 10);
        ok(call(HttpMethod.POST, ITEMS, user, item(product.variantIds().getFirst(), 1)));
        assertThat(call(HttpMethod.PUT, FAVORITES + "/" + product.id(), user, null))
                .hasStatus(204);
    }
}
