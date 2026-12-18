package com.kovan.shop.ordering.domain;

/**
 * How a parcel travels, as an admin typed it in: free text, shown as it is.
 *
 * @param carrier may be null, like the tracking number
 */
public record Shipment(String carrier, String trackingNumber) {

    public static final int MAX_LENGTH = 60;
}
