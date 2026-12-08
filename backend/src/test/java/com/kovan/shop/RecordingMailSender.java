package com.kovan.shop;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Stands in for SMTP in integration tests. Each sent message is written out and parsed again, as a server would see it,
 * and kept with the name of the sending thread. Tests can make sending fail or block. Messages of all tests of the
 * shared context accumulate, so look them up by recipient.
 */
public final class RecordingMailSender implements JavaMailSender {

    private static final Pattern TOKEN = Pattern.compile("[?&]token=([A-Za-z0-9_-]{43})");

    private final Session session = Session.getInstance(new Properties());
    private final List<RecordedMail> sent = new CopyOnWriteArrayList<>();
    private final AtomicReference<RuntimeException> failure = new AtomicReference<>();
    private final AtomicReference<CountDownLatch> gate = new AtomicReference<>();

    public List<RecordedMail> sentTo(String email) {
        return sent.stream().filter(mail -> mail.to().equalsIgnoreCase(email)).toList();
    }

    /** Every following send throws {@code failure} until {@link #reset()}. */
    public void failWith(RuntimeException failure) {
        this.failure.set(failure);
    }

    /** Every following send waits until the returned latch is counted down (or 20 s pass). */
    public CountDownLatch block() {
        CountDownLatch latch = new CountDownLatch(1);
        gate.set(latch);
        return latch;
    }

    public void reset() {
        failure.set(null);
        CountDownLatch latch = gate.getAndSet(null);
        if (latch != null) {
            latch.countDown();
        }
    }

    @Override
    public MimeMessage createMimeMessage() {
        return new MimeMessage(session);
    }

    @Override
    public MimeMessage createMimeMessage(InputStream contentStream) {
        try {
            return new MimeMessage(session, contentStream);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Override
    public void send(MimeMessage... mimeMessages) {
        CountDownLatch latch = gate.get();
        if (latch != null) {
            try {
                latch.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        RuntimeException toThrow = failure.get();
        if (toThrow != null) {
            throw toThrow;
        }
        Arrays.stream(mimeMessages).map(this::record).forEach(sent::add);
    }

    @Override
    public void send(SimpleMailMessage... simpleMessages) {
        throw new MailSendException("SimpleMailMessage is not used by the application");
    }

    private RecordedMail record(MimeMessage message) {
        try {
            message.saveChanges();
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            message.writeTo(raw);
            MimeMessage parsed = new MimeMessage(session, new ByteArrayInputStream(raw.toByteArray()));
            StringBuilder text = new StringBuilder();
            StringBuilder html = new StringBuilder();
            collect(parsed, text, html);
            return new RecordedMail(
                    ((InternetAddress) parsed.getFrom()[0]).toString(),
                    ((InternetAddress) parsed.getAllRecipients()[0]).getAddress(),
                    parsed.getSubject(),
                    text.toString(),
                    html.toString(),
                    Thread.currentThread().getName());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static void collect(Part part, StringBuilder text, StringBuilder html) throws Exception {
        if (part.isMimeType("text/plain")) {
            text.append(part.getContent());
        } else if (part.isMimeType("text/html")) {
            html.append(part.getContent());
        } else if (part.isMimeType("multipart/*")) {
            Multipart multipart = (Multipart) part.getContent();
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart child = multipart.getBodyPart(i);
                collect(child, text, html);
            }
        }
    }

    /** A sent mail as the server received it. */
    public record RecordedMail(String from, String to, String subject, String text, String html, String thread) {

        /** The token of the single link in the mail; the text and HTML parts must agree on it. */
        public String token() {
            Matcher inText = TOKEN.matcher(text);
            if (!inText.find()) {
                throw new AssertionError("no token link in the mail");
            }
            Matcher inHtml = TOKEN.matcher(html);
            if (!inHtml.find() || !inHtml.group(1).equals(inText.group(1))) {
                throw new AssertionError("the HTML part does not carry the same link");
            }
            return inText.group(1);
        }

        @Override
        public String toString() {
            return "RecordedMail[subject=" + subject + "]";
        }
    }
}
