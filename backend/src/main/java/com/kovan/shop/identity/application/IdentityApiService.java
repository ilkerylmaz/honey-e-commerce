package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.CustomerAccount;
import com.kovan.shop.identity.CustomerAddress;
import com.kovan.shop.identity.IdentityApi;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserStatus;
import com.kovan.shop.identity.infrastructure.AddressRepository;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** {@link IdentityApi}, with the same checks as the {@code /me} endpoints. */
@Service
class IdentityApiService implements IdentityApi {

    private final AccountAccess accounts;
    private final UserRepository users;
    private final AddressRepository addresses;

    IdentityApiService(AccountAccess accounts, UserRepository users, AddressRepository addresses) {
        this.accounts = accounts;
        this.users = users;
        this.addresses = addresses;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public CustomerAccount lockCustomer(UUID userId) {
        return customer(accounts.shareLive(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public void requirePermission(UUID userId, String permission) {
        boolean granted = accounts.live(userId).getRoles().stream()
                .flatMap(role -> role.getPermissions().stream())
                .anyMatch(held -> held.getCode().equals(permission));
        if (!granted) {
            throw new DomainException(ErrorCodes.AUTH_ACCESS_DENIED, HttpStatus.FORBIDDEN);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CustomerAccount> findCustomer(UUID userId) {
        return users.findById(userId)
                .filter(user -> user.getStatus() != UserStatus.DELETED)
                .map(IdentityApiService::customer);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CustomerAccount> findCustomers(Set<UUID> userIds) {
        return users.findAllById(userIds).stream()
                .filter(user -> user.getStatus() != UserStatus.DELETED)
                .map(IdentityApiService::customer)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CustomerAddress> address(UUID userId, UUID addressId) {
        return addresses.findOfUser(addressId, userId).map(AddressView::of).map(IdentityApiService::address);
    }

    private static CustomerAccount customer(User user) {
        return new CustomerAccount(
                user.getId(), user.getFirstName(), user.getLastName(), user.getEmail(), user.isEmailVerified());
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
