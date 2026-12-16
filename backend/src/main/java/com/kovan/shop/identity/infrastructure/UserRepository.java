package com.kovan.shop.identity.infrastructure;

import com.kovan.shop.identity.domain.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

    /**
     * {@code email} must already be trimmed and lower-case: the parameter is bound as varchar, so the comparison with the
     * citext column is case-sensitive.
     */
    @EntityGraph(attributePaths = {"roles", "roles.permissions"})
    Optional<User> findWithRolesByEmail(String email);

    @EntityGraph(attributePaths = {"roles", "roles.permissions"})
    Optional<User> findWithRolesById(UUID id);

    /** Same rule for {@code email} as {@link #findWithRolesByEmail}. */
    Optional<User> findByEmail(String email);

    /**
     * Locks the user row until the end of the transaction. Every change to a user's sessions (login, refresh, logout,
     * logout everywhere, password reset and change, account deletion, failed-login counting) takes this lock first, so
     * a revocation cannot miss a token
     * that a concurrent rotation has inserted but not committed yet. E-mail verification and reset tokens are issued
     * and consumed under it too. Lock order: user row, then token rows.
     *
     * <p>FOR NO KEY UPDATE does not block the FOR KEY SHARE locks taken by foreign keys that reference the user.
     *
     * @return the id if the user exists
     */
    @Query(value = "SELECT id FROM shop.users WHERE id = :id FOR NO KEY UPDATE", nativeQuery = true)
    Optional<UUID> lockById(@Param("id") UUID id);

    /**
     * Keeps the user row as it is until the end of the transaction: {@link #lockById} and every update of the row wait,
     * other shared locks do not. Same lock order. A transaction that holds it must not take {@link #lockById} afterwards:
     * two that do so wait for each other.
     *
     * @return the id if the user exists
     */
    @Query(value = "SELECT id FROM shop.users WHERE id = :id FOR SHARE", nativeQuery = true)
    Optional<UUID> shareById(@Param("id") UUID id);

    /** Whether an account that is not deleted holds the ADMIN role (banned ones count). */
    @Query(value = """
                    SELECT EXISTS (
                        SELECT 1 FROM shop.users u
                        JOIN shop.user_roles ur ON ur.user_id = u.id
                        JOIN shop.roles r ON r.id = ur.role_id
                        WHERE r.code = 'ADMIN' AND u.status <> 'DELETED')
                    """, nativeQuery = true)
    boolean existsAdmin();

    /** Whether the user holds the role, read from the database without loading the user. */
    @Query(value = """
                    SELECT EXISTS (
                        SELECT 1 FROM shop.user_roles ur
                        JOIN shop.roles r ON r.id = ur.role_id
                        WHERE ur.user_id = :userId AND r.code = :roleCode)
                    """, nativeQuery = true)
    boolean hasRole(@Param("userId") UUID userId, @Param("roleCode") String roleCode);

    /**
     * Whether an ACTIVE account other than {@code userId} holds the ADMIN role. Banned admins do not count: they cannot
     * log in, so they could not run the shop (spec §6.1 "Hesap silme").
     */
    @Query(value = """
                    SELECT EXISTS (
                        SELECT 1 FROM shop.users u
                        JOIN shop.user_roles ur ON ur.user_id = u.id
                        JOIN shop.roles r ON r.id = ur.role_id
                        WHERE r.code = 'ADMIN' AND u.status = 'ACTIVE' AND u.id <> :userId)
                    """, nativeQuery = true)
    boolean existsOtherActiveAdmin(@Param("userId") UUID userId);
}
