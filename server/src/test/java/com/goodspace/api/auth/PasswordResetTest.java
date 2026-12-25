package com.goodspace.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goodspace.api.support.ApiIntegrationTest;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRole;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.internet.MimeMessage;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Runs the reset flow against a real database and a fake mail server. */
class PasswordResetTest extends ApiIntegrationTest {
    private static final String NEW_PASSWORD = "a-brand-new-password";
    private static final String CODE_PATH = "/api/auth/password-reset/code";
    private static final String RESET_PATH = "/api/auth/password-reset";
    private static final String ME = "/api/users/me";
    private static final Pattern CODE = Pattern.compile("(?m)^([0-9]{6})\\s*$");
    private static final GreenMail MAIL = startMailServer();

    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void mailProperties(DynamicPropertyRegistry registry) {
        registry.add("centrix.mail.host", () -> "127.0.0.1");
        registry.add("centrix.mail.port", () -> MAIL.getSmtp().getPort());
        registry.add("centrix.mail.from", () -> "Centrix <noreply@centrix.test>");
        registry.add("centrix.mail.security", () -> "NONE");
        registry.add("centrix.mail.poll-interval", () -> "1h");
    }

    @AfterAll
    static void stopMailServer() {
        MAIL.stop();
    }

    @BeforeEach
    void emptyMailbox() throws Exception {
        MAIL.purgeEmailFromAllMailboxes();
    }

    @Test
    void theEmailedCodeSetsANewPasswordAndEndsEverySession() throws Exception {
        User customer = customer();
        RequestPostProcessor oldSession = signIn(customer);

        String code = requestCode(customer);
        MimeMessage email = MAIL.getReceivedMessages()[0];
        assertThat(email.getFrom()[0].toString()).isEqualTo("Centrix <noreply@centrix.test>");
        assertThat(email.getAllRecipients()[0].toString()).isEqualTo(customer.getEmail());
        assertThat(email.getSubject()).doesNotContain(code);

        reset(customer.getEmail().toUpperCase(Locale.ROOT), code)
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge(SESSION_COOKIE, 0));

        call(oldSession, GET, ME).andExpect(status().isForbidden());
        attemptSignIn(customer.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
        var signedIn = attemptSignIn(customer.getEmail(), NEW_PASSWORD).andExpect(status().isOk()).andReturn();
        call(sessionFrom(signedIn), GET, ME).andExpect(status().isOk());
        waitForEmails(2);
        assertThat(MAIL.getReceivedMessages()[1].getSubject()).isEqualTo("Your Centrix password was changed");
    }

    @Test
    void aCodeWorksOnce() throws Exception {
        User customer = customer();
        String code = requestCode(customer);

        reset(customer.getEmail(), code).andExpect(status().isNoContent());
        reset(customer.getEmail(), code).andExpect(status().isBadRequest());
    }

    @Test
    void aCodeStopsWorkingAfterFiveWrongGuesses() throws Exception {
        User customer = customer();
        String code = requestCode(customer);
        String wrong = code.equals("000000") ? "000001" : "000000";

        for (int i = 0; i < 5; i++) {
            reset(customer.getEmail(), wrong).andExpect(status().isBadRequest());
        }

        reset(customer.getEmail(), code).andExpect(status().isBadRequest());
        attemptSignIn(customer.getEmail(), PASSWORD).andExpect(status().isOk());
        // The replacement does not have to wait a minute.
        MAIL.purgeEmailFromAllMailboxes();
        reset(customer.getEmail(), requestCode(customer)).andExpect(status().isNoContent());
    }

    @Test
    void aCodeExpires() throws Exception {
        User customer = customer();
        String code = requestCode(customer);
        age(customer, "11 minutes");

        reset(customer.getEmail(), code).andExpect(status().isBadRequest());
    }

    @Test
    void aCodeWorksOnlyForTheAccountItWasSentTo() throws Exception {
        String code = requestCode(customer());
        User other = customer();

        reset(other.getEmail(), code).andExpect(status().isBadRequest());

        attemptSignIn(other.getEmail(), PASSWORD).andExpect(status().isOk());
    }

