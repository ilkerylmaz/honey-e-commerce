package com.kovan.shop.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** One issued refresh token (ADR-0003). Only its SHA-256 hash is stored; a family is one session ({@code sid}). */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64, updatable = false)
    private String tokenHash;

    @Column(name = "family_id", nullable = false, updatable = false)
    private UUID familyId;

    /** Login time of the session; copied to every token of the family. Caps the session's total lifetime. */
    @Column(name = "session_started_at", nullable = false, updatable = false)
    private Instant sessionStartedAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "replaced_by_id")
    private UUID replacedById;

    @Column(name = "created_ip", length = 45, updatable = false)
    private String createdIp;

    @Column(name = "user_agent", length = 512, updatable = false)
    private String userAgent;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    protected RefreshToken() {}

    public RefreshToken(
            UUID userId,
            String tokenHash,
            UUID familyId,
            Instant sessionStartedAt,
            Instant expiresAt,
            String createdIp,
            String userAgent,
            Instant now) {
        this.userId = Objects.requireNonNull(userId);
        this.tokenHash = Objects.requireNonNull(tokenHash);
        this.familyId = Objects.requireNonNull(familyId);
        this.sessionStartedAt = Objects.requireNonNull(sessionStartedAt);
        this.expiresAt = Objects.requireNonNull(expiresAt);
        this.createdIp = createdIp;
        this.userAgent = userAgent;
        this.createdAt = Objects.requireNonNull(now);
    }

    /** Revoked tokens are never valid again; presenting one means it was stolen or replayed. */
    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /** Closes this token after a successful rotation; {@code successor} carries the session on. */
    public void rotate(RefreshToken successor, Instant now) {
        if (isRevoked()) {
            throw new IllegalStateException("A revoked refresh token cannot be rotated");
        }
        this.revokedAt = Objects.requireNonNull(now);
        this.replacedById = Objects.requireNonNull(successor.getId(), "successor must be persisted first");
        this.lastUsedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public UUID getFamilyId() {
        return familyId;
    }

    public Instant getSessionStartedAt() {
        return sessionStartedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public UUID getReplacedById() {
        return replacedById;
    }

    public String getCreatedIp() {
        return createdIp;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }
}
