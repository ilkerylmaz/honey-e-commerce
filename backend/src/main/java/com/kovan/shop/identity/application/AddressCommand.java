package com.kovan.shop.identity.application;

/**
 * The contents of an address as sent by its owner, validated by the caller (spec §6.2). {@code districtId} is checked
 * against the district list by {@link AddressService}.
 */
public record AddressCommand(
        String title,
        String fullName,
        String phone,
        int districtId,
        String addressLine,
        String postalCode,
        boolean makeDefault) {

    @Override
    public String toString() {
        return "AddressCommand[personal data omitted]";
    }
}
