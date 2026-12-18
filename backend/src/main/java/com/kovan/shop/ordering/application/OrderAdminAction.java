package com.kovan.shop.ordering.application;

import com.kovan.shop.common.domain.AdminAction;
import com.kovan.shop.ordering.domain.Order;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** An admin changed an order (spec F5 §5.5). Holds nothing about the customer. */
record OrderAdminAction(
        UUID actorUserId,
        Action action,
        UUID entityId,
        String entityLabel,
        Map<String, Object> before,
        Map<String, Object> after)
        implements AdminAction {

    enum Action {
        ORDER_PREPARING,
        ORDER_SHIPPED,
        ORDER_SHIPMENT_CORRECTED,
        ORDER_DELIVERED,
        /** A paid order, after its money went back. */
        ORDER_CANCELLED,
        ORDER_REFUNDED
    }

    enum EntityType {
        ORDER
    }

    /** @param before what {@link #state} said before the change */
    static OrderAdminAction of(UUID admin, Action action, Order order, Map<String, Object> before) {
        return new OrderAdminAction(admin, action, order.getId(), order.getNumber(), before, state(order));
    }

    /** What an admin can change about an order. */
    static Map<String, Object> state(Order order) {
        Map<String, Object> state = new HashMap<>();
        state.put("status", order.getStatus().name());
        putIfKnown(state, "carrier", order.getShipment().carrier());
        putIfKnown(state, "trackingNumber", order.getShipment().trackingNumber());
        return Map.copyOf(state);
    }

    private static void putIfKnown(Map<String, Object> state, String field, String value) {
        if (value != null) {
            state.put(field, value);
        }
    }

    @Override
    public EntityType entityType() {
        return EntityType.ORDER;
    }
}
