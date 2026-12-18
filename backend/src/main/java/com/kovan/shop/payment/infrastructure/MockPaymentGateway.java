package com.kovan.shop.payment.infrastructure;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.kovan.shop.ordering.PayableOrder;
import com.kovan.shop.ordering.PaymentFailure;
import com.kovan.shop.payment.application.CaptureResult;
import com.kovan.shop.payment.application.InitializeResult;
import com.kovan.shop.payment.application.PaymentGateway;
import com.kovan.shop.payment.application.RefundResult;
import com.kovan.shop.payment.application.ThreeDsCallback;
import com.kovan.shop.payment.application.ThreeDsSimulator;
import com.kovan.shop.payment.domain.PaymentProvider;
import com.kovan.shop.payment.domain.RefundFailure;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Behaves like iyzico without charging anybody or needing a network (local, test). What happens depends on the card
 * ({@link MockCard}); any other is refused, as in the sandbox. The bank's page is served by this
 * application ({@link ThreeDsSimulator}); the callback it sends has iyzico's fields and signature.
 *
 * <p>Payments are kept in memory, without card numbers. After a restart the gateway says about an older payment that it
 * was never told to charge it, which is true enough, and gives its money back.
 */
public final class MockPaymentGateway implements PaymentGateway, ThreeDsSimulator {

    /** The code of the simulated SMS. Any other fails. */
    public static final String RIGHT_CODE = "283126";

    /** Protects nothing: whoever runs the simulation can make every payment succeed anyway. */
    private static final String SIGNING_KEY = "mock";

    /** iyzico's code for "not accepted". */
    private static final String REFUSED = "10220";

    private static final String CONVERSATION_DATA = "mock-conversation-data";

    private final String backendUrl;
    private final Cache<String, MockPayment> payments = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofDays(1))
            .build();

    MockPaymentGateway(String backendUrl) {
        this.backendUrl = backendUrl;
    }

    private static final class MockPayment {

        private final String conversationId;
        private final PayableOrder order;
        private final MockCard card;
        private final String cardLast4;
        private volatile boolean charged;

        private MockPayment(String conversationId, PayableOrder order, MockCard card, String cardLast4) {
            this.conversationId = conversationId;
            this.order = order;
            this.card = card;
            this.cardLast4 = cardLast4;
        }
    }

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.MOCK;
    }

    @Override
    public InitializeResult initialize(InitializeCommand command) {
        Optional<MockCard> card = MockCard.of(command.card().number().reveal());
        if (card.isEmpty()) {
            return new InitializeResult.Rejected(PaymentFailure.CARD_DECLINED, null);
        }
        String id = Long.toString(ThreadLocalRandom.current().nextLong(1_000_000_000_000L, 10_000_000_000_000L));
        payments.put(
                id,
                new MockPayment(
                        command.conversationId(),
                        command.order(),
                        card.get(),
                        command.card().last4()));
        // Like iyzico's answer: a document that sends itself to the bank's page.
        return new InitializeResult.Prepared(id, """
                <!doctype html>
                <html lang="tr">
                <head><meta charset="utf-8"><title>3D Secure</title></head>
                <body>
                <form id="bank" method="get" action="%s"><input type="hidden" name="paymentId" value="%s"></form>
                <script>document.getElementById('bank').submit();</script>
                </body>
                </html>
                """.formatted(backendUrl + PAGE_PATH, id));
    }

    @Override
    public boolean verifyCallback(ThreeDsCallback callback) {
        return CallbackSignature.isValid(callback, SIGNING_KEY);
    }

    @Override
    public CaptureResult authorize(AuthorizeCommand command) {
        MockPayment payment = payments.getIfPresent(command.providerPaymentId());
        if (payment != null) {
            payment.charged = true;
        }
        return retrieve(command.conversationId(), command.providerPaymentId());
    }

    @Override
    public CaptureResult retrieve(String conversationId, String providerPaymentId) {
        MockPayment payment = payments.getIfPresent(providerPaymentId);
        if (payment == null || !payment.charged) {
            return new CaptureResult.NotRequested();
        }
        if (payment.card.failure() != null) {
            return new CaptureResult.Declined(payment.card.failure(), payment.card.errorCode());
        }
        PayableOrder order = payment.order;
        List<CaptureResult.Captured.Item> items = new ArrayList<>();
        order.items()
                .forEach(item ->
                        items.add(charged(providerPaymentId, items, item.id().toString(), item.lineTotal())));
        if (order.shippingFee().signum() > 0) {
            items.add(charged(providerPaymentId, items, SHIPPING_ITEM, order.shippingFee()));
        }
        return new CaptureResult.Captured(
                providerPaymentId,
                payment.conversationId,
                order.number(),
                order.grandTotal(),
                order.grandTotal(),
                order.currency(),
                payment.card.association(),
                null,
                items);
    }

    @Override
    public RefundResult cancel(CancelCommand command) {
        return giveBack(command.providerPaymentId(), command.conversationId());
    }

    @Override
    public RefundResult refund(RefundCommand command) {
        return giveBack(command.providerPaymentId(), command.conversationId());
    }

    private RefundResult giveBack(String providerPaymentId, String reference) {
        MockPayment payment = payments.getIfPresent(providerPaymentId);
        return payment != null && payment.card == MockCard.NEVER_REFUNDED
                ? new RefundResult.Refused(RefundFailure.REFUSED, REFUSED)
                : new RefundResult.Refunded("mock-" + reference);
    }

    private static CaptureResult.Captured.Item charged(
            String paymentId, List<CaptureResult.Captured.Item> before, String itemId, BigDecimal price) {
        return new CaptureResult.Captured.Item(itemId, paymentId + "-" + (before.size() + 1), price);
    }

    // --- the bank ---

    @Override
    public Optional<Challenge> challenge(String providerPaymentId) {
        return Optional.ofNullable(payments.getIfPresent(providerPaymentId))
                .map(payment -> new Challenge(
                        providerPaymentId, payment.order.number(), payment.order.grandTotal(), payment.cardLast4));
    }

    @Override
    public Optional<Map<String, String>> answer(String providerPaymentId, String code) {
        return Optional.ofNullable(payments.getIfPresent(providerPaymentId)).map(payment -> {
            boolean recognised = RIGHT_CODE.equals(code) && payment.card != MockCard.THREEDS_FAILS;
            return signed(new ThreeDsCallback(
                    recognised ? "success" : "failure",
                    // iyzico names the payment only after a successful step.
                    recognised ? providerPaymentId : null,
                    CONVERSATION_DATA,
                    payment.conversationId,
                    recognised ? "1" : "0",
                    null));
        });
    }

    /** The form fields of a callback with the right signature; the one it has does not matter. */
    public static Map<String, String> signed(ThreeDsCallback callback) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("status", callback.status());
        // iyzico sends the field in any case.
        fields.put("paymentId", Objects.requireNonNullElse(callback.providerPaymentId(), ""));
        fields.put("conversationData", callback.conversationData());
        fields.put("conversationId", callback.conversationId());
        fields.put("mdStatus", callback.mdStatus());
        fields.put("signature", CallbackSignature.of(callback, SIGNING_KEY));
        return fields;
    }

    @Override
    public String callbackUrl() {
        return backendUrl + CALLBACK_PATH;
    }
}
