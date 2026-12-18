package com.kovan.shop.notification.infrastructure;

import com.kovan.shop.notification.OrderConfirmation;
import com.kovan.shop.notification.OrderProgress;
import com.kovan.shop.notification.OrderRefund;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.context.MessageSource;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * Renders mails with Thymeleaf: an HTML template and a plain-text template per mail, texts from {@code
 * messages/mail_tr.properties}. Mails are Turkish only for now.
 *
 * <p>The engines are private to this class rather than Spring Boot's auto-configured engine, which serves web views
 * from {@code templates/} with the application-wide message source; mails need a TEXT-mode engine as well and their own
 * message bundle.
 */
@Component
public class MailComposer {

    static final Locale TURKISH = Locale.forLanguageTag("tr");

    /** With the country, which decides the currency. */
    private static final Locale TURKEY = Locale.forLanguageTag("tr-TR");

    private static final String TEMPLATES = "templates/mail/";

    private final MessageSource messages;
    private final SpringTemplateEngine html;
    private final SpringTemplateEngine text;

    public MailComposer() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages/mail");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        // Every message goes through MessageFormat, with or without arguments: one escaping rule ('' for ') everywhere.
        source.setAlwaysUseMessageFormat(true);
        this.messages = source;
        this.html = engine(TemplateMode.HTML, ".html", source);
        this.text = engine(TemplateMode.TEXT, ".txt", source);
    }

    /**
     * @param firstName the recipient's first name for the greeting, or null
     * @param variables the template's own variables (links, validity text)
     * @param subjectArguments for the placeholders of the subject
     */
    public ComposedMail compose(
            MailTemplate template, String firstName, Map<String, Object> variables, Object... subjectArguments) {
        Map<String, Object> all = new HashMap<>(variables);
        all.put("firstName", singleLine(firstName));
        Context context = new Context(TURKISH, all);
        return new ComposedMail(
                messages.getMessage(template.subjectKey(), subjectArguments, TURKISH),
                text.process(template.templateName(), context),
                html.process(template.templateName(), context));
    }

    /** @param firstName as in {@link #compose} */
    public ComposedMail composeOrderConfirmation(String firstName, OrderConfirmation order) {
        String shippingFee = order.shippingFee().signum() == 0
                ? text("mail.order-confirmation.free-shipping")
                : money(order.shippingFee());
        Map<String, Object> variables = new HashMap<>();
        variables.put("orderNumber", order.orderNumber());
        variables.put("lines", order.lines().stream().map(this::line).toList());
        variables.put("subtotal", money(order.subtotal()));
        variables.put("shippingFee", shippingFee);
        variables.put("grandTotal", money(order.grandTotal()));
        variables.put("taxTotal", money(order.taxTotal()));
        variables.put("address", addressLines(order.shippingAddress()));
        variables.put("link", order.link());
        return compose(MailTemplate.ORDER_CONFIRMATION, firstName, variables, order.orderNumber());
    }

    /**
     * @param template {@link MailTemplate#ORDER_SHIPPED} or {@link MailTemplate#ORDER_DELIVERED}
     * @param firstName as in {@link #compose}
     */
    public ComposedMail composeOrderProgress(MailTemplate template, String firstName, OrderProgress order) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("orderNumber", order.orderNumber());
        variables.put("carrier", singleLine(order.carrier()));
        variables.put("trackingNumber", singleLine(order.trackingNumber()));
        variables.put("link", order.link());
        return compose(template, firstName, variables, order.orderNumber());
    }

    /**
     * @param template {@link MailTemplate#ORDER_CANCELLED} or {@link MailTemplate#ORDER_REFUNDED}
     * @param firstName as in {@link #compose}
     */
    public ComposedMail composeOrderRefund(MailTemplate template, String firstName, OrderRefund order) {
        String amount = money(order.amount());
        Map<String, Object> variables = new HashMap<>();
        variables.put("orderNumber", order.orderNumber());
        variables.put(
                "refund",
                order.cardLast4() == null
                        ? text("mail.refund.amount", amount)
                        : text("mail.refund.amount-to-card", amount, order.cardLast4()));
        variables.put("link", order.link());
        return compose(template, firstName, variables, order.orderNumber());
    }

    private Map<String, String> line(OrderConfirmation.Line line) {
        String name = singleLine(line.productName());
        String variant = variant(line);
        return Map.of(
                "name", variant.isEmpty() ? name : name + " (" + variant + ")",
                "quantity", String.valueOf(line.quantity()),
                "unitPrice", money(line.unitPrice()),
                "total", money(line.lineTotal()));
    }

    /** "250 g · Cam", "1,5 kg", "20 ml": as the shop labels its variants (variant-label.ts). May be empty. */
    private String variant(OrderConfirmation.Line line) {
        List<String> parts = new ArrayList<>();
        Integer grams = line.weightGrams();
        if (grams != null) {
            parts.add(
                    grams >= 1000
                            ? text("mail.unit.kilograms", number(grams / 1000.0))
                            : text("mail.unit.grams", number(grams)));
        }
        if (line.volumeMl() != null) {
            parts.add(text("mail.unit.milliliters", number(line.volumeMl())));
        }
        if (line.packaging() != null) {
            parts.add(text("mail.packaging." + line.packaging()));
        }
        return String.join(" · ", parts);
    }

    private static List<String> addressLines(OrderConfirmation.Address address) {
        String place = Stream.of(address.postalCode(), address.districtName(), address.cityName())
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" "));
        return Stream.of(address.fullName(), address.addressLine(), place)
                .map(MailComposer::singleLine)
                .filter(Objects::nonNull)
                .toList();
    }

    private static String number(double value) {
        NumberFormat format = NumberFormat.getNumberInstance(TURKEY);
        format.setMaximumFractionDigits(2);
        return format.format(value);
    }

    /** "₺1.349,90", as in the shop. */
    private static String money(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(TURKEY).format(amount);
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments, TURKISH);
    }

    /**
     * Defence in depth for the plain-text part, which is not escaped: control characters (line breaks among them)
     * become spaces, so a name cannot add lines to the mail. Callers validate their texts anyway.
     *
     * @return null if nothing is left
     */
    static String singleLine(String value) {
        if (value == null) {
            return null;
        }
        String cleaned = value.replaceAll("\\p{Cntrl}", " ").strip();
        return cleaned.isEmpty() ? null : cleaned;
    }

    /** "24 saat", "1 saat", "90 dakika": how long a link is valid, in whole hours where possible. */
    public String describe(Duration validity) {
        long minutes = validity.toMinutes();
        return minutes % 60 == 0
                ? messages.getMessage("mail.validity.hours", new Object[] {minutes / 60}, TURKISH)
                : messages.getMessage("mail.validity.minutes", new Object[] {minutes}, TURKISH);
    }

    private static SpringTemplateEngine engine(TemplateMode mode, String suffix, MessageSource messages) {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix(TEMPLATES);
        resolver.setSuffix(suffix);
        resolver.setTemplateMode(mode);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(true);
        resolver.setCheckExistence(true);
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        engine.setTemplateEngineMessageSource(messages);
        return engine;
    }
}
