package com.kovan.shop.payment.api;

import com.kovan.shop.payment.application.PaymentCallback;
import com.kovan.shop.payment.application.PaymentGateway;
import com.kovan.shop.payment.application.ResultPage;
import com.kovan.shop.payment.application.ThreeDsCallback;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The customer's browser comes back from the bank with a form (spec F4 §5.4). Public, and not for the frontend, hence
 * not in the API document. Always answers 303 to the result page, whose address comes from the settings and the
 * database: nothing of the request ends up in it.
 */
@RestController
@Hidden
class PaymentCallbackController {

    private final PaymentCallback callbacks;
    private final ResultPage resultPage;
    private final PaymentRateLimits rateLimits;

    PaymentCallbackController(PaymentCallback callbacks, ResultPage resultPage, PaymentRateLimits rateLimits) {
        this.callbacks = callbacks;
        this.resultPage = resultPage;
        this.rateLimits = rateLimits;
    }

    @PostMapping(path = PaymentGateway.CALLBACK_PATH, consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    ResponseEntity<Void> callback(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String paymentId,
            @RequestParam(required = false) String conversationData,
            @RequestParam(required = false) String conversationId,
            @RequestParam(required = false) String mdStatus,
            @RequestParam(required = false) String signature,
            HttpServletRequest http) {
        ThreeDsCallback callback =
                new ThreeDsCallback(status, paymentId, conversationData, conversationId, mdStatus, signature);
        PaymentCallback.Outcome outcome = callbacks.handle(callback);
        // Only what changed nothing counts: a flood of forged posts, even from the same proxy address, never keeps a
        // customer's real callback from being processed.
        if (outcome.ignored()) {
            rateLimits.ignoredCallback(http.getRemoteAddr());
        }
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .location(resultPage.of(outcome.orderNumber()))
                .build();
    }
}
