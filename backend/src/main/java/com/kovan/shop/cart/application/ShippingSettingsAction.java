package com.kovan.shop.cart.application;

import com.kovan.shop.cart.domain.ShippingRule;
import com.kovan.shop.common.domain.AdminAction;
import java.util.Map;
import java.util.UUID;

/** An admin changed what shipping costs (spec F5 §5.5, §5.7). */
record ShippingSettingsAction(UUID actorUserId, Map<String, Object> before, Map<String, Object> after)
        implements AdminAction {

    /** The log wants an id, but the settings exist once and have none: always this one. */
    static final UUID SETTINGS_ID = UUID.fromString("00000000-0000-0000-0000-000000000501");

    enum Action {
        SHIPPING_SETTINGS_CHANGED
    }

    enum EntityType {
        SHIPPING_SETTINGS
    }

    static ShippingSettingsAction of(UUID admin, ShippingRule before, ShippingRule after) {
        return new ShippingSettingsAction(admin, state(before), state(after));
    }

    private static Map<String, Object> state(ShippingRule rule) {
        return Map.of(
                "flatFee", rule.flatFee().toPlainString(),
                "freeThreshold", rule.freeThreshold().toPlainString());
    }

    @Override
    public Action action() {
        return Action.SHIPPING_SETTINGS_CHANGED;
    }

    @Override
    public EntityType entityType() {
        return EntityType.SHIPPING_SETTINGS;
    }

    @Override
    public UUID entityId() {
        return SETTINGS_ID;
    }

    /** The type says it all. */
    @Override
    public String entityLabel() {
        return null;
    }
}
