package com.kovan.shop.ordering;

/** The sales figures for the admin module's dashboard (spec F5 §5.6). */
public interface SalesApi {

    /** As of now; nothing is cached. The number of SQL statements does not depend on the number of orders. */
    SalesOverview overview();
}
