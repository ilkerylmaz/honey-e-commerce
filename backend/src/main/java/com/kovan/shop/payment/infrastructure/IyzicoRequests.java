package com.kovan.shop.payment.infrastructure;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.kovan.shop.ordering.PayableOrder;
import com.kovan.shop.payment.application.PaymentGateway;
import com.kovan.shop.payment.domain.CardDetails;
import com.kovan.shop.payment.domain.SensitiveText;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** The bodies sent to iyzico, with its field names. Amounts are strings. */
final class IyzicoRequests {

    private static final String LOCALE = "tr";
    private static final String COUNTRY = "Turkey";

    private IyzicoRequests() {}

    /** POST /payment/3dsecure/initialize */
    record Initialize(
            String locale,
            String conversationId,
            String price,
            String paidPrice,
            String currency,
            int installment,
            String paymentChannel,
            String basketId,
            String paymentGroup,
            String callbackUrl,
            PaymentCard paymentCard,
            Buyer buyer,
            Address shippingAddress,
            Address billingAddress,
            List<BasketItem> basketItems) {

        static Initialize of(PaymentGateway.InitializeCommand command, String callbackUrl, String identityNumber) {
            PayableOrder order = command.order();
            String total = order.grandTotal().toPlainString();
            return new Initialize(
                    LOCALE,
                    command.conversationId(),
                    total,
                    total,
                    order.currency(),
                    1,
                    "WEB",
                    order.number(),
                    "PRODUCT",
                    callbackUrl,
                    PaymentCard.of(command.card()),
                    Buyer.of(order, identityNumber, command.clientIp()),
                    Address.of(order.shippingAddress()),
                    Address.of(order.billingAddress()),
                    basket(order));
        }

        /** Adds up to the price, which iyzico insists on. */
        private static List<BasketItem> basket(PayableOrder order) {
            List<BasketItem> items = new ArrayList<>();
            order.items()
                    .forEach(item -> items.add(new BasketItem(
                            item.id().toString(), item.lineTotal(), item.name(), "Arı ürünleri", "PHYSICAL")));
            if (order.shippingFee().signum() > 0) {
                items.add(
                        new BasketItem(PaymentGateway.SHIPPING_ITEM, order.shippingFee(), "Kargo", "Kargo", "VIRTUAL"));
            }
            return items;
        }

        /** No card and no personal data in logs. */
        @Override
        public String toString() {
            return "Initialize[conversationId=" + conversationId + "]";
        }
    }

    /** Only the mapper of {@link IyzicoClient} writes the digits. */
    record PaymentCard(
            String cardHolderName,
            SensitiveText cardNumber,
            SensitiveText expireYear,
            SensitiveText expireMonth,
            SensitiveText cvc,
            int registerCard) {

        static PaymentCard of(CardDetails card) {
            return new PaymentCard(
                    card.holderName(), card.number(), card.expireYear(), card.expireMonth(), card.cvc(), 0);
        }

        @Override
        public String toString() {
            return "PaymentCard[omitted]";
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Buyer(
            String id,
            String name,
            String surname,
            String identityNumber,
            String email,
            String gsmNumber,
            String registrationAddress,
            String city,
            String country,
            String zipCode,
            String ip) {

        static Buyer of(PayableOrder order, String identityNumber, String ip) {
            PayableOrder.Buyer buyer = order.buyer();
            PayableOrder.Address address = order.shippingAddress();
            return new Buyer(
                    buyer.id().toString(),
                    // An account may lack a name, and iyzico wants both parts.
                    buyer.firstName() == null ? address.fullName() : buyer.firstName(),
                    buyer.lastName() == null ? address.fullName() : buyer.lastName(),
                    identityNumber,
                    buyer.email(),
                    address.phone(),
                    street(address),
                    address.cityName(),
                    COUNTRY,
                    address.postalCode(),
                    ip);
        }

        @Override
        public String toString() {
            return "Buyer[personal data omitted]";
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Address(String contactName, String address, String zipCode, String city, String country) {

        static Address of(PayableOrder.Address address) {
            return new Address(address.fullName(), street(address), address.postalCode(), address.cityName(), COUNTRY);
        }

        @Override
        public String toString() {
            return "Address[personal data omitted]";
        }
    }

    record BasketItem(String id, String price, String name, String category1, String itemType) {

        private BasketItem(String id, BigDecimal price, String name, String category1, String itemType) {
            this(id, price.toPlainString(), name, category1, itemType);
        }
    }

    /** POST /payment/v2/3dsecure/auth */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    record Authorize(
            String locale,
            String conversationId,
            String paymentId,
            String conversationData,
            String paidPrice,
            String basketId,
            String currency) {

        static Authorize of(PaymentGateway.AuthorizeCommand command) {
            return new Authorize(
                    LOCALE,
                    command.conversationId(),
                    command.providerPaymentId(),
                    command.conversationData(),
                    command.amount().toPlainString(),
                    command.orderNumber(),
                    command.currency());
        }
    }

    /** POST /payment/detail */
    record Retrieve(String locale, String conversationId, String paymentId, String paymentConversationId) {

        static Retrieve of(String conversationId, String providerPaymentId) {
            return new Retrieve(LOCALE, conversationId, providerPaymentId, conversationId);
        }
    }

    /** POST /payment/cancel */
    record Cancel(String locale, String conversationId, String paymentId) {

        static Cancel of(PaymentGateway.CancelCommand command) {
            return new Cancel(LOCALE, command.conversationId(), command.providerPaymentId());
        }
    }

    /** POST /payment/refund */
    record Refund(String locale, String conversationId, String paymentTransactionId, String price, String currency) {

        static Refund of(PaymentGateway.RefundCommand command) {
            return new Refund(
                    LOCALE,
                    command.conversationId(),
                    command.providerTransactionId(),
                    command.amount().toPlainString(),
                    command.currency());
        }
    }

    private static String street(PayableOrder.Address address) {
        return address.addressLine() + " " + address.districtName();
    }
}
