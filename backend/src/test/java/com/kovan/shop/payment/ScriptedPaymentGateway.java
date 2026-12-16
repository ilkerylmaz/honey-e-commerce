package com.kovan.shop.payment;

import com.kovan.shop.payment.application.CaptureResult;
import com.kovan.shop.payment.application.InitializeResult;
import com.kovan.shop.payment.application.PaymentGateway;
import com.kovan.shop.payment.application.ThreeDsCallback;
import com.kovan.shop.payment.domain.PaymentProvider;
import com.kovan.shop.payment.infrastructure.MockPaymentGateway;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;

/**
 * The simulation of the application, except where a test wants another answer. Keeps the calls that charge a card.
 * Answers are per payment (conversation id), because the reconciliation job also sees payments of other tests.
 */
public final class ScriptedPaymentGateway implements PaymentGateway {

    private final ObjectProvider<MockPaymentGateway> mock;

    private final List<String> authorized = new CopyOnWriteArrayList<>();
    private final Map<String, Supplier<InitializeResult>> initializeAnswers = new ConcurrentHashMap<>();
    private final Map<String, Supplier<CaptureResult>> authorizeAnswers = new ConcurrentHashMap<>();
    private final Map<String, Supplier<CaptureResult>> retrieveAnswers = new ConcurrentHashMap<>();
    private final List<String> lostAnswers = new CopyOnWriteArrayList<>();

    ScriptedPaymentGateway(ObjectProvider<MockPaymentGateway> mock) {
        this.mock = mock;
    }

    public void reset() {
        authorized.clear();
        initializeAnswers.clear();
        authorizeAnswers.clear();
        retrieveAnswers.clear();
        lostAnswers.clear();
    }

    public void onInitialize(String conversationId, Supplier<InitializeResult> answer) {
        initializeAnswers.put(conversationId, answer);
    }

    public void onAuthorize(String conversationId, Supplier<CaptureResult> answer) {
        authorizeAnswers.put(conversationId, answer);
    }

    public void onRetrieve(String conversationId, Supplier<CaptureResult> answer) {
        retrieveAnswers.put(conversationId, answer);
    }

    /** The charge arrives, but its answer does not. */
    public void loseAnswer(String conversationId) {
        lostAnswers.add(conversationId);
    }

    /** How often the card of this payment was charged. */
    public long charges(String conversationId) {
        return authorized.stream().filter(conversationId::equals).count();
    }

    @Override
    public PaymentProvider provider() {
        return mock.getObject().provider();
    }

    @Override
    public InitializeResult initialize(InitializeCommand command) {
        Supplier<InitializeResult> answer = initializeAnswers.get(command.conversationId());
        return answer == null ? mock.getObject().initialize(command) : answer.get();
    }

    @Override
    public boolean verifyCallback(ThreeDsCallback callback) {
        return mock.getObject().verifyCallback(callback);
    }

    @Override
    public CaptureResult authorize(ThreeDsCallback callback) {
        authorized.add(callback.conversationId());
        Supplier<CaptureResult> answer = authorizeAnswers.get(callback.conversationId());
        CaptureResult result = answer == null ? mock.getObject().authorize(callback) : answer.get();
        return lostAnswers.contains(callback.conversationId()) ? new CaptureResult.Open("timeout") : result;
    }

    @Override
    public CaptureResult retrieve(String conversationId, String providerPaymentId) {
        Supplier<CaptureResult> answer = retrieveAnswers.get(conversationId);
        return answer == null ? mock.getObject().retrieve(conversationId, providerPaymentId) : answer.get();
    }
}
