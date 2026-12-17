package com.kovan.shop.ordering.application;

import com.kovan.shop.cart.CartApi;
import com.kovan.shop.cart.PurchasableLine;
import com.kovan.shop.cart.ShippingApi;
import com.kovan.shop.catalog.CatalogApi;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.FieldValidationException;
import com.kovan.shop.common.domain.RetryAfter;
import com.kovan.shop.identity.IdentityApi;
import com.kovan.shop.ordering.domain.LegalDocumentType;
import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.domain.OrderAddress;
import com.kovan.shop.ordering.domain.OrderNumber;
import com.kovan.shop.ordering.domain.OrderStatusReason;
import com.kovan.shop.ordering.domain.OrderTotals;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Turns the cart into an order that waits for its payment (spec F4 §5.1). One transaction: whatever goes wrong, the
 * stock, the cart and an earlier unpaid order stay as they were. Locks user, cart, unpaid order, variants, in this
 * order (§5.7); the cart lock makes the checkouts of one customer run one after the other.
 */
@Service
public class CheckoutService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);

    static final String ADDRESS_NOT_FOUND = "ADDRESS_NOT_FOUND";

    private final IdentityApi identity;
    private final CartApi cart;
    private final ShippingApi shipping;
    private final CatalogApi catalog;
    private final OrderRepository orders;
    private final OrderViews views;
    private final OrderingProperties properties;
    private final Clock clock;

    CheckoutService(
            IdentityApi identity,
            CartApi cart,
            ShippingApi shipping,
            CatalogApi catalog,
            OrderRepository orders,
            OrderViews views,
            OrderingProperties properties,
            Clock clock) {
        this.identity = identity;
        this.cart = cart;
        this.shipping = shipping;
        this.catalog = catalog;
        this.orders = orders;
        this.views = views;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Places the order and reserves its stock. An unpaid order of the customer is replaced. The same request sent again
     * with the same key answers with the order it created, as it is now.
     *
     * @throws DomainException 409 CHECKOUT_EMAIL_NOT_VERIFIED, PAYMENT_IN_PROGRESS (the unpaid order is being paid),
     *     CHECKOUT_CART_EMPTY, CHECKOUT_TOTAL_CHANGED or CART_ITEM_OUT_OF_STOCK; 422 IDEMPOTENCY_KEY_REUSED; 400 for an
     *     address that is not the customer's
     */
    @Transactional
    public OrderView place(CheckoutCommand command) {
        UUID userId = command.userId();
        if (!identity.lockCustomer(userId).emailVerified()) {
            throw conflict(ErrorCodes.CHECKOUT_EMAIL_NOT_VERIFIED);
        }
        cart.lock(userId);

        Optional<Order> repeated = orders.findByUserIdAndCheckoutKey(userId, command.idempotencyKey());
        if (repeated.isPresent()) {
            if (!repeated.get().wasPlacedWith(command.requestHash())) {
                throw new DomainException(ErrorCodes.IDEMPOTENCY_KEY_REUSED, HttpStatus.UNPROCESSABLE_CONTENT);
            }
            return views.of(repeated.get());
        }

        OrderAddress shippingAddress = address(userId, command.shippingAddressId(), "shippingAddressId");
        OrderAddress billingAddress = address(userId, command.billingAddressId(), "billingAddressId");

        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        refuseTooManyUnpaid(userId, now);
        Map<UUID, Integer> stockChanges = new HashMap<>();
        Optional<Order> replaced = orders.lockPending(userId);
        // Before the cancellation: the cart counts the pieces of the unpaid order as stock while it is unpaid.
        List<PurchasableLine> lines = cart.purchasableLines(userId);
        replaced.ifPresent(order -> {
            order.cancelUnpaid(OrderStatusReason.REPLACED, userId, now);
            // Now, not with the new order: the database allows one unpaid order, and Hibernate inserts before it
            // updates.
            orders.flush();
            stockChanges.putAll(order.quantities());
        });

        if (lines.isEmpty()) {
            throw conflict(ErrorCodes.CHECKOUT_CART_EMPTY);
        }
        BigDecimal shippingFee = shipping.quote(OrderTotals.subtotal(lines)).fee();
        OrderTotals totals = OrderTotals.of(lines, shippingFee, properties.shippingTaxRate());
        if (totals.grandTotal().compareTo(command.expectedTotal()) != 0) {
            throw conflict(ErrorCodes.CHECKOUT_TOTAL_CHANGED);
        }

        // The unpaid order's pieces and the new order's in one step: the last piece moves over without being for sale
        // in between, and all variants are locked in one order.
        lines.forEach(line -> stockChanges.merge(line.variant().variantId(), -line.quantity(), Integer::sum));
        catalog.changeStock(stockChanges);

        Order order = new Order(
                new Order.Placement(
                        OrderNumber.of(now, orders.nextSequence()),
                        userId,
                        shippingAddress,
                        billingAddress,
                        command.customerNote(),
                        command.idempotencyKey(),
                        command.requestHash(),
                        now,
                        now.plus(properties.reservationTtl())),
                lines,
                totals);
        OrderingProperties.Legal legal = properties.legal();
        order.accepted(LegalDocumentType.PRE_INFO_FORM, legal.preInformationVersion(), command.ip());
        order.accepted(LegalDocumentType.DISTANCE_SALES, legal.distanceSalesVersion(), command.ip());
        orders.save(order);
        log.info(
                "Order {} placed by user {}{}",
                order.getNumber(),
                userId,
                replaced.map(old -> ", replaces " + old.getNumber()).orElse(""));
        return views.of(order);
    }

    /**
     * Every new order holds its stock for a new time to pay, so without a limit one account could keep products sold
     * out by ordering again and again. The cart is locked: checkouts of one customer cannot slip past each other.
     */
    private void refuseTooManyUnpaid(UUID userId, Instant now) {
        Duration window = properties.unpaidOrderWindow();
        List<Instant> unpaid = orders.findUnpaidPlacedSince(userId, now.minus(window));
        int tooMany = unpaid.size() - properties.maxUnpaidOrders();
        if (tooMany >= 0) {
            Duration wait = Duration.between(now, unpaid.get(tooMany).plus(window));
            log.info("User {} has too many unpaid orders", userId);
            throw new DomainException(
                    ErrorCodes.CHECKOUT_TOO_MANY_UNPAID_ORDERS, HttpStatus.TOO_MANY_REQUESTS, RetryAfter.headers(wait));
        }
    }

    private OrderAddress address(UUID userId, UUID addressId, String field) {
        return identity.address(userId, addressId)
                .map(OrderAddress::of)
                .orElseThrow(() -> new FieldValidationException(field, ADDRESS_NOT_FOUND));
    }

    private static DomainException conflict(String code) {
        return new DomainException(code, HttpStatus.CONFLICT);
    }
}
