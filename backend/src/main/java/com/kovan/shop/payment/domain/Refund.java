package com.kovan.shop.payment.domain;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.ordering.RefundPurpose;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * One attempt to give back all the money of a payment (spec F5 §5.3). Whoever changes it holds the lock of the order and
 * then of this row. It ends as SUCCEEDED only if all the money went back, as FAILED only if surely none did; in between
 * it stays PENDING until an admin tries again or says how it ended.
 */
@Entity
@Table(name = "refunds")
public class Refund {

    static final int MAX_PROVIDER_REF = 64;
    static final int MAX_PROVIDER_ERROR_CODE = 20;

    /** Longer than the provider's answer may take: a request this old is not under way any more. */
    private static final Duration REQUEST_OVER_AFTER = Duration.ofMinutes(1);

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private Payment payment;

    @Column(name = "refund_no", nullable = false, updatable = false)
    private int refundNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private RefundPurpose purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private RefundMethod method;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RefundStatus status;

    @Column(nullable = false, updatable = false)
    private boolean restock;

    @Column(nullable = false, length = 500, updatable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "failure_code", length = 40)
    private RefundFailure failure;

    @Column(name = "provider_error_code", length = MAX_PROVIDER_ERROR_CODE)
    private String providerErrorCode;

    @Column(name = "provider_ref", length = MAX_PROVIDER_REF)
    private String providerRef;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_request_at", nullable = false)
    private Instant lastRequestAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Version
    @Column(nullable = false)
    private long version;

    /** Empty if the payment is cancelled as a whole. */
    @OneToMany(mappedBy = "refund", cascade = CascadeType.PERSIST)
    private List<RefundItem> items = new ArrayList<>();

    protected Refund() {}

    /**
     * @param payment a successful one
     * @param refundNo counts the refunds of the payment from 1
     * @param restock whether the pieces go back into stock; always true for a cancellation
     * @param admin who wants it
     */
    public Refund(
            Payment payment,
            int refundNo,
            RefundPurpose purpose,
            boolean restock,
            String reason,
            UUID admin,
            Instant now) {
        if (payment.getStatus() != PaymentStatus.SUCCEEDED) {
            throw new IllegalArgumentException("Payment " + payment.getConversationId() + " has taken no money");
        }
        this.payment = payment;
        this.refundNo = refundNo;
        this.purpose = Objects.requireNonNull(purpose);
        this.method = RefundMethod.of(payment.getCompletedAt(), now);
        this.amount = payment.getAmount();
        this.status = RefundStatus.PENDING;
        this.restock = restock || purpose == RefundPurpose.CANCELLATION;
        this.reason = Objects.requireNonNull(reason);
        this.createdBy = Objects.requireNonNull(admin);
        this.createdAt = now;
        this.lastRequestAt = stored(now);
        if (method == RefundMethod.REFUND) {
            addItems();
        }
    }

    private void addItems() {
        payment.getTransactions().stream()
                .filter(transaction -> transaction.getPaidPrice().signum() > 0)
                .forEach(transaction -> items.add(new RefundItem(this, transaction)));
        BigDecimal total = items.stream().map(RefundItem::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(amount) != 0) {
            throw new IllegalStateException(
                    "The items of payment " + payment.getConversationId() + " do not add up to what was paid");
        }
    }

    // --- asking the provider ---

    /**
     * The first request, or the one after an item that {@link #succeeded} and left the refund open. Send it only after
     * this is committed.
     */
    public RefundCall nextCall(Instant now) {
        return call(false, now);
    }

    /** Whether the last request may still be under way. */
    public boolean isBusy(Instant now) {
        return lastRequestAt.plus(REQUEST_OVER_AFTER).isAfter(now);
    }

    /**
     * Asks again, by the same method, for what did not surely go back. Not while it {@link #isBusy}. Send it only after
     * this is committed.
     */
    public RefundCall retry(Instant now) {
        return call(true, now);
    }

    private RefundCall call(boolean again, Instant now) {
        requireOpen();
        lastRequestAt = stored(now);
        if (method == RefundMethod.CANCEL) {
            // An open refund means that the request before this one was left unclear.
            return new RefundCall(null, null, amount, again, lastRequestAt);
        }
        RefundItem item = getItems().stream()
                .filter(candidate -> candidate.getStatus() != RefundItemStatus.SUCCEEDED)
                .findFirst()
                .orElseThrow();
        boolean repeated = item.getStatus() == RefundItemStatus.UNCLEAR;
        // Before the request, so that a crash meanwhile does not make it look as if it had never been sent.
        item.become(RefundItemStatus.UNCLEAR, null);
        return new RefundCall(item.getId(), item.getProviderTransactionId(), item.getAmount(), repeated, lastRequestAt);
    }

    /** False if somebody has asked again since: then only a success still says something. */
    public boolean isLatest(RefundCall call) {
        return call.requestedAt().equals(lastRequestAt);
    }

    // --- what the provider said ---

