package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.payment.domain.Refund;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Refunds. Change one only after locking its order (spec F5 §5.3), and load it only with a {@code lock...} method then. */
public interface RefundRepository extends JpaRepository<Refund, UUID> {

    @Query("SELECT COALESCE(MAX(r.refundNo), 0) FROM Refund r WHERE r.payment.id = :paymentId")
    int lastRefundNo(@Param("paymentId") UUID paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Refund r WHERE r.id = :id")
    Optional<Refund> lockById(@Param("id") UUID id);

    /** The payment's open refund, of which there is at most one (refunds_active_payment_id_uk). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT r FROM Refund r
            WHERE r.status = PENDING AND r.payment.id IN (SELECT p.id FROM Payment p WHERE p.orderId = :orderId)
            """)
    Optional<Refund> lockOpen(@Param("orderId") UUID orderId);

    /** With their items, oldest first. */
    @Query("""
            SELECT DISTINCT r FROM Refund r
            JOIN FETCH r.payment p LEFT JOIN FETCH r.items i LEFT JOIN FETCH i.transaction
            WHERE p.orderId = :orderId
            ORDER BY r.createdAt, r.refundNo
            """)
    List<Refund> findByOrder(@Param("orderId") UUID orderId);
}
