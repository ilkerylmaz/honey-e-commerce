package com.kovan.shop.identity.infrastructure;

import com.kovan.shop.identity.domain.RefreshToken;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    /** SELECT ... FOR UPDATE: concurrent rotations of the same token run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM RefreshToken t WHERE t.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * The owner of a token, without loading the token into the persistence context: the caller locks the user first and
     * then reads the token with {@link #findByTokenHashForUpdate}, which must not return a stale managed instance.
     */
    @Query("SELECT t.userId FROM RefreshToken t WHERE t.tokenHash = :tokenHash")
    Optional<UUID> findUserIdByTokenHash(@Param("tokenHash") String tokenHash);

    List<RefreshToken> findByFamilyId(UUID familyId);

    /** Ends a session: every still active token of the family. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE RefreshToken t SET t.revokedAt = :now WHERE t.familyId = :familyId AND t.revokedAt IS NULL")
    int revokeFamily(@Param("familyId") UUID familyId, @Param("now") Instant now);

    /** Ends every session of the user. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE RefreshToken t SET t.revokedAt = :now WHERE t.userId = :userId AND t.revokedAt IS NULL")
    int revokeAllOfUser(@Param("userId") UUID userId, @Param("now") Instant now);

    /** Ends every session of the user except {@code familyId}, the one that asks (password change). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE RefreshToken t SET t.revokedAt = :now
            WHERE t.userId = :userId AND t.familyId <> :familyId AND t.revokedAt IS NULL
            """)
    int revokeAllOfUserExceptFamily(
            @Param("userId") UUID userId, @Param("familyId") UUID familyId, @Param("now") Instant now);

    /** Account deletion: the rows go, not only their validity. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM RefreshToken t WHERE t.userId = :userId")
    int deleteAllOfUser(@Param("userId") UUID userId);
}
