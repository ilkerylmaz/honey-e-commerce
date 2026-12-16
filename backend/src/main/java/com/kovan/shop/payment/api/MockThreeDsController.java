package com.kovan.shop.payment.api;

import com.kovan.shop.payment.application.ThreeDsSimulator;
import com.kovan.shop.payment.application.ThreeDsSimulator.Challenge;
import io.swagger.v3.oas.annotations.Hidden;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/**
 * The simulated bank's 3D Secure page (spec F4 §8.1). Does not exist unless payments are simulated. The only place where
 * the backend writes text for people: it plays somebody else's website, so it has nothing from the frontend.
 */
@RestController
@RequestMapping(ThreeDsSimulator.PAGE_PATH)
@ConditionalOnProperty(name = "app.payment.provider", havingValue = "mock")
@Hidden
class MockThreeDsController {

    private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

    private final ThreeDsSimulator bank;

    MockThreeDsController(ThreeDsSimulator bank) {
        this.bank = bank;
    }

    @GetMapping
    ResponseEntity<String> page(@RequestParam String paymentId) {
        return bank.challenge(paymentId)
                .map(challenge -> ok(form(challenge)))
                .orElseGet(MockThreeDsController::unknownPayment);
    }

    @PostMapping(consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    ResponseEntity<String> answer(@RequestParam String paymentId, @RequestParam(defaultValue = "") String code) {
        return bank.answer(paymentId, code.strip())
                .map(fields -> ok(backToShop(fields)))
                .orElseGet(MockThreeDsController::unknownPayment);
    }

    private static ResponseEntity<String> ok(String html) {
        return ResponseEntity.ok().contentType(HTML).body(html);
    }

    private static ResponseEntity<String> unknownPayment() {
        return ResponseEntity.status(404)
                .contentType(HTML)
                .body(document("<p>Bu ödeme bulunamadı. Mağazaya dönüp yeniden dene.</p>"));
    }

    private static String form(Challenge challenge) {
        return document("""
                <p><strong>Deneme bankası.</strong> Gerçek ödeme alınmaz.</p>
                <dl>
                <dt>Sipariş</dt><dd>%s</dd>
                <dt>Tutar</dt><dd>₺%s</dd>
                <dt>Kart</dt><dd>**** %s</dd>
                </dl>
                <form method="post" action="%s">
                <input type="hidden" name="paymentId" value="%s">
                <label for="code">SMS kodu</label>
                <input id="code" name="code" inputmode="numeric" autocomplete="one-time-code" autofocus>
                <p>Doğru kod: 283126. Başka her kod doğrulamayı başarısız yapar.</p>
                <button type="submit">Onayla</button>
                </form>
                """.formatted(
                        escape(challenge.orderNumber()),
                        escape(challenge.amount().toPlainString()),
                        escape(challenge.cardLast4()),
                        ThreeDsSimulator.PAGE_PATH,
                        escape(challenge.providerPaymentId())));
    }

    /** Sends itself, like the page of a real bank. */
    private String backToShop(Map<String, String> fields) {
        String inputs = fields.entrySet().stream()
                .map(field -> "<input type=\"hidden\" name=\"%s\" value=\"%s\">"
                        .formatted(escape(field.getKey()), escape(field.getValue())))
                .collect(Collectors.joining("\n"));
        return document("""
                <form id="shop" method="post" action="%s">
                %s
                <button type="submit">Mağazaya dön</button>
                </form>
                <script>document.getElementById('shop').submit();</script>
                """.formatted(escape(bank.callbackUrl()), inputs));
    }

    private static String document(String body) {
        return """
                <!doctype html>
                <html lang="tr">
                <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>3D Secure (deneme)</title>
                <style>
                body { font: 1rem/1.5 system-ui, sans-serif; max-width: 24rem; margin: 3rem auto; padding: 0 1rem; }
                input:not([type=hidden]), button { display: block; width: 100%%; box-sizing: border-box; padding: .6rem;
                  font: inherit; margin-top: .25rem; }
                </style>
                </head>
                <body>
                %s
                </body>
                </html>
                """.formatted(body);
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, StandardCharsets.UTF_8.name());
    }
}
