package com.goodspace.api.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class MailSettingsTest {
    @Test
    void isOffUntilHostAndSenderAreSet() {
        assertEquals(List.of("CENTRIX_MAIL_HOST", "CENTRIX_MAIL_FROM"), settings("", "", "", "").missing());
        assertFalse(settings("smtp.test", "", "", "").configured());
        assertTrue(settings("smtp.test", "", "", "alerts@centrix.test").configured());
    }

    @Test
    void isOffWhenOnlyHalfOfTheLoginIsSet() {
        assertEquals(List.of("CENTRIX_MAIL_PASSWORD"),
                settings("smtp.test", "user", "", "alerts@centrix.test").missing());
        assertEquals(List.of("CENTRIX_MAIL_USERNAME"),
                settings("smtp.test", "", "secret", "alerts@centrix.test").missing());
    }

    @Test
    void doesNotPrintThePassword() {
        assertFalse(settings("smtp.test", "user", "secret", "alerts@centrix.test").toString().contains("secret"));
    }

    private MailSettings settings(String host, String username, String password, String from) {
        return new MailSettings(
                host, 587, username, password, from, "", MailSettings.Security.STARTTLS, 5, Duration.ofHours(24));
    }
}
