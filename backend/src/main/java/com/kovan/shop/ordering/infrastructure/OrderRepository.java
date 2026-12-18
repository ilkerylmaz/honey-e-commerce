package com.kovan.shop.ordering.infrastructure;

import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.domain.OrderSummary;
import com.kovan.shop.ordering.domain.ReservedPieces;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Orders. Every change of an order starts with one of the {@code lock...} methods, after the cart and before the
 * variants (spec F4 §5.7). They are conditional on what they look for, and Postgres checks the condition again after
 * waiting for another transaction, so the row they return is up to date. Load the order only through them in such a
 * transaction: an instance read before the lock would stay as it was.
 */
public interface OrderRepository extends JpaRepository<Order, UUID> {

    /** The number part of the next order's number. */
    @Query(value = "SELECT nextval('shop.order_number_seq')", nativeQuery = true)
    long nextSequence();

    Optional<Order> findByUserIdAndCheckoutKey(UUID userId, UUID checkoutKey);

    Optional<Order> findByUserIdAndNumber(UUID userId, String number);

    /** Anybody's order: only for admins. */
    Optional<Order> findByNumber(String number);

    /** Anybody's order: only for admins. */
    @Query("SELECT o.id FROM Order o WHERE o.number = :number")
    Optional<UUID> findId(@Param("number") String number);

    /** Whose order it is, which never changes: needed to lock the cart before the order. */
    @Query("SELECT o.userId FROM Order o WHERE o.id = :id")
    Optional<UUID> findUserId(@Param("id") UUID id);

    /** The order, locked until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> lockById(@Param("id") UUID id);

    /** The user's order with this number, locked until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.userId = :userId AND o.number = :number")
    Optional<Order> lockByNumber(@Param("userId") UUID userId, @Param("number") String number);

    /** Anybody's order with this number, locked until the transaction ends: only for admins. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.number = :number")
    Optional<Order> lockByNumber(@Param("number") String number);

    /** The user's unpaid order, at most one (orders_pending_user_id_uk), locked until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.userId = :userId AND o.status = PENDING_PAYMENT")
    Optional<Order> lockPending(@Param("userId") UUID userId);

    /**
     * Locks an order whose time to pay is over. Empty if it was paid, cancelled or expired meanwhile, if the result of
     * its payment is open, or if another transaction is working on it (then the next run looks again).
     */
    @Query(value = """
                    SELECT id FROM shop.orders
                    WHERE id = :id AND status = 'PENDING_PAYMENT' AND reserved_until < :now
                      AND capture_started_at IS NULL
                    FOR NO KEY UPDATE SKIP LOCKED
                    """, nativeQuery = true)
    Optional<UUID> lockOverdue(@Param("id") UUID id, @Param("now") Instant now);

    /** Orders {@link #lockOverdue} is for, by id, the first ones after {@code after}. Locks nothing. */
    @Query("""
            SELECT o.id FROM Order o
            WHERE o.status = PENDING_PAYMENT AND o.reservedUntil < :now AND o.captureStartedAt IS NULL AND o.id > :after
            ORDER BY o.id
            """)
    List<UUID> findOverdue(@Param("now") Instant now, @Param("after") UUID after, Limit limit);

    /** What the user's unpaid order holds, as committed. */
    @Query("""
            SELECT new com.kovan.shop.ordering.domain.ReservedPieces(i.variantId, i.quantity) FROM OrderItem i
            WHERE i.order.userId = :userId AND i.order.status = PENDING_PAYMENT
            """)
    List<ReservedPieces> findReserved(@Param("userId") UUID userId);

    /** When the user's orders that were never paid were placed, those placed after {@code since}, oldest first. */
    @Query("""
            SELECT o.placedAt FROM Order o
            WHERE o.userId = :userId AND o.paidAt IS NULL AND o.placedAt > :since
            ORDER BY o.placedAt
            """)
    List<Instant> findUnpaidPlacedSince(@Param("userId") UUID userId, @Param("since") Instant since);

    /** The user's orders, newest first, without those that were closed unpaid (spec F4 §3). */
    @Query(value = """
                    SELECT new com.kovan.shop.ordering.domain.OrderSummary(
                        o.number, o.placedAt, o.status, o.grandTotal,
                        (SELECT SUM(i.quantity) FROM OrderItem i WHERE i.order = o))
                    FROM Order o
                    WHERE o.userId = :userId AND (o.status NOT IN (EXPIRED, CANCELLED) OR o.paidAt IS NOT NULL)
                    ORDER BY o.placedAt DESC, o.id
                    """, countQuery = """
                    SELECT COUNT(o) FROM Order o
                    WHERE o.userId = :userId AND (o.status NOT IN (EXPIRED, CANCELLED) OR o.paidAt IS NOT NULL)
                    """)
    Page<OrderSummary> findSummaries(@Param("userId") UUID userId, Pageable page);
}
