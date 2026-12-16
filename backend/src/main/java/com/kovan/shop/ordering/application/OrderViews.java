package com.kovan.shop.ordering.application;

import com.kovan.shop.catalog.CatalogApi;
import com.kovan.shop.catalog.CatalogImage;
import com.kovan.shop.catalog.VariantSnapshot;
import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.domain.OrderItem;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Adds to an order what it does not keep itself: the pictures, as the catalog has them now (spec F4 §5). */
@Component
class OrderViews {

    private final CatalogApi catalog;

    OrderViews(CatalogApi catalog) {
        this.catalog = catalog;
    }

    /** Within the transaction that loaded the order: reads its lines. */
    OrderView of(Order order) {
        Map<UUID, CatalogImage> coverImages =
                catalog
                        .variants(order.getItems().stream()
                                .map(OrderItem::getVariantId)
                                .toList())
                        .stream()
                        .filter(variant -> variant.coverImage() != null)
                        .collect(Collectors.toMap(VariantSnapshot::variantId, VariantSnapshot::coverImage));
        return new OrderView(order, coverImages);
    }
}
