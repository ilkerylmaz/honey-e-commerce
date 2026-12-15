package com.kovan.shop.cart.application;

import com.kovan.shop.cart.ShippingApi;
import com.kovan.shop.cart.ShippingQuote;
import com.kovan.shop.cart.infrastructure.StoreSettingRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads the settings for every quote: one small statement, and a change applies at once. */
@Service
class ShippingService implements ShippingApi {

    private final StoreSettingRepository settings;

    ShippingService(StoreSettingRepository settings) {
        this.settings = settings;
    }

    @Override
    @Transactional(readOnly = true)
    public ShippingQuote quote(BigDecimal subtotal) {
        return settings.shippingRule().quote(subtotal);
    }
}
