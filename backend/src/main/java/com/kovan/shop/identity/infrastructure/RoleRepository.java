package com.kovan.shop.identity.infrastructure;

import com.kovan.shop.identity.domain.Role;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByCode(String code);

    /**
     * Locks the role row until the end of the transaction, in the mode {@link UserRepository#lockById} uses: it does not
     * block foreign keys that reference the role. The first-admin creation locks ADMIN, so that instances starting at
     * once create one admin, not several.
     *
     * @return the role's id if it exists
     */
    @Query(value = "SELECT id FROM shop.roles WHERE code = :code FOR NO KEY UPDATE", nativeQuery = true)
    Optional<UUID> lockByCode(@Param("code") String code);
}
