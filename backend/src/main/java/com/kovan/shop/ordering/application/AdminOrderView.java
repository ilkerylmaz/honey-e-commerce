package com.kovan.shop.ordering.application;

import com.kovan.shop.identity.CustomerAccount;
import com.kovan.shop.ordering.domain.LegalAcceptance;
import com.kovan.shop.ordering.domain.OrderStatusChange;
import java.util.List;

/**
 * An order with everything an admin sees.
 *
 * @param customer null if the account is deleted
 * @param history oldest first
 */
public record AdminOrderView(
        OrderView order,
        CustomerAccount customer,
        List<OrderStatusChange> history,
        List<LegalAcceptance> legalAcceptances) {}
