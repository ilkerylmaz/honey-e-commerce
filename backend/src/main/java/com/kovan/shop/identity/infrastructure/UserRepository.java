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
     * logout everywhere, and later password reset/change) takes this lock first, so a revocation cannot miss a token
     * that a concurrent rotation has inserted but not committed yet. Lock order: user row, then token rows.
     *
     * <p>FOR NO KEY UPDATE does not block the FOR KEY SHARE locks taken by foreign keys that reference the user.
     *
     * @return the id if the user exists
     */
    @Query(value = "SELECT id FROM shop.users WHERE id = :id FOR NO KEY UPDATE", nativeQuery = true)
    Optional<UUID> lockById(@Param("id") UUID id);
}
