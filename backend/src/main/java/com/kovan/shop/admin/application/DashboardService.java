package com.kovan.shop.admin.application;

import com.kovan.shop.catalog.CatalogApi;
import com.kovan.shop.ordering.SalesApi;
import org.springframework.stereotype.Service;

/** Puts together what the modules know about their own data; this module reads no table itself (spec F5 §3). */
@Service
public class DashboardService {

    private static final int LOW_STOCK_VARIANTS = 10;

    private final SalesApi sales;
    private final CatalogApi catalog;

    DashboardService(SalesApi sales, CatalogApi catalog) {
        this.sales = sales;
        this.catalog = catalog;
    }

    public Dashboard dashboard() {
        return new Dashboard(sales.overview(), catalog.lowStock(LOW_STOCK_VARIANTS));
    }
}
