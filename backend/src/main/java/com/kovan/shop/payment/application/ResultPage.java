package com.kovan.shop.payment.application;

import com.kovan.shop.common.infrastructure.web.FrontendProperties;
import java.net.URI;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** The frontend's page with the result of a payment (spec F4 §5, §9). */
@Component
public class ResultPage {

    private static final String PATH = "/odeme/sonuc";
    private static final String ORDER_PARAMETER = "siparis";

    private final FrontendProperties frontend;

    ResultPage(FrontendProperties frontend) {
        this.frontend = frontend;
    }

    /** @param orderNumber as in the database; empty if unknown */
    public URI of(Optional<String> orderNumber) {
        return frontend.link(PATH)
                .queryParamIfPresent(ORDER_PARAMETER, orderNumber)
                .encode()
                .build()
                .toUri();
    }
}
