package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.TestUsers;
import com.kovan.shop.identity.domain.Address;
import com.kovan.shop.identity.domain.District;
import com.kovan.shop.identity.domain.Permission;
import com.kovan.shop.identity.domain.Role;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserStatus;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** Migrations V2–V7 and V16: identity tables, role/permission seed, provinces and districts. */
class IdentitySchemaTest extends IntegrationTest {

    /** 922 districts with a kaymakamlık + 51 central districts; source and date in V4__locations_data.sql. */
    private static final int DISTRICT_COUNT = 973;

    private static final List<String> IDENTITY_TABLES = List.of(
            "users",
            "roles",
            "permissions",
            "role_permissions",
            "user_roles",
            "refresh_tokens",
            "user_tokens",
            "user_consents",
            "cities",
            "districts",
            "addresses");

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    void identityTablesExistWithRowLevelSecurity() {
        // DatabaseBaselineTest checks RLS on every table in shop; this makes sure these tables are among them.
        Map<String, Boolean> rls =
                jdbc.sql("""
                        SELECT c.relname, c.relrowsecurity FROM pg_class c
                        JOIN pg_namespace n ON n.oid = c.relnamespace
                        WHERE n.nspname = 'shop' AND c.relkind = 'r'
                        """).query((rs, i) -> Map.entry(rs.getString(1), rs.getBoolean(2))).list().stream()
                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        assertThat(rls).containsKeys(IDENTITY_TABLES.toArray(String[]::new));
        IDENTITY_TABLES.forEach(table -> assertThat(rls.get(table)).as(table).isTrue());
    }

    /** V6: the lockout window (spec §6.1). users already has RLS (identityTablesExistWithRowLevelSecurity). */
    @Test
    void usersHaveTheLastFailedLoginColumn() {
        assertThat(jdbc.sql("""
                        SELECT data_type || ':' || is_nullable FROM information_schema.columns
                        WHERE table_schema = 'shop' AND table_name = 'users' AND column_name = 'last_failed_login_at'
                        """).query(String.class).single()).isEqualTo("timestamp with time zone:YES");
    }

