package com.kovan.shop.ordering.application;

import com.kovan.shop.common.infrastructure.web.FrontendProperties;
import com.kovan.shop.identity.IdentityApi;
import com.kovan.shop.notification.MailRecipient;
import com.kovan.shop.ordering.domain.Order;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** What every mail about an order needs: its customer and its page in the shop. */
@Component
class OrderMails {

    private static final String ORDER_PAGE = "/hesabim/siparisler/";

    private final IdentityApi identity;
    private final FrontendProperties frontend;

    OrderMails(IdentityApi identity, FrontendProperties frontend) {
        this.identity = identity;
        this.frontend = frontend;
    }

    /** The customer's current address. Empty if the account was deleted since: there is no address any more. */
    Optional<MailRecipient> recipient(Order order) {
        return identity.findCustomer(order.getUserId())
                .map(customer -> new MailRecipient(customer.email(), customer.firstName()));
    }

    String link(Order order) {
        return frontend.link(ORDER_PAGE + order.getNumber()).build().toUriString();
    }
}
