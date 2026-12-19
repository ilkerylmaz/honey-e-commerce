package com.kovan.shop.identity.infrastructure.seed;

import com.kovan.shop.common.infrastructure.seed.SampleData;
import com.kovan.shop.identity.SampleAccountsCreated;
import com.kovan.shop.identity.domain.Address;
import com.kovan.shop.identity.domain.District;
import com.kovan.shop.identity.domain.Role;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserStatus;
import com.kovan.shop.identity.infrastructure.AddressRepository;
import com.kovan.shop.identity.infrastructure.DistrictRepository;
import com.kovan.shop.identity.infrastructure.RoleRepository;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Starts the sample data (spec F6 §9): made-up customers with an address each, and an admin. Runs when the application is
 * ready, after the sample catalog, which the orders need. Everything is one transaction, the orders and payments that
 * other modules add on {@link SampleAccountsCreated} included. If the admin's account exists already, nothing happens; if
 * something fails, nothing is left behind and the shop runs without sample data.
 *
 * <p>The passwords are public (README). That is fine only because this class does not exist outside the local profile.
 */
@SampleData
class SampleAccountsSeeder {

    static final String ADMIN_EMAIL = "yonetici@kovan.example";
    static final String ADMIN_PASSWORD = "kovan-ornek-yonetici";
    static final String CUSTOMER_PASSWORD = "kovan-ornek-musteri";

    /** Older than the oldest sample order. */
    private static final Duration ACCOUNT_AGE = Duration.ofDays(45);

    private record SampleCustomer(
            String email,
            String firstName,
            String lastName,
            String phone,
            String city,
            String district,
            String addressLine) {}

    /** The first one is the account the README names. */
    private static final List<SampleCustomer> CUSTOMERS = List.of(
            customer("deniz", "Deniz", "Kaya", "01", "İstanbul", "Kadıköy", "Moda Caddesi No: 12 Daire: 4"),
            customer("elif", "Elif", "Arslan", "02", "Ankara", "Çankaya", "Tunalı Hilmi Caddesi No: 45 Daire: 7"),
            customer("mert", "Mert", "Yıldız", "03", "İzmir", "Karşıyaka", "Cemal Gürsel Caddesi No: 120 Daire: 3"),
            customer("zeynep", "Zeynep", "Demir", "04", "Bursa", "Nilüfer", "Fatih Sultan Mehmet Bulvarı No: 8"),
            customer("can", "Can", "Şahin", "05", "Antalya", "Muratpaşa", "Işıklar Caddesi No: 31 Daire: 9"),
            customer("ayse", "Ayşe", "Çelik", "06", "Trabzon", "Ortahisar", "Uzun Sokak No: 17 Daire: 2"));

    private static final Logger log = LoggerFactory.getLogger(SampleAccountsSeeder.class);

    private final UserRepository users;
    private final RoleRepository roles;
    private final AddressRepository addresses;
    private final DistrictRepository districts;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final Clock clock;

    SampleAccountsSeeder(
            UserRepository users,
            RoleRepository roles,
            AddressRepository addresses,
            DistrictRepository districts,
            PasswordEncoder passwordEncoder,
            ApplicationEventPublisher events,
            TransactionTemplate transaction,
            Clock clock) {
        this.users = users;
        this.roles = roles;
        this.addresses = addresses;
        this.districts = districts;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
        this.transaction = transaction;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    void onReady() {
        try {
            transaction.executeWithoutResult(status -> seed());
        } catch (RuntimeException ex) {
            log.warn("Sample data could not be created; the shop runs without it", ex);
        }
    }

    /** Needs a transaction. */
    void seed() {
        if (users.findByEmail(ADMIN_EMAIL).isPresent()) {
            log.info("Sample data: exists already, nothing to do");
            return;
        }
        // The database keeps microseconds.
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Instant registeredAt = now.minus(ACCOUNT_AGE);

        User admin = user(ADMIN_EMAIL, passwordEncoder.encode(ADMIN_PASSWORD), null, null, Role.ADMIN, registeredAt);
        List<District> allDistricts = districts.findAllWithCity();
        String passwordHash = passwordEncoder.encode(CUSTOMER_PASSWORD);
        List<SampleAccountsCreated.Customer> customers = new ArrayList<>();
        for (SampleCustomer sample : CUSTOMERS) {
            User user = user(
                    sample.email(), passwordHash, sample.firstName(), sample.lastName(), Role.CUSTOMER, registeredAt);
            Address address = addresses.save(new Address(
                    user.getId(),
                    "Ev",
                    sample.firstName() + " " + sample.lastName(),
                    sample.phone(),
                    district(allDistricts, sample),
                    sample.addressLine(),
                    null,
                    true,
                    registeredAt));
            customers.add(new SampleAccountsCreated.Customer(user.getId(), address.getId()));
        }
        users.flush();
        events.publishEvent(new SampleAccountsCreated(admin.getId(), now, customers));
        log.info("Sample data: created an admin and {} customers with their orders", customers.size());
    }

    private User user(
            String email,
            String passwordHash,
            String firstName,
            String lastName,
            String roleCode,
            Instant registeredAt) {
        Role role = roles.findByCode(roleCode).orElseThrow();
        User user = new User(email, passwordHash, firstName, lastName, UserStatus.ACTIVE, Set.of(role), registeredAt);
        user.verifyEmail(registeredAt);
        return users.save(user);
    }

    private static SampleCustomer customer(
            String mailbox,
            String firstName,
            String lastName,
            String phoneEnd,
            String city,
            String district,
            String addressLine) {
        return new SampleCustomer(
                mailbox + "@kovan.example", firstName, lastName, "+9055500000" + phoneEnd, city, district, addressLine);
    }

    private static District district(List<District> all, SampleCustomer sample) {
        return all.stream()
                .filter(district -> district.getName().equals(sample.district())
                        && district.getCity().getName().equals(sample.city()))
                .findFirst()
                .orElseThrow(
                        () -> new IllegalStateException("No district " + sample.district() + " in " + sample.city()));
    }
}
