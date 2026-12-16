package com.kovan.shop.ordering;

/**
 * What the customer is shown of the card that paid.
 *
 * @param last4 the last four digits
 * @param association e.g. MASTER_CARD; may be null
 */
public record PaidCard(String last4, String association) {}
