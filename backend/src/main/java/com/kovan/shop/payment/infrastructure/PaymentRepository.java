package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.payment.domain.Payment;
import com.kovan.shop.payment.domain.PaymentProvider;
import com.kovan.shop.payment.domain.PaymentStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Payments. Change one only after locking its order (spec F4 §5.7), and load it only with {@link #lockById} then: an
 * instance read before the lock would stay as it was.
 */
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    boolean existsByOrderIdAndIdempotencyKey(UUID orderId, UUID idempotencyKey);

    List<Payment> findByOrderIdOrderByAttemptNo(UUID orderId);

    @Query("SELECT COALESCE(MAX(p.attemptNo), 0) FROM Payment p WHERE p.orderId = :orderId")
    int lastAttemptNo(@Param("orderId") UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :id")
    Optional<Payment> lockById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.orderId = :orderId AND p.status IN :statuses ORDER BY p.id")
    List<Payment> lockByOrder(@Param("orderId") UUID orderId, @Param("statuses") Collection<PaymentStatus> statuses);

    /** What never changes about a payment, plus the provider's number of it; locks nothing. */
    @Query("""
            SELECT new com.kovan.shop.payment.infrastructure.PaymentRef(
                p.id, p.orderId, p.provider, p.conversationId, p.providerPaymentId, p.amount, p.currency,
                p.authorizingAt)
            FROM Payment p WHERE p.conversationId = :conversationId
            """)
    Optional<PaymentRef> findRef(@Param("conversationId") String conversationId);

    /** Payments with an open result since before {@code before}, by id, the first ones after {@code after}. */
    @Query("""
            SELECT new com.kovan.shop.payment.infrastructure.PaymentRef(
                p.id, p.orderId, p.provider, p.conversationId, p.providerPaymentId, p.amount, p.currency,
                p.authorizingAt)
            FROM Payment p
            WHERE p.status = AUTHORIZING AND p.provider = :provider AND p.authorizingAt < :before AND p.id > :after
            ORDER BY p.id
            """)
    List<PaymentRef> findAuthorizing(
            @Param("provider") PaymentProvider provider,
            @Param("before") Instant before,
            @Param("after") UUID after,
            Limit limit);
}
