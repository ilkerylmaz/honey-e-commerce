package com.kovan.shop.admin.application;

import com.kovan.shop.catalog.LowStock;
import com.kovan.shop.ordering.SalesOverview;

/** Everything on the first page of the admin panel (spec F5 §5.6). */
public record Dashboard(SalesOverview sales, LowStock lowStock) {}
