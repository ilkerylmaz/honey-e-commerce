package com.kovan.shop.payment;

import com.kovan.shop.payment.application.CaptureResult;
import com.kovan.shop.payment.application.InitializeResult;
import com.kovan.shop.payment.application.PaymentGateway;
import com.kovan.shop.payment.application.RefundResult;
import com.kovan.shop.payment.application.ThreeDsCallback;
import com.kovan.shop.payment.domain.PaymentProvider;
import com.kovan.shop.payment.infrastructure.MockPaymentGateway;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;

/**
 * The simulation of the application, except where a test wants another answer. Keeps the calls that charge a card.
 * Answers are per payment (conversation id), because the reconciliation job also sees payments of other tests.
 */
public final class ScriptedPaymentGateway implements PaymentGateway {

    public static final Supplier<RefundResult> AS_SIMULATED = () -> null;

    private final ObjectProvider<MockPaymentGateway> mock;

    private final List<String> authorized = new CopyOnWriteArrayList<>();
    private final Map<String, Supplier<InitializeResult>> initializeAnswers = new ConcurrentHashMap<>();
    private final Map<String, Supplier<CaptureResult>> authorizeAnswers = new ConcurrentHashMap<>();
    private final Map<String, Supplier<CaptureResult>> retrieveAnswers = new ConcurrentHashMap<>();
    private final List<String> lostAnswers = new CopyOnWriteArrayList<>();
    private final Map<String, List<String>> refundCalls = new ConcurrentHashMap<>();
    private final Map<String, Queue<Supplier<RefundResult>>> refundAnswers = new ConcurrentHashMap<>();

    ScriptedPaymentGateway(ObjectProvider<MockPaymentGateway> mock) {
        this.mock = mock;
    }

    public void reset() {
        authorized.clear();
        initializeAnswers.clear();
        authorizeAnswers.clear();
        retrieveAnswers.clear();
        lostAnswers.clear();
        refundCalls.clear();
        refundAnswers.clear();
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

    /** What the next requests of the refund get, one after the other; {@link #AS_SIMULATED} leaves it to the mock. */
    @SafeVarargs
    public final void onRefund(String conversationId, Supplier<RefundResult>... answers) {
        refundAnswers.put(conversationId, new ConcurrentLinkedQueue<>(List.of(answers)));
    }

    /** "CANCEL payment amount" or "REFUND transaction amount", in the order they were asked for. */
    public List<String> refundCalls(String conversationId) {
        return List.copyOf(refundCalls.getOrDefault(conversationId, List.of()));
    }

    @Override
    public RefundResult cancel(CancelCommand command) {
        return refund(
                command.conversationId(),
                "CANCEL " + command.providerPaymentId() + " " + command.amount(),
                () -> mock.getObject().cancel(command));
    }

    @Override
    public RefundResult refund(RefundCommand command) {
        return refund(
                command.conversationId(),
                "REFUND " + command.providerTransactionId() + " " + command.amount(),
                () -> mock.getObject().refund(command));
    }

    private RefundResult refund(String conversationId, String call, Supplier<RefundResult> simulation) {
        refundCalls
                .computeIfAbsent(conversationId, id -> new CopyOnWriteArrayList<>())
                .add(call);
        Queue<Supplier<RefundResult>> answers = refundAnswers.get(conversationId);
        Supplier<RefundResult> answer = answers == null ? null : answers.poll();
        return answer == null || answer == AS_SIMULATED ? simulation.get() : answer.get();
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
    public CaptureResult authorize(AuthorizeCommand command) {
        authorized.add(command.conversationId());
        Supplier<CaptureResult> answer = authorizeAnswers.get(command.conversationId());
        CaptureResult result = answer == null ? mock.getObject().authorize(command) : answer.get();
        return lostAnswers.contains(command.conversationId()) ? new CaptureResult.Open("timeout") : result;
    }

    @Override
    public CaptureResult retrieve(String conversationId, String providerPaymentId) {
        Supplier<CaptureResult> answer = retrieveAnswers.get(conversationId);
        return answer == null ? mock.getObject().retrieve(conversationId, providerPaymentId) : answer.get();
    }
}
