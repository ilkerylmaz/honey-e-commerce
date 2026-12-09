package com.kovan.shop.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A shop account. {@code users} is updated concurrently (login counters, profile), hence {@link Version}; services
 * change an account under the user row lock (UserRepository.lockById).
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** citext in the database: unique regardless of case. The application still stores it trimmed and lower-case. */
    @Column(nullable = false, unique = true, columnDefinition = "citext")
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "first_name", length = 50)
    private String firstName;

    @Column(name = "last_name", length = 50)
    private String lastName;

    @Column(length = 13)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private UserStatus status;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_failed_login_at")
    private Instant lastFailedLoginAt;

    @Column(name = "lock_notified_at")
    private Instant lockNotifiedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    protected User() {}

    public User(
            String email,
            String passwordHash,
            String firstName,
            String lastName,
            UserStatus status,
            Set<Role> roles,
            Instant now) {
        this.email = Objects.requireNonNull(email);
        this.passwordHash = Objects.requireNonNull(passwordHash);
        this.firstName = firstName;
        this.lastName = lastName;
        this.status = Objects.requireNonNull(status);
        this.roles = new HashSet<>(roles);
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    /**
     * The owner proved that the address is theirs (verification link plus the account's password). A pending account
     * becomes active; other statuses are left alone. Idempotent.
     */
    public void verifyEmail(Instant now) {
        if (emailVerifiedAt == null) {
            emailVerifiedAt = Objects.requireNonNull(now);
            updatedAt = now;
        }
        if (status == UserStatus.PENDING_VERIFICATION) {
            status = UserStatus.ACTIVE;
            updatedAt = Objects.requireNonNull(now);
        }
    }

    /**
     * ACTIVE or PENDING_VERIFICATION: the account may hold sessions and use e-mail links. Banned and deleted accounts
     * may not.
     */
    public boolean isLive() {
        return status == UserStatus.ACTIVE || status == UserStatus.PENDING_VERIFICATION;
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    /** {@code passwordHash} is an encoded hash with its {@code {id}} prefix, never the password. */
    public void changePassword(String passwordHash, Instant now) {
        this.passwordHash = Objects.requireNonNull(passwordHash);
        this.updatedAt = Objects.requireNonNull(now);
    }

    /**
     * Sets the profile fields to the given values; null clears a field. The caller validates them (name characters,
     * phone format); the database checks the phone format again.
     */
    public void updateProfile(String firstName, String lastName, String phone, Instant now) {
        if (Objects.equals(this.firstName, firstName)
                && Objects.equals(this.lastName, lastName)
                && Objects.equals(this.phone, phone)) {
            return;
        }
        this.firstName = firstName;
        this.lastName = lastName;
        this.phone = phone;
        this.updatedAt = Objects.requireNonNull(now);
    }

    public boolean hasRole(String roleCode) {
        return roles.stream().anyMatch(role -> role.getCode().equals(roleCode));
    }

    /**
     * Deletes the account (spec §6.1 "Hesap silme"). The row stays, but nothing personal or usable is left: the e-mail
     * becomes {@link #anonymisedEmail}, which frees the address for a new registration; names and phone are cleared; the
     * password hash is replaced by {@code unusablePasswordHash} (the column is NOT NULL), which the caller derives from a
     * secret nobody knows; roles and the login lockout are cleared. Addresses, tokens and sessions are deleted by the
     * caller; consents stay as legal evidence.
     */
    public void markDeleted(String unusablePasswordHash, Instant now) {
        this.email = anonymisedEmail(id);
        this.passwordHash = Objects.requireNonNull(unusablePasswordHash);
        this.firstName = null;
        this.lastName = null;
        this.phone = null;
        this.status = UserStatus.DELETED;
        this.deletedAt = Objects.requireNonNull(now);
        this.updatedAt = now;
        this.roles.clear();
        clearLock();
        this.lockNotifiedAt = null;
    }

    /**
     * The e-mail column of a deleted account: {@code deleted:{id}}. It has no {@code @}, so it is not an address: no
     * registration, login or reset request can ever match it, and no mail can be sent to it. 44 characters, within
     * users_email_length_ck.
     */
    public static String anonymisedEmail(UUID id) {
        return "deleted:" + Objects.requireNonNull(id);
    }

    /** Logins are refused without a password check until {@link #getLockedUntil()} (spec §6.1). */
    public boolean isLocked(Instant now) {
        return failedLogins().isLocked(now);
    }

    /**
     * Counts a failed login by the rule of {@link FailedLogins}. Callers check {@link #isLocked} first.
     *
     * @return true if this failure started a lock
     */
    public boolean registerFailedLogin(Instant now, int maxAttempts, Duration lockDuration) {
        FailedLogins next = failedLogins().register(now, maxAttempts, lockDuration);
        failedLoginCount = next.count();
        lastFailedLoginAt = next.lastFailureAt();
        lockedUntil = next.lockedUntil();
        updatedAt = now;
        return next.isLocked(now);
    }

    /**
     * Whether the owner should be mailed about a lock that starts now: at most once per {@code interval}, so that an
     * attacker who keeps the account locked cannot flood the inbox. Records the mail when it returns true.
     */
    public boolean claimLockNotification(Instant now, Duration interval) {
        if (lockNotifiedAt != null && now.isBefore(lockNotifiedAt.plus(interval))) {
            return false;
        }
        lockNotifiedAt = now.truncatedTo(ChronoUnit.MICROS);
        return true;
    }

    /**
     * A successful login: earlier failures no longer count. A lock that has ended stays recorded; nothing is written if
     * there is nothing to forget.
     */
    public void clearFailedLogins() {
        failedLoginCount = 0;
        lastFailedLoginAt = null;
    }

    /** Lifts a login lockout and forgets earlier failed attempts. */
    public void clearLock() {
        clearFailedLogins();
        lockedUntil = null;
    }

    private FailedLogins failedLogins() {
        return new FailedLogins(failedLoginCount, lastFailedLoginAt, lockedUntil);
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getPhone() {
        return phone;
    }

    public UserStatus getStatus() {
        return status;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public int getFailedLoginCount() {
        return failedLoginCount;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getLastFailedLoginAt() {
        return lastFailedLoginAt;
    }

    public Instant getLockNotifiedAt() {
        return lockNotifiedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }

    public Set<Role> getRoles() {
        return Collections.unmodifiableSet(roles);
    }
}
