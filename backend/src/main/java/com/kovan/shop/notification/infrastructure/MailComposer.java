package com.kovan.shop.notification.infrastructure;

import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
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
     */
    public ComposedMail compose(MailTemplate template, String firstName, Map<String, Object> variables) {
        Map<String, Object> all = new HashMap<>(variables);
        all.put("firstName", greetingName(firstName));
        Context context = new Context(TURKISH, all);
        return new ComposedMail(
                messages.getMessage(template.subjectKey(), null, TURKISH),
                text.process(template.templateName(), context),
                html.process(template.templateName(), context));
    }

    /**
     * Defence in depth for the plain-text part, which is not escaped: control characters (line breaks among them)
     * become spaces, so a name cannot add lines to the mail. Callers validate names anyway.
     */
    static String greetingName(String firstName) {
        if (firstName == null) {
            return null;
        }
        String cleaned = firstName.replaceAll("\\p{Cntrl}", " ").strip();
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
