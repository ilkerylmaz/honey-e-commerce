package com.kovan.shop.ordering.infrastructure.seed;

import com.kovan.shop.cart.PurchasableLine;
import com.kovan.shop.cart.ShippingApi;
import com.kovan.shop.catalog.CatalogApi;
import com.kovan.shop.catalog.VariantSnapshot;
import com.kovan.shop.common.infrastructure.seed.SampleData;
import com.kovan.shop.identity.IdentityApi;
import com.kovan.shop.identity.SampleAccountsCreated;
import com.kovan.shop.ordering.PaidCard;
import com.kovan.shop.ordering.RefundPurpose;
import com.kovan.shop.ordering.SampleOrdersCreated;
import com.kovan.shop.ordering.application.OrderingProperties;
import com.kovan.shop.ordering.domain.LegalDocumentType;
import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.domain.OrderAddress;
import com.kovan.shop.ordering.domain.OrderNumber;
import com.kovan.shop.ordering.domain.OrderTotals;
import com.kovan.shop.ordering.domain.Shipment;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import com.kovan.shop.ordering.infrastructure.seed.SampleOrders.Outcome;
import com.kovan.shop.ordering.infrastructure.seed.SampleOrders.SampleLine;
import com.kovan.shop.ordering.infrastructure.seed.SampleOrders.SampleOrder;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Places {@link SampleOrders} for the sample customers (spec F6 §9). Each order goes through the steps of {@link Order}
 * like a real one, only with times in the past, at the catalog's present prices. No mail is sent, nothing is written to
 * the audit log, and the stock stays as it is: the sample catalog already says what is left after these orders.
 */
@SampleData
class SampleOrdersSeeder {

    private static final Duration PAID_AFTER = Duration.ofMinutes(2);
    private static final Duration PREPARED_AFTER = Duration.ofHours(4);
    private static final Duration CANCELLED_AFTER = Duration.ofHours(5);
    private static final Duration SHIPPED_AFTER = Duration.ofHours(24);
    private static final Duration DELIVERED_AFTER = Duration.ofHours(70);
    private static final Duration RETURNED_AFTER = Duration.ofDays(9);

    private static final PaidCard CARD = new PaidCard("0008", "MASTER_CARD");
    private static final String REQUEST_HASH = "0".repeat(64);

    private final IdentityApi identity;
    private final CatalogApi catalog;
    private final ShippingApi shipping;
    private final OrderRepository orders;
    private final OrderingProperties properties;
    private final ApplicationEventPublisher events;

