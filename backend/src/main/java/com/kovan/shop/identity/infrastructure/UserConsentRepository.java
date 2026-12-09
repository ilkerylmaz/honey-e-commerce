package com.kovan.shop.identity.infrastructure;

import com.kovan.shop.identity.domain.ConsentType;
import com.kovan.shop.identity.domain.UserConsent;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserConsentRepository extends JpaRepository<UserConsent, UUID> {

    List<UserConsent> findByUserId(UUID userId);

    /** The consent of this type that is not revoked; user_consents_active_uk allows at most one. */
    @Query("SELECT c FROM UserConsent c WHERE c.userId = :userId AND c.type = :type AND c.revokedAt IS NULL")
    Optional<UserConsent> findActive(@Param("userId") UUID userId, @Param("type") ConsentType type);
}
