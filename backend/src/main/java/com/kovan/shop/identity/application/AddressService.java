package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.FieldValidationException;
import com.kovan.shop.identity.domain.Address;
import com.kovan.shop.identity.domain.District;
import com.kovan.shop.identity.infrastructure.AddressRepository;
import com.kovan.shop.identity.infrastructure.DistrictRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The addresses of the current user (spec §6.1 "Adresler", acceptance criteria 24–26).
 *
 * <ul>
 *   <li>At most {@link #MAX_ADDRESSES}; one more fails with 409 ADDRESS_LIMIT_REACHED.
 *   <li>A user with addresses always has exactly one default: the first address becomes it, {@code isDefault: true}
 *       moves it, {@code isDefault: false} on the default is ignored, and when the default is deleted the newest
 *       remaining address takes over.
 *   <li>Another user's address is not found (404 RESOURCE_NOT_FOUND): every query is scoped by the owner.
 * </ul>
 *
 * Every write locks the user row first, so concurrent requests of one user cannot pass the limit or leave two defaults.
 */
@Service
public class AddressService {

    public static final int MAX_ADDRESSES = 10;

    /** errors[].code of a districtId that names no district. */
    public static final String DISTRICT_NOT_FOUND = "DISTRICT_NOT_FOUND";

    static final String DISTRICT_FIELD = "districtId";

    private static final Logger log = LoggerFactory.getLogger(AddressService.class);

    private final AccountAccess accounts;
    private final AddressRepository addresses;
    private final DistrictRepository districts;
    private final Clock clock;

    AddressService(AccountAccess accounts, AddressRepository addresses, DistrictRepository districts, Clock clock) {
        this.accounts = accounts;
        this.addresses = addresses;
        this.districts = districts;
        this.clock = clock;
    }

    /** Default first, then newest first. */
    @Transactional(readOnly = true)
    public List<AddressView> list(UUID userId) {
        accounts.live(userId);
        return addresses.findAllOfUser(userId).stream().map(AddressView::of).toList();
    }

    @Transactional
    public AddressView create(UUID userId, AddressCommand command) {
        accounts.lockLive(userId);
        District district = district(command.districtId());
        long count = addresses.countOfUser(userId);
        if (count >= MAX_ADDRESSES) {
            log.info("Address refused: user {} has {} addresses", userId, count);
            throw new DomainException(ErrorCodes.ADDRESS_LIMIT_REACHED, HttpStatus.CONFLICT);
        }
        Instant now = clock.instant();
        boolean makeDefault = count == 0 || command.makeDefault();
        if (makeDefault) {
            unsetDefault(userId, now);
        }
        Address address = addresses.save(new Address(
                userId,
                command.title(),
                command.fullName(),
                command.phone(),
                district,
                command.addressLine(),
                command.postalCode(),
                makeDefault,
                now));
        log.info("Address {} created: user {}", address.getId(), userId);
        return AddressView.of(address);
    }

    @Transactional
    public AddressView update(UUID userId, UUID addressId, AddressCommand command) {
        accounts.lockLive(userId);
        Address address = owned(userId, addressId);
        District district = district(command.districtId());
        Instant now = clock.instant();
        address.update(
                command.title(),
                command.fullName(),
                command.phone(),
                district,
                command.addressLine(),
                command.postalCode(),
                now);
        if (command.makeDefault() && !address.isDefault()) {
            unsetDefault(userId, now);
            address.makeDefault(now);
        }
        log.info("Address {} updated: user {}", addressId, userId);
        return AddressView.of(address);
    }

    @Transactional
    public void delete(UUID userId, UUID addressId) {
        accounts.lockLive(userId);
        Address address = owned(userId, addressId);
        boolean wasDefault = address.isDefault();
        addresses.delete(address);
        addresses.flush();
        if (wasDefault) {
            addresses.findNewestOfUser(userId).ifPresent(next -> next.makeDefault(clock.instant()));
        }
        log.info("Address {} deleted: user {}", addressId, userId);
    }

    /**
     * Unsets the current default and flushes: Hibernate runs inserts before updates in a flush, so without it a new
     * default would hit addresses_one_default_per_user_uk before the old one is unset.
     */
    private void unsetDefault(UUID userId, Instant now) {
        addresses.findDefaultOfUser(userId).ifPresent(current -> {
            current.unsetDefault(now);
            addresses.flush();
        });
    }

    private Address owned(UUID userId, UUID addressId) {
        return addresses
                .findOfUser(addressId, userId)
                .orElseThrow(() -> new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND));
    }

    private District district(int districtId) {
        if (districtId < 1 || districtId > Short.MAX_VALUE) {
            throw new FieldValidationException(DISTRICT_FIELD, DISTRICT_NOT_FOUND);
        }
        return districts
                .findWithCity((short) districtId)
                .orElseThrow(() -> new FieldValidationException(DISTRICT_FIELD, DISTRICT_NOT_FOUND));
    }
}
