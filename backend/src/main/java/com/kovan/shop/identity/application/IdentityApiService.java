package com.kovan.shop.identity.application;

import com.kovan.shop.identity.CustomerAccount;
import com.kovan.shop.identity.CustomerAddress;
import com.kovan.shop.identity.IdentityApi;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.infrastructure.AddressRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** {@link IdentityApi}, with the same checks as the {@code /me} endpoints. */
@Service
class IdentityApiService implements IdentityApi {

    private final AccountAccess accounts;
    private final AddressRepository addresses;

    IdentityApiService(AccountAccess accounts, AddressRepository addresses) {
        this.accounts = accounts;
        this.addresses = addresses;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public CustomerAccount lockCustomer(UUID userId) {
        User user = accounts.shareLive(userId);
        return new CustomerAccount(
                user.getId(), user.getFirstName(), user.getLastName(), user.getEmail(), user.isEmailVerified());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CustomerAddress> address(UUID userId, UUID addressId) {
        return addresses.findOfUser(addressId, userId).map(AddressView::of).map(IdentityApiService::address);
    }

    private static CustomerAddress address(AddressView address) {
        return new CustomerAddress(
                address.id(),
                address.fullName(),
                address.phone(),
                address.cityName(),
                address.districtName(),
                address.addressLine(),
                address.postalCode());
    }
}