    /** @param reference the provider's; may be null */
    public void succeeded(RefundCall call, String reference, Instant now) {
        requireOpen();
        if (call.itemId() == null) {
            providerRef = cut(reference, MAX_PROVIDER_REF);
        } else {
            item(call).succeed(cut(reference, MAX_PROVIDER_REF));
        }
        if (items.stream().allMatch(item -> item.getStatus() == RefundItemStatus.SUCCEEDED)) {
            providerErrorCode = null;
            complete(RefundStatus.SUCCEEDED, now);
        }
    }

    /** The provider clearly refused the request. Ends the refund if that means that no money went back at all. */
    public void refused(RefundCall call, RefundFailure why, String errorCode, Instant now) {
        requireOpen();
        if (saysNothing(call)) {
            return;
        }
        if (call.repeated()) {
            unclear(call, errorCode);
            return;
        }
        providerErrorCode = cut(errorCode, MAX_PROVIDER_ERROR_CODE);
        if (call.itemId() != null) {
            item(call).become(RefundItemStatus.FAILED, providerErrorCode);
        }
        if (!isPartlyDone()) {
            failure = Objects.requireNonNull(why);
            complete(RefundStatus.FAILED, now);
        }
    }

    /** Nobody knows whether the money went back. @param errorCode may be null */
    public void unclear(RefundCall call, String errorCode) {
        requireOpen();
        if (saysNothing(call)) {
            return;
        }
        providerErrorCode = cut(errorCode, MAX_PROVIDER_ERROR_CODE);
        if (call.itemId() != null) {
            item(call).become(RefundItemStatus.UNCLEAR, providerErrorCode);
        }
    }

    /**
     * A failure says nothing if somebody has asked again since, or if the item went back meanwhile: a late success of an
     * earlier request is the very reason why the provider refuses the next one.
     */
    private boolean saysNothing(RefundCall call) {
        return !isLatest(call) || (call.itemId() != null && item(call).getStatus() == RefundItemStatus.SUCCEEDED);
    }

    /**
     * An admin has looked up at the provider how it ended. The items keep what the provider's answers said.
     *
     * @param refunded whether all the money went back; otherwise none did
     * @throws DomainException 409 REFUND_PARTLY_DONE if a part surely went back, but none is said to
     */
    public void resolve(boolean refunded, UUID admin, Instant now) {
        requireOpen();
        if (!refunded) {
            if (isPartlyDone()) {
                throw new DomainException(ErrorCodes.REFUND_PARTLY_DONE, HttpStatus.CONFLICT);
            }
            failure = RefundFailure.MARKED_NOT_REFUNDED;
        }
        resolvedBy = Objects.requireNonNull(admin);
        complete(refunded ? RefundStatus.SUCCEEDED : RefundStatus.FAILED, now);
    }

    private boolean isPartlyDone() {
        return items.stream().anyMatch(item -> item.getStatus() == RefundItemStatus.SUCCEEDED);
    }

    private void complete(RefundStatus end, Instant now) {
        status = end;
        completedAt = now;
    }

    private void requireOpen() {
        if (status != RefundStatus.PENDING) {
            throw new IllegalStateException("Refund " + getConversationId() + " is " + status);
        }
    }

    private RefundItem item(RefundCall call) {
        return items.stream()
                .filter(item -> call.itemId().equals(item.getId()))
                .findFirst()
                .orElseThrow();
    }

    /** As the database keeps it, so that it can be compared after a round trip. */
    private static Instant stored(Instant instant) {
        return instant.truncatedTo(ChronoUnit.MICROS);
    }

    /** Text of the provider for information only: too long a one must not keep a refund from being recorded. */
    private static String cut(String text, int length) {
        return text == null || text.length() <= length ? text : text.substring(0, length);
    }

    public UUID getId() {
        return id;
    }

    public Payment getPayment() {
        return payment;
    }

    public int getRefundNo() {
        return refundNo;
    }

    /** {@code <order number>-R<refundNo>}: what the provider knows the refund by. */
    public String getConversationId() {
        return Payment.orderNumber(payment.getConversationId()) + "-R" + refundNo;
    }

    public RefundPurpose getPurpose() {
        return purpose;
    }

    public RefundMethod getMethod() {
        return method;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public RefundStatus getStatus() {
        return status;
    }

    public boolean isRestock() {
        return restock;
    }

    /** For admins only. */
    public String getReason() {
        return reason;
    }

    /** Null unless failed. */
    public RefundFailure getFailure() {
        return failure;
    }

    /** Of the last request; null if it gave none. */
    public String getProviderErrorCode() {
        return providerErrorCode;
    }

    /** Null unless the payment was cancelled as a whole. */
    public String getProviderRef() {
        return providerRef;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    /** Null unless an admin said how it ended. */
    public UUID getResolvedBy() {
        return resolvedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastRequestAt() {
        return lastRequestAt;
    }

    /** Null while it is open. */
    public Instant getCompletedAt() {
        return completedAt;
    }

    /** In the order they are asked for: that of the provider's numbers. */
    public List<RefundItem> getItems() {
        return items.stream()
                .sorted(Comparator.comparing((RefundItem item) ->
                                item.getProviderTransactionId().length())
                        .thenComparing(RefundItem::getProviderTransactionId))
                .toList();
    }
}
