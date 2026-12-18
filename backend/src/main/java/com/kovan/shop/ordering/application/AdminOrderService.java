package com.kovan.shop.ordering.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.identity.IdentityApi;
import com.kovan.shop.ordering.OrderStatusChanged;
import com.kovan.shop.ordering.application.OrderAdminAction.Action;
import com.kovan.shop.ordering.domain.AdminOrderFilter;
import com.kovan.shop.ordering.domain.AdminOrderSummary;
import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.domain.Shipment;
import com.kovan.shop.ordering.infrastructure.AdminOrderQueries;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everybody's orders, for admins (spec F5 §5.1, §5.2). Every change first asks whether the admin may still make it, then
 * locks the order and nothing else; of two admins who take the same step, the second gets 409 ORDER_INVALID_TRANSITION.
 * While a refund is open the order does not move: 409 REFUND_IN_PROGRESS. The payment module cancels and refunds.
 * All of them throw 404 RESOURCE_NOT_FOUND for an unknown number.
 */
@Service
public class AdminOrderService {

    private static final Logger log = LoggerFactory.getLogger(AdminOrderService.class);

    private final OrderRepository orders;
    private final AdminOrderQueries queries;
    private final OrderViews views;
    private final IdentityApi identity;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    AdminOrderService(
            OrderRepository orders,
            AdminOrderQueries queries,
            OrderViews views,
            IdentityApi identity,
            ApplicationEventPublisher events,
            Clock clock) {
        this.orders = orders;
        this.queries = queries;
        this.views = views;
        this.identity = identity;
        this.events = events;
        this.clock = clock;
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    public Page<AdminOrderSummary> list(AdminOrderFilter filter, int page, int size) {
        return queries.find(filter, PageRequest.of(page, size));
    }

    @Transactional(readOnly = true)
    public AdminOrderView get(String number) {
        return view(orders.findByNumber(number).orElseThrow(AdminOrderService::notFound));
    }

    @Transactional
    public AdminOrderView prepare(UUID admin, String number) {
        return view(change(admin, number, Action.ORDER_PREPARING, order -> order.prepare(admin, clock.instant())));
    }

    /** The customer gets a mail. */
    @Transactional
    public AdminOrderView ship(UUID admin, String number, Shipment shipment) {
        return view(announced(
                change(admin, number, Action.ORDER_SHIPPED, order -> order.ship(shipment, admin, clock.instant()))));
    }

    /** No second mail: the order page shows the correction. */
    @Transactional
    public AdminOrderView correctShipment(UUID admin, String number, Shipment shipment) {
        return view(change(admin, number, Action.ORDER_SHIPMENT_CORRECTED, order -> order.correctShipment(shipment)));
    }

    /** The customer gets a mail. */
    @Transactional
    public AdminOrderView deliver(UUID admin, String number) {
        return view(announced(
                change(admin, number, Action.ORDER_DELIVERED, order -> order.deliver(admin, clock.instant()))));
    }

    private Order change(UUID admin, String number, Action action, Consumer<Order> step) {
        identity.requirePermission(admin, Permissions.ORDER_MANAGE);
        Order order = orders.lockByNumber(number).orElseThrow(AdminOrderService::notFound);
        Map<String, Object> before = OrderAdminAction.state(order);
        step.accept(order);
        events.publishEvent(OrderAdminAction.of(admin, action, order, before));
        log.info("{} of order {} by admin {}", action, order.getNumber(), admin);
        return order;
    }

    private Order announced(Order order) {
        events.publishEvent(new OrderStatusChanged(order.getId(), order.getStatus()));
        return order;
    }

    /** Copies the lists, which loads them while there is a transaction. */
    private AdminOrderView view(Order order) {
        return new AdminOrderView(
                views.of(order),
                identity.findCustomer(order.getUserId()).orElse(null),
                List.copyOf(order.getHistory()),
                List.copyOf(order.getLegalAcceptances()));
    }

    private static DomainException notFound() {
        return new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
    }
}
