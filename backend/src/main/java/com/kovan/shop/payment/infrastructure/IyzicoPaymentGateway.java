package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.ordering.PaymentFailure;
import com.kovan.shop.payment.application.CaptureResult;
import com.kovan.shop.payment.application.InitializeResult;
import com.kovan.shop.payment.application.PaymentGateway;
import com.kovan.shop.payment.application.ThreeDsCallback;
import com.kovan.shop.payment.domain.PaymentProvider;
import com.kovan.shop.payment.infrastructure.IyzicoClient.NoAnswerException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/**
 * Payments through iyzico, sandbox only ({@link IyzicoProperties}). Reads its answers strictly (spec F4 §5.5): charged
 * is only what iyzico says so with the right signature, refused only what it names a clear reason for. Everything else
 * stays open.
 */
final class IyzicoPaymentGateway implements PaymentGateway {

    static final String INITIALIZE_PATH = "/payment/3dsecure/initialize";
    static final String AUTHORIZE_PATH = "/payment/v2/3dsecure/auth";
    static final String RETRIEVE_PATH = "/payment/detail";

    private static final Integer FRAUD_APPROVED = 1;
    private static final Integer FRAUD_DECLINED = -1;

    private final IyzicoClient client;
    private final String secretKey;
    private final String identityNumber;
    private final String callbackUrl;

    IyzicoPaymentGateway(IyzicoClient client, String secretKey, String identityNumber, String backendUrl) {
        this.client = client;
        this.secretKey = secretKey;
        this.identityNumber = identityNumber;
        this.callbackUrl = backendUrl + CALLBACK_PATH;
    }

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.IYZICO;
    }

    @Override
    public InitializeResult initialize(InitializeCommand command) {
        IyzicoResponse response;
        try {
            response = client.post(INITIALIZE_PATH, IyzicoRequests.Initialize.of(command, callbackUrl, identityNumber));
        } catch (NoAnswerException ex) {
            return new InitializeResult.Unavailable(ex.getMessage());
        }
        if (!response.succeeded()) {
            return IyzicoErrors.refusal(response.errorCode())
                    .<InitializeResult>map(failure -> new InitializeResult.Rejected(failure, response.errorCode()))
                    .orElseGet(() -> new InitializeResult.Unavailable(failed(response)));
        }
        if (!response.isInitializeSignedWith(secretKey)
                || !command.conversationId().equals(response.conversationId())) {
            return new InitializeResult.Unavailable("answer with a wrong signature");
        }
        return html(response)
                .<InitializeResult>map(html -> new InitializeResult.Prepared(response.paymentId(), html))
                .orElseGet(() -> new InitializeResult.Unavailable("answer without a 3D Secure page"));
    }

    private static Optional<String> html(IyzicoResponse response) {
        if (response.paymentId() == null || response.threeDSHtmlContent() == null) {
            return Optional.empty();
        }
        try {
            byte[] html = Base64.getMimeDecoder().decode(response.threeDSHtmlContent());
            return Optional.of(new String(html, StandardCharsets.UTF_8)).filter(text -> !text.isBlank());
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    @Override
    public boolean verifyCallback(ThreeDsCallback callback) {
        return CallbackSignature.isValid(callback, secretKey);
    }

    @Override
    public CaptureResult authorize(AuthorizeCommand command) {
        IyzicoResponse response;
        try {
            response = client.post(AUTHORIZE_PATH, IyzicoRequests.Authorize.of(command));
        } catch (NoAnswerException ex) {
            return new CaptureResult.Open(ex.getMessage());
        }
        if (response.succeeded()) {
            return charged(response);
        }
        return IyzicoErrors.refusal(response.errorCode())
                .<CaptureResult>map(failure -> new CaptureResult.Declined(failure, response.errorCode()))
                .orElseGet(() -> new CaptureResult.Open(failed(response)));
    }

    @Override
    public CaptureResult retrieve(String conversationId, String providerPaymentId) {
        IyzicoResponse response;
        try {
            response = client.post(RETRIEVE_PATH, IyzicoRequests.Retrieve.of(conversationId, providerPaymentId));
        } catch (NoAnswerException ex) {
            return new CaptureResult.Open(ex.getMessage());
        }
        return switch (response.paymentStatus()) {
            case "SUCCESS" -> charged(response);
            // Final, whatever the reason was.
            case "FAILURE" ->
                new CaptureResult.Declined(
                        IyzicoErrors.refusal(response.errorCode()).orElse(PaymentFailure.CARD_DECLINED),
                        response.errorCode());
            case "INIT_THREEDS", "CALLBACK_THREEDS" -> new CaptureResult.NotRequested();
            // The question failed, which says nothing about the payment.
            case null -> new CaptureResult.Open(failed(response));
            default -> new CaptureResult.Open("unknown payment status");
        };
    }

    private CaptureResult charged(IyzicoResponse response) {
        if (!response.isPaymentSignedWith(secretKey)) {
            return new CaptureResult.Untrusted();
        }
        if (FRAUD_DECLINED.equals(response.fraudStatus())) {
            return new CaptureResult.Declined(PaymentFailure.CARD_DECLINED, response.errorCode());
        }
        if (!FRAUD_APPROVED.equals(response.fraudStatus())) {
            return new CaptureResult.Open("under review, fraud status " + response.fraudStatus());
        }
        return new CaptureResult.Captured(
                response.paymentId(),
                response.conversationId(),
                response.basketId(),
                response.price(),
                response.paidPrice(),
                response.currency(),
                response.cardAssociation(),
                response.cardFamily(),
                items(response));
    }

    private static List<CaptureResult.Captured.Item> items(IyzicoResponse response) {
        return response.itemTransactions() == null
                ? List.of()
                : response.itemTransactions().stream()
                        .map(item -> new CaptureResult.Captured.Item(
                                item.itemId(), item.paymentTransactionId(), item.paidPrice()))
                        .toList();
    }

    private static String failed(IyzicoResponse response) {
        return "error code " + response.errorCode();
    }
}
