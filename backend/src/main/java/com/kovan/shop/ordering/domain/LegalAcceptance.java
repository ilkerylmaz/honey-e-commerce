package com.kovan.shop.ordering.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.net.InetAddress;
import java.time.Instant;
import java.util.UUID;

/** Legal evidence: the customer accepted this version of this text with the order. Never changed. */
@Entity
@Table(name = "legal_acceptances")
public class LegalAcceptance {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, length = 30, updatable = false)
    private LegalDocumentType documentType;

    @Column(name = "document_version", nullable = false, length = 20, updatable = false)
    private String documentVersion;

    @Column(name = "accepted_at", nullable = false, updatable = false)
    private Instant acceptedAt;

    @Column(nullable = false, updatable = false)
    private InetAddress ip;

    protected LegalAcceptance() {}

    LegalAcceptance(Order order, LegalDocumentType documentType, String documentVersion, InetAddress ip, Instant now) {
        this.order = order;
        this.documentType = documentType;
        this.documentVersion = documentVersion;
        this.ip = ip;
        this.acceptedAt = now;
    }

    public LegalDocumentType getDocumentType() {
        return documentType;
    }

    public String getDocumentVersion() {
        return documentVersion;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }
}
