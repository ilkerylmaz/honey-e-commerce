package com.kovan.shop.cart.application;

import com.kovan.shop.cart.domain.ShippingRule;
import com.kovan.shop.cart.infrastructure.StoreSettingRepository;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.identity.IdentityApi;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What shipping costs, for the storefront and for the admins who change it (spec F5 §5.7). */
@Service
public class ShippingSettingsService {

    private static final Logger log = LoggerFactory.getLogger(ShippingSettingsService.class);

    private final StoreSettingRepository settings;
    private final IdentityApi identity;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ShippingSettingsService(
            StoreSettingRepository settings, IdentityApi identity, ApplicationEventPublisher events, Clock clock) {
        this.settings = settings;
        this.identity = identity;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ShippingRule get() {
        return settings.shippingRule();
    }

    /**
     * Applies to every cart and checkout from now on; orders keep the fee they were placed with. The last admin wins,
     * the log has the values before. Does nothing if both values are the same already.
     *
     * @throws DomainException 401 or 403 if the admin may not do this any more, see {@link IdentityApi#requirePermission}
     */
    @Transactional
    public ShippingRule change(UUID admin, ShippingRule rule) {
        identity.requirePermission(admin, Permissions.SETTINGS_WRITE);
        ShippingRule before = settings.lockShippingRule();
        if (!rule.equals(before)) {
            settings.save(rule, admin, clock.instant());
            events.publishEvent(ShippingSettingsAction.of(admin, before, rule));
            log.info("Shipping settings changed from {} to {} by admin {}", before, rule, admin);
        }
        return rule;
    }
}
