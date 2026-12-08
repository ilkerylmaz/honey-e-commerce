package com.kovan.shop.identity.application;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.core.io.ClassPathResource;

/**
 * Password rules of spec §6.2: at least 10 characters, at most 72 UTF-8 bytes (the bcrypt limit), not on the list of
 * common passwords and not the e-mail address itself. Both comparisons ignore case, in Turkish as well as in English
 * ("İSTANBUL" and "ISTANBUL" both match "istanbul").
 */
public class PasswordPolicy {

    public static final String TOO_SHORT = "PASSWORD_TOO_SHORT";
    public static final String TOO_LONG = "PASSWORD_TOO_LONG";
    public static final String TOO_COMMON = "PASSWORD_TOO_COMMON";

    static final int MIN_LENGTH = 10;
    static final int MAX_BYTES = 72;

    private static final String BLACKLIST = "identity/common-passwords.txt";
    private static final Locale TURKISH = Locale.forLanguageTag("tr");

    private final Set<String> blacklist;

    public PasswordPolicy(Collection<String> commonPasswords) {
        Set<String> folded = new HashSet<>();
        commonPasswords.stream().map(String::strip).filter(p -> !p.isEmpty()).forEach(p -> folded.addAll(fold(p)));
        this.blacklist = Set.copyOf(folded);
    }

    /** The list in {@code identity/common-passwords.txt}; its header names the sources. */
    public static PasswordPolicy fromClasspath() {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new ClassPathResource(BLACKLIST).getInputStream(), StandardCharsets.UTF_8))) {
            return new PasswordPolicy(
                    reader.lines().filter(line -> !line.startsWith("#")).toList());
        } catch (IOException ex) {
            throw new UncheckedIOException("Cannot read " + BLACKLIST, ex);
        }
    }

    /**
     * @param email the account's e-mail address, or null when unknown
     * @return the error code of the first broken rule, or empty if the password is acceptable. A null password is left to
     *     {@code @NotNull}.
     */
    public Optional<String> check(String password, String email) {
        if (password == null) {
            return Optional.empty();
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return Optional.of(TOO_LONG);
        }
        if (password.codePointCount(0, password.length()) < MIN_LENGTH) {
            return Optional.of(TOO_SHORT);
        }
        Set<String> candidates = fold(password);
        if (candidates.stream().anyMatch(blacklist::contains)
                || (email != null && candidates.stream().anyMatch(fold(email.strip())::contains))) {
            return Optional.of(TOO_COMMON);
        }
        return Optional.empty();
    }

    public int size() {
        return blacklist.size();
    }

    /** Lower-case forms under the English and the Turkish rules (I/ı and İ/i differ). */
    private static Set<String> fold(String value) {
        return Set.copyOf(Stream.of(value.toLowerCase(Locale.ROOT), value.toLowerCase(TURKISH))
                .toList());
    }
}