    /** V16: a ban is only known of a banned account (spec F5 §4.4). */
    @Test
    void onlyABannedAccountHasABan() {
        UUID id = TestUsers.insert(jdbc);
        String ban = "UPDATE shop.users SET banned_at = now(), ban_reason = 'x', banned_by = id, status = :status"
                + " WHERE id = :id";

        assertThatThrownBy(() ->
                        jdbc.sql(ban).param("status", "ACTIVE").param("id", id).update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("users_ban_ck");
        assertThat(jdbc.sql(ban).param("status", "BANNED").param("id", id).update())
                .isEqualTo(1);
    }

    /** V7: at most one lock mail per notify interval (spec §6.1). */
    @Test
    void usersHaveTheLockNotifiedColumn() {
        assertThat(jdbc.sql("""
                        SELECT data_type || ':' || is_nullable FROM information_schema.columns
                        WHERE table_schema = 'shop' AND table_name = 'users' AND column_name = 'lock_notified_at'
                        """).query(String.class).single()).isEqualTo("timestamp with time zone:YES");
    }

    @Test
    void rolesAndPermissionsAreSeeded() {
        assertThat(jdbc.sql("SELECT code FROM shop.roles").query(String.class).list())
                .contains("ADMIN", "CUSTOMER");
        assertThat(jdbc.sql("SELECT code FROM shop.permissions")
                        .query(String.class)
                        .list())
                .containsExactlyInAnyOrder(
                        "catalog:write",
                        "order:manage",
                        "user:manage",
                        "dashboard:read",
                        "settings:write",
                        "audit:read");
        assertThat(permissionsOf("ADMIN"))
                .containsExactlyInAnyOrder(
                        "catalog:write",
                        "order:manage",
                        "user:manage",
                        "dashboard:read",
                        "settings:write",
                        "audit:read");
        assertThat(permissionsOf("CUSTOMER")).isEmpty();
    }

    @Test
    void rolePermissionMappingLoadsThroughJpa() {
        Set<String> codes = transaction.execute(status -> entityManager
                .createQuery("SELECT r FROM Role r WHERE r.code = :code", Role.class)
                .setParameter("code", Role.ADMIN)
                .getSingleResult()
                .getPermissions()
                .stream()
                .map(Permission::getCode)
                .collect(Collectors.toSet()));

        assertThat(codes).hasSize(6).contains("catalog:write", "audit:read");
    }

    @Test
    void all81ProvincesHaveDistricts() {
        assertThat(jdbc.sql("SELECT count(*) FROM shop.cities")
                        .query(Integer.class)
                        .single())
                .isEqualTo(81);
        assertThat(jdbc.sql("SELECT id FROM shop.cities ORDER BY id")
                        .query(Integer.class)
                        .list())
                .first()
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT max(id) FROM shop.cities")
                        .query(Integer.class)
                        .single())
                .isEqualTo(81);
        assertThat(jdbc.sql("""
                        SELECT c.name FROM shop.cities c
                        WHERE NOT EXISTS (SELECT 1 FROM shop.districts d WHERE d.city_id = c.id)
                        """).query(String.class).list()).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM shop.districts")
                        .query(Integer.class)
                        .single())
                .isEqualTo(DISTRICT_COUNT);
    }

    @Test
    void locationNamesUseTurkishSpelling() {
        assertThat(jdbc.sql("SELECT name FROM shop.cities WHERE id IN (34, 35, 63) ORDER BY id")
                        .query(String.class)
                        .list())
                .containsExactly("İstanbul", "İzmir", "Şanlıurfa");
        assertThat(jdbc.sql("SELECT count(*) FROM shop.districts WHERE city_id = 34")
                        .query(Integer.class)
                        .single())
                .isEqualTo(39);
        assertThat(jdbc.sql("SELECT name FROM shop.districts WHERE city_id = 34")
                        .query(String.class)
                        .list())
                .contains("Eyüpsultan", "Kadıköy", "Üsküdar");
    }

    @Test
    void emailIsUniqueRegardlessOfCase() {
        String local = "case-" + UUID.randomUUID();
        insertUser(local + "@example.com", "ACTIVE");

        assertThatThrownBy(() -> insertUser(local.toUpperCase() + "@EXAMPLE.COM", "ACTIVE"))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void unknownStatusIsRejected() {
        assertThatThrownBy(() -> insertUser(uniqueEmail(), "SUSPENDED"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("users_status_ck");
    }

    @Test
    void deletedStatusRequiresDeletedAt() {
        assertThatThrownBy(() -> insertUser(uniqueEmail(), "DELETED"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("users_deleted_at_ck");
    }

    @Test
    void userHasAtMostOneDefaultAddress() {
        UUID userId = insertUser(uniqueEmail(), "ACTIVE");
        insertAddress(userId, true);
        insertAddress(userId, false);

        assertThatThrownBy(() -> insertAddress(userId, true)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void entitiesRoundTripThroughJpa() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String email = uniqueEmail();

        UUID userId = transaction.execute(status -> {
            Role customer = entityManager
                    .createQuery("SELECT r FROM Role r WHERE r.code = :code", Role.class)
                    .setParameter("code", Role.CUSTOMER)
                    .getSingleResult();
            User user = new User(
                    email, "{bcrypt}hash", "Ayşe", "Yılmaz", UserStatus.PENDING_VERIFICATION, Set.of(customer), now);
            entityManager.persist(user);
            District kadikoy = entityManager
                    .createQuery("SELECT d FROM District d WHERE d.city.id = 34 AND d.name = 'Kadıköy'", District.class)
                    .getSingleResult();
            entityManager.persist(new Address(
                    user.getId(),
                    "Ev",
                    "Ayşe Yılmaz",
                    "+905551112233",
                    kadikoy,
                    "Caferağa Mah. Moda Cad. No: 1",
                    "34710",
                    true,
                    now));
            return user.getId();
        });

        transaction.executeWithoutResult(status -> {
            User user = entityManager.find(User.class, userId);
            assertThat(user.getEmail()).isEqualTo(email);
            assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
            assertThat(user.getCreatedAt()).isEqualTo(now);
            assertThat(user.getVersion()).isZero();
            assertThat(user.getRoles()).extracting(Role::getCode).containsExactly(Role.CUSTOMER);

            Address address = entityManager
                    .createQuery("SELECT a FROM Address a WHERE a.userId = :userId", Address.class)
                    .setParameter("userId", userId)
                    .getSingleResult();
            assertThat(address.isDefault()).isTrue();
            assertThat(address.getDistrict().getCity().getName()).isEqualTo("İstanbul");
        });
    }

    private List<String> permissionsOf(String roleCode) {
        return jdbc.sql("""
                        SELECT p.code FROM shop.permissions p
                        JOIN shop.role_permissions rp ON rp.permission_id = p.id
                        JOIN shop.roles r ON r.id = rp.role_id
                        WHERE r.code = :role
                        """).param("role", roleCode).query(String.class).list();
    }

    private UUID insertUser(String email, String status) {
        return jdbc.sql("""
                        INSERT INTO shop.users (email, password_hash, first_name, last_name, status, created_at, updated_at)
                        VALUES (:email, '{bcrypt}hash', 'Test', 'User', :status, now(), now())
                        RETURNING id
                        """)
                .param("email", email)
                .param("status", status)
                .query(UUID.class)
                .single();
    }

    private void insertAddress(UUID userId, boolean isDefault) {
        jdbc.sql("""
                        INSERT INTO shop.addresses (user_id, title, full_name, phone, district_id, address_line,
                                                    is_default, created_at, updated_at)
                        VALUES (:userId, 'Ev', 'Test User', '+905551112233',
                                (SELECT id FROM shop.districts WHERE city_id = 6 AND name = 'Çankaya'),
                                'Kızılay Mah. Atatürk Bulvarı No: 1', :isDefault, now(), now())
                        """).param("userId", userId).param("isDefault", isDefault).update();
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }
}
