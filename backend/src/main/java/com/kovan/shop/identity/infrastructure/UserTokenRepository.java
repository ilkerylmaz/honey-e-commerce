package com.kovan.shop.identity.infrastructure;

import com.kovan.shop.identity.domain.UserToken;
import com.kovan.shop.identity.domain.UserTokenType;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** E-mail verification and password reset tokens. Same lock order as refresh tokens: user row first, then tokens. */
public interface UserTokenRepository extends JpaRepository<UserToken, UUID> {

    /**
     * The owner of a token, without loading the token into the persistence context: the caller locks the user first and
     * then reads the token with {@link #findByTokenHashAndTypeForUpdate}, which must not return a stale managed instance.
     */
    @Query("SELECT t.userId FROM UserToken t WHERE t.tokenHash = :tokenHash AND t.type = :type")
    Optional<UUID> findUserIdByTokenHashAndType(
            @Param("tokenHash") String tokenHash, @Param("type") UserTokenType type);

    /** SELECT ... FOR UPDATE: of two concurrent uses of one link, the second sees the first one's used_at. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM UserToken t WHERE t.tokenHash = :tokenHash AND t.type = :type")
    Optional<UserToken> findByTokenHashAndTypeForUpdate(
            @Param("tokenHash") String tokenHash, @Param("type") UserTokenType type);

    /**
     * Marks every unused token of this type as used, so that only a token issued afterwards is valid ("a new request
     * invalidates the old ones"). Does not clear the persistence context: callers have not loaded any of these tokens.
     */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE UserToken t SET t.usedAt = :now WHERE t.userId = :userId AND t.type = :type AND t.usedAt IS NULL")
    int invalidateUnused(@Param("userId") UUID userId, @Param("type") UserTokenType type, @Param("now") Instant now);

    /** Account deletion. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM UserToken t WHERE t.userId = :userId")
    int deleteAllOfUser(@Param("userId") UUID userId);
}