    SampleOrdersSeeder(
            IdentityApi identity,
            CatalogApi catalog,
            ShippingApi shipping,
            OrderRepository orders,
            OrderingProperties properties,
            ApplicationEventPublisher events) {
        this.identity = identity;
        this.catalog = catalog;
        this.shipping = shipping;
        this.orders = orders;
        this.properties = properties;
        this.events = events;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(SampleAccountsCreated accounts) {
        Map<String, VariantSnapshot> variants = variants();
        List<OrderAddress> addresses = accounts.customers().stream()
                .map(customer -> identity.address(customer.userId(), customer.addressId())
                        .map(OrderAddress::of)
                        .orElseThrow())
                .toList();

        List<Order> placed = new ArrayList<>();
        for (SampleOrder sample : SampleOrders.ALL) {
            UUID userId = accounts.customers().get(sample.customer()).userId();
            Order order = place(sample, userId, addresses.get(sample.customer()), variants, accounts.now());
            advance(order, sample.outcome(), accounts.adminId());
            placed.add(orders.save(order));
        }
        orders.flush();
        events.publishEvent(new SampleOrdersCreated(
                accounts.adminId(),
                placed.stream()
                        .filter(order -> order.getPaidAt() != null)
                        .map(SampleOrdersSeeder::paid)
                        .toList()));
    }

    private Map<String, VariantSnapshot> variants() {
        Set<String> skus = SampleOrders.ALL.stream()
                .flatMap(order -> order.lines().stream())
                .map(SampleLine::sku)
                .collect(Collectors.toSet());
        Map<String, VariantSnapshot> variants = catalog.variantsBySku(skus).stream()
                .collect(Collectors.toMap(VariantSnapshot::sku, Function.identity()));
        if (!variants.keySet().equals(skus)) {
            throw new IllegalStateException("The sample orders need the sample catalog (app.seed.catalog)");
        }
        return variants;
    }

    private Order place(
            SampleOrder sample, UUID userId, OrderAddress address, Map<String, VariantSnapshot> variants, Instant now) {
        List<PurchasableLine> lines = sample.lines().stream()
                .map(line -> {
                    VariantSnapshot variant = variants.get(line.sku());
                    BigDecimal total = variant.price().multiply(BigDecimal.valueOf(line.quantity()));
                    return new PurchasableLine(variant, line.quantity(), total);
                })
                .toList();
        BigDecimal shippingFee = shipping.quote(OrderTotals.subtotal(lines)).fee();
        Instant placedAt = now.minus(sample.age());
        Order order = new Order(
                new Order.Placement(
                        OrderNumber.of(placedAt, orders.nextSequence()),
                        userId,
                        address,
                        address,
                        null,
                        UUID.randomUUID(),
                        REQUEST_HASH,
                        placedAt,
                        placedAt.plus(properties.reservationTtl())),
                lines,
                OrderTotals.of(lines, shippingFee, properties.shippingTaxRate()));
        InetAddress ip = InetAddress.getLoopbackAddress();
        OrderingProperties.Legal legal = properties.legal();
        order.accepted(LegalDocumentType.PRE_INFO_FORM, legal.preInformationVersion(), ip);
        order.accepted(LegalDocumentType.DISTANCE_SALES, legal.distanceSalesVersion(), ip);
        return order;
    }

    /** Takes the order from its placement to its outcome, one step after the other. */
    private static void advance(Order order, Outcome outcome, UUID admin) {
        Instant placedAt = order.getPlacedAt();
        if (outcome == Outcome.EXPIRED) {
            order.expire(order.getReservedUntil());
            return;
        }
        Instant paidAt = placedAt.plus(PAID_AFTER);
        order.startCapture(paidAt);
        order.markPaid(CARD, paidAt);
        if (outcome == Outcome.PAID) {
            return;
        }
        if (outcome == Outcome.CANCELLED) {
            refund(order, RefundPurpose.CANCELLATION, admin, placedAt.plus(CANCELLED_AFTER));
            return;
        }
        order.prepare(admin, placedAt.plus(PREPARED_AFTER));
        if (outcome == Outcome.PREPARING) {
            return;
        }
        String trackingNumber = "ORNEK" + order.getNumber().replaceAll("\\D", "");
        order.ship(new Shipment("Örnek Kargo", trackingNumber), admin, placedAt.plus(SHIPPED_AFTER));
        if (outcome == Outcome.SHIPPED) {
            return;
        }
        order.deliver(admin, placedAt.plus(DELIVERED_AFTER));
        if (outcome == Outcome.RETURNED) {
            refund(order, RefundPurpose.RETURN, admin, placedAt.plus(RETURNED_AFTER));
        }
    }

    private static void refund(Order order, RefundPurpose purpose, UUID admin, Instant at) {
        order.startRefund(purpose, at);
        order.finishRefund(admin, at);
    }

    private static SampleOrdersCreated.PaidOrder paid(Order order) {
        Instant refundedAt = order.getRefundedAt();
        RefundPurpose purpose = order.getDeliveredAt() == null ? RefundPurpose.CANCELLATION : RefundPurpose.RETURN;
        return new SampleOrdersCreated.PaidOrder(
                order.getId(),
                order.getNumber(),
                order.getGrandTotal(),
                order.getCurrency(),
                order.getShippingFee(),
                order.getItems().stream()
                        .map(item -> new SampleOrdersCreated.Item(item.getId(), item.getLineTotal()))
                        .toList(),
                CARD,
                order.getPaidAt(),
                refundedAt == null ? null : new SampleOrdersCreated.Refund(purpose, refundedAt));
    }
}
