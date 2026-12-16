package com.kovan.shop.ordering.application;

import com.kovan.shop.catalog.CatalogImage;
import com.kovan.shop.ordering.domain.Order;
import java.util.Map;
import java.util.UUID;

/**
 * An order with its lines loaded.
 *
 * @param coverImages the products' current pictures by variant id; missing without one
 */
public record OrderView(Order order, Map<UUID, CatalogImage> coverImages) {}
