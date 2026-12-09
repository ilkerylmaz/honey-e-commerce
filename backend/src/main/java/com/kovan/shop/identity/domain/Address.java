package com.kovan.shop.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A user's shipping address. The database allows at most one default address per user
 * (addresses_one_default_per_user_uk): to move the default, unset the old one and flush before setting the new one.
 */
@Entity
@Table(name = "addresses")
public class Address {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 30)
    private String title;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, length = 13)
    private String phone;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "district_id", nullable = false)
    private District district;

    @Column(name = "address_line", nullable = false, length = 250)
    private String addressLine;

    @Column(name = "postal_code", length = 5)
    private String postalCode;

    @Column(name = "is_default", nullable = false)
    private boolean isDefault;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Address() {}

    public Address(
            UUID userId,
            String title,
            String fullName,
            String phone,
            District district,
            String addressLine,
            String postalCode,
            boolean isDefault,
            Instant now) {
        this.userId = Objects.requireNonNull(userId);
        this.title = Objects.requireNonNull(title);
        this.fullName = Objects.requireNonNull(fullName);
        this.phone = Objects.requireNonNull(phone);
        this.district = Objects.requireNonNull(district);
        this.addressLine = Objects.requireNonNull(addressLine);
        this.postalCode = postalCode;
        this.isDefault = isDefault;
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    /** Replaces the contents. Whether the address is the default changes with {@link #makeDefault} only. */
    public void update(
            String title,
            String fullName,
            String phone,
            District district,
            String addressLine,
            String postalCode,
            Instant now) {
        this.title = Objects.requireNonNull(title);
        this.fullName = Objects.requireNonNull(fullName);
        this.phone = Objects.requireNonNull(phone);
        this.district = Objects.requireNonNull(district);
        this.addressLine = Objects.requireNonNull(addressLine);
        this.postalCode = postalCode;
        this.updatedAt = Objects.requireNonNull(now);
    }

    public void makeDefault(Instant now) {
        if (!isDefault) {
            isDefault = true;
            updatedAt = Objects.requireNonNull(now);
        }
    }

    public void unsetDefault(Instant now) {
        if (isDefault) {
            isDefault = false;
            updatedAt = Objects.requireNonNull(now);
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getTitle() {
        return title;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPhone() {
        return phone;
    }

    public District getDistrict() {
        return district;
    }

    public String getAddressLine() {
        return addressLine;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public boolean isDefault() {
        return isDefault;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