    @Test
    void aNewCodeReplacesTheOldOneButNotWithinAMinute() throws Exception {
        User customer = customer();
        String first = requestCode(customer);

        call(ANONYMOUS, POST, CODE_PATH, Map.of("email", customer.getEmail())).andExpect(status().isNoContent());
        // The email to another account arrives after the one that should not have been sent would have.
        MAIL.purgeEmailFromAllMailboxes();
        requestCode(customer());
        Thread.sleep(500);
        assertThat(MAIL.getReceivedMessages()).hasSize(1);

        age(customer, "2 minutes");
        MAIL.purgeEmailFromAllMailboxes();
        String second = requestCode(customer);
        if (!first.equals(second)) {
            reset(customer.getEmail(), first).andExpect(status().isBadRequest());
        }
        reset(customer.getEmail(), second).andExpect(status().isNoContent());
    }

    @Test
    void codesPerDayAreLimited() throws Exception {
        User customer = customer();
        requestCode(customer);
        age(customer, "2 minutes");
        jdbc.update("UPDATE password_reset_codes SET codes_in_window = 10 WHERE user_id = ?", customer.getId());
        MAIL.purgeEmailFromAllMailboxes();

        call(ANONYMOUS, POST, CODE_PATH, Map.of("email", customer.getEmail())).andExpect(status().isNoContent());
        Thread.sleep(1000);
        assertThat(MAIL.getReceivedMessages()).isEmpty();

        jdbc.update("UPDATE password_reset_codes SET window_started_at = now() - interval '25 hours' WHERE user_id = ?",
                customer.getId());
        requestCode(customer);
    }

    @Test
    void unknownAndRejectedAccountsLookTheSameButGetNoEmail() throws Exception {
        String rejected = staff(UserRole.EMPLOYEE, AccountStatus.REJECTED).getEmail();
        String unknown = uniqueEmail("nobody");

        for (String email : new String[] {rejected, unknown}) {
            call(ANONYMOUS, POST, CODE_PATH, Map.of("email", email)).andExpect(status().isNoContent());
        }
        String wrongCode = reset(customer().getEmail(), "123456").andReturn().getResponse().getContentAsString();
        assertThat(reset(unknown, "123456").andReturn().getResponse().getContentAsString()).isEqualTo(wrongCode);

        Thread.sleep(1000);
        assertThat(MAIL.getReceivedMessages()).isEmpty();
    }

    @Test
    void neitherTheDatabaseNorTheAdminOutboxShowsTheCode() throws Exception {
        User customer = customer();
        String code = requestCode(customer);

        assertThat(jdbc.queryForObject("SELECT code_hash FROM password_reset_codes WHERE user_id = ?",
                String.class, customer.getId())).startsWith("$2").doesNotContain(code);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_outbox WHERE recipient_email = ?",
                Integer.class, customer.getEmail())).isZero();
    }

    @Test
    void invalidInputIsRefused() throws Exception {
        String email = customer().getEmail();
        call(ANONYMOUS, POST, CODE_PATH, Map.of("email", "nope")).andExpect(status().isBadRequest());
        reset(email, "12ab56").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Enter the 6-digit code from the email."));
        call(ANONYMOUS, POST, RESET_PATH, Map.of("email", email, "code", "123456", "password", "short"))
                .andExpect(status().isBadRequest());
    }

    private String requestCode(User user) throws Exception {
        int before = MAIL.getReceivedMessages().length;
        call(ANONYMOUS, POST, CODE_PATH, Map.of("email", user.getEmail())).andExpect(status().isNoContent());
        waitForEmails(before + 1);
        Matcher code = CODE.matcher(MAIL.getReceivedMessages()[before].getContent().toString());
        assertThat(code.find()).isTrue();
        return code.group(1);
    }

    private ResultActions reset(String email, String code) throws Exception {
        return call(ANONYMOUS, POST, RESET_PATH, Map.of("email", email, "code", code, "password", NEW_PASSWORD));
    }

    private void age(User user, String interval) {
        jdbc.update("UPDATE password_reset_codes SET issued_at = issued_at - ?::interval WHERE user_id = ?",
                interval, user.getId());
    }

    private static void waitForEmails(int count) {
        assertThat(MAIL.waitForIncomingEmail(10_000, count)).as("email arrived").isTrue();
    }

    private static GreenMail startMailServer() {
        GreenMail server = new GreenMail(new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTP));
        server.start();
        return server;
    }
}
