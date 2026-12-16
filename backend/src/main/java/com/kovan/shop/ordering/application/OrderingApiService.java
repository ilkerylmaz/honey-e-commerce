package com.kovan.shop.ordering.application;

import com.kovan.shop.cart.CartApi;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.CustomerAccount;
import com.kovan.shop.identity.IdentityApi;
import com.kovan.shop.ordering.OrderPaid;
import com.kovan.shop.ordering.OrderingApi;
import com.kovan.shop.ordering.PaidCard;
import com.kovan.shop.ordering.PayableOrder;
import com.kovan.shop.ordering.PaymentFailure;
import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.domain.OrderAddress;
import com.kovan.shop.ordering.domain.OrderItem;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** {@link OrderingApi}: what a payment does to its order. The rules are in {@link Order}. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
class OrderingApiService implements OrderingApi {

    private static final Logger log = LoggerFactory.getLogger(OrderingApiService.class);

    private final OrderRepository orders;
    private final IdentityApi identity;
    private final CartApi cart;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    OrderingApiService(
            OrderRepository orders, IdentityApi identity, CartApi cart, ApplicationEventPublisher events, Clock clock) {
        this.orders = orders;
        this.identity = identity;
        this.cart = cart;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public PayableOrder beginPayment(UUID userId, String number) {
        CustomerAccount customer = identity.lockCustomer(userId);
        Order order = orders.lockByNumber(userId, number)
                .orElseThrow(() -> new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND));
        order.beginPayment(clock.instant());
        return new PayableOrder(
                order.getId(),
                order.getNumber(),
                order.getGrandTotal(),
                order.getCurrency(),
                order.getShippingFee(),
                order.getItems().stream()
                        .map(item -> new PayableOrder.Item(item.getId(), item.getProductName(), item.getLineTotal()))
                        .toList(),
                new PayableOrder.Buyer(customer.id(), customer.firstName(), customer.lastName(), customer.email()),
                address(order.getShippingAddress()),
                address(order.getBillingAddress()));
    }

    @Override
    public void lock(UUID orderId) {
        UUID userId = orders.findUserId(orderId).orElseThrow(() -> unknown(orderId));
        cart.lock(userId);
        locked(orderId);
    }

    @Override
    public boolean startCapture(UUID orderId) {
        return locked(orderId).startCapture(clock.instant());
    }

    @Override
    public Set<UUID> paid(UUID orderId, PaidCard card) {
        Order order = locked(orderId);
        order.markPaid(card, clock.instant());
        cart.removeOrdered(order.getUserId(), order.quantities());
        events.publishEvent(new OrderPaid(orderId));
        log.info("Order {} paid", order.getNumber());
        return order.getItems().stream().map(OrderItem::getId).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public void paymentFailed(UUID orderId, PaymentFailure failure) {
        locked(orderId).paymentFailed(failure);
    }

    /** Within one transaction the lock is taken once; afterwards this only finds the order again. */
    private Order locked(UUID orderId) {
        return orders.lockById(orderId).orElseThrow(() -> unknown(orderId));
    }

    private static IllegalStateException unknown(UUID orderId) {
        return new IllegalStateException("No order " + orderId);
    }

    private static PayableOrder.Address address(OrderAddress address) {
        return new PayableOrder.Address(
                address.fullName(),
                address.phone(),
                address.cityName(),
                address.districtName(),
                address.addressLine(),
                address.postalCode());
    }
}
