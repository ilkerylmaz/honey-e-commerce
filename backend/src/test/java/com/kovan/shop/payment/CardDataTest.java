package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.Appender;
import ch.qos.logback.core.AppenderBase;
import com.kovan.shop.payment.application.PaymentReconciliation;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Acceptance criterion 20: no card number, CVC or expiry date in the logs of any level or in any table, whatever happens
 * to the payment. Every logger is set to TRACE while a test runs, those of the libraries included; the output goes to a
 * list instead of the console.
 */
class CardDataTest extends PaymentApiTest {

    /** Expiry date and CVC of every card here: rare enough not to show up by chance. */
    private static final String YEAR = "2087";

    private static final String CVC = "7391";

    /** 15 digits, 4 of which are its CVC. The simulation charges it. */
    private static final String AMEX = "374427000000003";

    @Autowired
    private PaymentReconciliation reconciliation;

    private final Queue<String> lines = new ConcurrentLinkedQueue<>();
    private final Map<Logger, Level> levels = new LinkedHashMap<>();
    private final List<Appender<ILoggingEvent>> silenced = new ArrayList<>();
    private Logger root;
    private Appender<ILoggingEvent> recorder;

    @BeforeEach
    void recordEverything() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        root = context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        for (Logger logger : context.getLoggerList()) {
            if (logger.getLevel() != null) {
                levels.put(logger, logger.getLevel());
                logger.setLevel(logger == root ? Level.TRACE : null);
            }
        }
        root.iteratorForAppenders().forEachRemaining(silenced::add);
        silenced.forEach(root::detachAppender);
        recorder = new AppenderBase<>() {
            @Override
            protected void append(ILoggingEvent event) {
                lines.add(event.getLoggerName() + " " + event.getFormattedMessage()
                        + (event.getThrowableProxy() == null
                                ? ""
                                : ThrowableProxyUtil.asString(event.getThrowableProxy())));
            }
        };
        recorder.setContext(context);
        recorder.start();
        root.addAppender(recorder);
    }

    @AfterEach
    void restoreLogging() {
        root.detachAppender(recorder);
        silenced.forEach(root::addAppender);
        levels.forEach(Logger::setLevel);
    }

    private void attempt(String number, String body) {
        start(buyer, number, UUID.randomUUID().toString(), body);
    }

    @Test
    void cardDataIsNeitherLoggedNorStored() {
        String amex = cardBody("Ada Arı", AMEX, "11", YEAR, CVC);
        String unknownCard = "4242424242424242";
        String wrongNumber = "5528790000000016";

        // Refused before the provider: field rules, then bodies that are no JSON or have the wrong types.
        String number = order();
        attempt(number, cardBody("Ada Arı", wrongNumber, "11", YEAR, CVC));
        attempt(number, cardBody("A", AMEX, "13", YEAR, CVC + "9"));
        attempt(number, amex.substring(0, amex.length() - 1));
        attempt(number, amex.replace("\"" + AMEX + "\"", AMEX + "x"));
        attempt(number, amex.replace("\"" + AMEX + "\"", "[\"" + AMEX + "\"]"));
        attempt(number, amex.replace("\"" + AMEX + "\"", "{\"number\":\"" + AMEX + "\"}"));
        attempt(number, "\"" + AMEX + "\"");
        attempt(number, amex.replace("\"" + AMEX + "\"", AMEX));
        attempt(number, amex.replace("\"" + CVC + "\"", CVC).replace("\"" + YEAR + "\"", YEAR));
        // Refused by the provider, unreachable provider, unknown order.
        attempt(number, cardBody("Ada Arı", unknownCard, "11", YEAR, "739"));
        gateway.onInitialize(number + "-2", () -> {
            throw new IllegalStateException("bug");
        });
        attempt(number, amex);
        attempt("KV-2026-999999", amex);
        assertThat(attempts(number)).containsExactly("1 FAILED CARD_DECLINED", "2 FAILED PROVIDER_UNAVAILABLE");

        // Charged, with an open result and its reconciliation.
        rateLimiter.reset();
        gateway.loseAnswer(number + "-3");
        var started = start(buyer, number, UUID.randomUUID().toString(), amex);
        assertResultPage(callback(bankAnswer(providerPaymentId(started), RIGHT_CODE)), number);
        clock.advance(Duration.ofMinutes(2));
        reconciliation.run();
        assertThat(status(number)).isEqualTo("PAID");
        assertThat(ok(getOrder(number)).path("payment").path("cardLast4").asString())
                .isEqualTo("0003");

        assertThat(lines)
                .as("TRACE was on")
                .anyMatch(line -> line.startsWith("org.hibernate.orm.jdbc.bind"))
                .anyMatch(line -> line.startsWith("org.springframework.web"))
                .anyMatch(line -> line.startsWith("com.kovan.shop.payment"));
        for (String secret : List.of(AMEX, unknownCard, wrongNumber, YEAR, CVC)) {
            assertThat(lines.stream().filter(line -> contains(line, secret)).map(line -> line.split(" ")[0]))
                    .as("loggers that wrote card data")
                    .isEmpty();
            assertThat(tablesWith(secret)).as("tables").isEmpty();
        }
        // The last four digits are the only trace, so the search above does look at the right rows.
        assertThat(tablesWith("0003")).contains("payments", "orders");
    }

    /** A card number anywhere; short numbers only as a whole, not as a part of a uuid, a time or another number. */
    private static boolean contains(String line, String secret) {
        return line.contains(secret)
                && (secret.length() > 4
                        || Pattern.compile("(?<![0-9A-Za-z.:-])" + secret + "(?![0-9A-Za-z.:-])")
                                .matcher(line)
                                .find());
    }

    /** Tables of the shop with the value as a whole word in any column. */
    private List<String> tablesWith(String value) {
        return jdbc.sql("""
                        SELECT table_name FROM information_schema.tables
                        WHERE table_schema = 'shop' AND table_type = 'BASE TABLE'
                        """).query(String.class).list().stream()
                .filter(table -> jdbc.sql("""
                                SELECT EXISTS (SELECT 1 FROM shop.%s t, jsonb_each_text(to_jsonb(t)) AS c
                                               WHERE c.value ~ ('(^|[^0-9A-Za-z.:-])' || :value || '($|[^0-9A-Za-z.:-])'))
                                """.formatted(table))
                        .param("value", value)
                        .query(Boolean.class)
                        .single())
                .toList();
    }
}
