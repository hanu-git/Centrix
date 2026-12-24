package com.goodspace.api.notification;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("centrix.mail")
public record MailSettings(
        String host,
        @DefaultValue("587") int port,
        String username,
        String password,
        String from,
        String supportAddress,
        @DefaultValue("STARTTLS") Security security,
        @DefaultValue("5") int maxAttempts,
        @DefaultValue("24h") Duration maxAge) {

    public enum Security { STARTTLS, SSL, NONE }

    public MailSettings {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("centrix.mail.max-attempts must be at least 1.");
        }
    }

    public boolean configured() {
        return missing().isEmpty();
    }

    /** Names the environment variables that still have to be set before email can be sent. */
    public List<String> missing() {
        List<String> missing = new ArrayList<>();
        if (blank(host)) missing.add("CENTRIX_MAIL_HOST");
        if (blank(from)) missing.add("CENTRIX_MAIL_FROM");
        if (blank(username) && !blank(password)) missing.add("CENTRIX_MAIL_USERNAME");
        if (!blank(username) && blank(password)) missing.add("CENTRIX_MAIL_PASSWORD");
        return missing;
    }

    public boolean hasSupportAddress() {
        return !blank(supportAddress);
    }

    public boolean authenticated() {
        return !blank(username);
    }

    /** Leaves the password out so that it cannot reach a log. */
    @Override
    public String toString() {
        return "MailSettings[host=" + host + ", port=" + port + ", from=" + from + ", security=" + security + "]";
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
