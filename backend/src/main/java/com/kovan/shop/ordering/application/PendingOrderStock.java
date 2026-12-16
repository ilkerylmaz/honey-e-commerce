package com.kovan.shop.ordering.application;

import com.kovan.shop.cart.ReservedStock;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** {@link ReservedStock} from the user's pending order. There are no orders before phase 4.2, so nothing is reserved. */
@Component
class PendingOrderStock implements ReservedStock {

    @Override
    public Map<UUID, Integer> quantities(UUID userId) {
        return Map.of();
    }
}
