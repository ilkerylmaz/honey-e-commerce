package com.kovan.shop.ordering.application;

import com.kovan.shop.cart.ReservedStock;
import com.kovan.shop.ordering.domain.ReservedPieces;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** {@link ReservedStock} from the user's unpaid order. */
@Component
class PendingOrderStock implements ReservedStock {

    private final OrderRepository orders;

    PendingOrderStock(OrderRepository orders) {
        this.orders = orders;
    }

    @Override
    public Map<UUID, Integer> quantities(UUID userId) {
        return orders.findReserved(userId).stream()
                .collect(Collectors.toMap(ReservedPieces::variantId, ReservedPieces::quantity));
    }
}
