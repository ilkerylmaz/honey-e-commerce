package com.kovan.shop.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Legal evidence of a consent: document version, time and IP. Kept after the account is deleted. */
@Entity
@Table(name = "user_consents")
public class UserConsent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private ConsentType type;

    @Column(name = "document_version", nullable = false, length = 20, updatable = false)
    private String documentVersion;

    @Column(name = "granted_at", nullable = false, updatable = false)
    private Instant grantedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(nullable = false, length = 45, updatable = false)
    private String ip;

    protected UserConsent() {}

    public UserConsent(UUID userId, ConsentType type, String documentVersion, String ip, Instant grantedAt) {
        this.userId = Objects.requireNonNull(userId);
        this.type = Objects.requireNonNull(type);
        this.documentVersion = Objects.requireNonNull(documentVersion);
        this.ip = Objects.requireNonNull(ip);
        this.grantedAt = Objects.requireNonNull(grantedAt);
    }

    public boolean isActive() {
        return revokedAt == null;
    }

    /**
     * Withdraws the consent; the row stays as evidence that it was given. Never before {@code grantedAt} (the database
     * checks that), even if the clock went back. Idempotent.
     */
    public void revoke(Instant now) {
        if (revokedAt == null) {
            revokedAt = now.isBefore(grantedAt) ? grantedAt : now;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public ConsentType getType() {
        return type;
    }

    public String getDocumentVersion() {
        return documentVersion;
    }

    public Instant getGrantedAt() {
        return grantedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public String getIp() {
        return ip;
    }
}
