package com.kovan.shop.payment.application;

import com.kovan.shop.payment.domain.Payment;
import java.util.List;

/** Everything about the money of an order, both lists oldest first. */
public record OrderPaymentsView(List<Payment> payments, List<RefundView> refunds) {}
