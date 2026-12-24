package com.goodspace.api.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.goodspace.api.ticket.TicketService;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.AccountType;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRepository;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/** Runs the real application and migrations against a throwaway PostgreSQL and a fake mail server. */
@SpringBootTest
@ActiveProfiles("test")
class NotificationSenderTest {
    private static final String LOGIN = "mailer";
    private static final String PASSWORD = "fake-password";
    private static final int MAX_ATTEMPTS = 3;

    private static final EmbeddedPostgres postgres = startPostgres();
    private static final int smtpPort = freePort();
    private GreenMail mailServer;

    @Autowired private TicketService tickets;
    @Autowired private UserRepository users;
    @Autowired private NotificationOutboxRepository notifications;
    @Autowired private NotificationSender sender;
    @Autowired private JavaMailSender mailSender;
    @Autowired private TransactionTemplate transactions;
    @Autowired private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("app.jwt.secret", () -> "test-only-signing-key-of-at-least-32-bytes");
        registry.add("app.cors.allowed-origins", () -> "https://app.centrix.test");
        registry.add("centrix.mail.host", () -> "127.0.0.1");
        registry.add("centrix.mail.port", () -> smtpPort);
        registry.add("centrix.mail.username", () -> LOGIN);
        registry.add("centrix.mail.password", () -> PASSWORD);
        registry.add("centrix.mail.from", () -> "Centrix <alerts@centrix.test>");
        registry.add("centrix.mail.support-address", () -> "support@centrix.test");
        registry.add("centrix.mail.security", () -> "NONE");
        registry.add("centrix.mail.max-attempts", () -> MAX_ATTEMPTS);
        // The tests start each run themselves.
        registry.add("centrix.mail.poll-interval", () -> "1h");
    }

    @AfterAll
    static void stopPostgres() throws IOException {
        postgres.close();
    }

    @BeforeEach
    void emptyOutbox() {
        notifications.deleteAll();
    }

    @AfterEach
    void stopMailServer() {
        if (mailServer != null) {
            mailServer.stop();
        }
    }

    @Test
    void emailsTheAssignedEmployeeOnce() throws Exception {
        startMailServer(PASSWORD);
        String employee = assignTicket();

        sender.sendDue();
        sender.sendDue();

        MimeMessage[] received = mailServer.getReceivedMessages();
        assertEquals(1, received.length);
        assertEquals(employee, received[0].getAllRecipients()[0].toString());
        assertEquals("Centrix <alerts@centrix.test>", received[0].getFrom()[0].toString());
        assertEquals("support@centrix.test", received[0].getReplyTo()[0].toString());
        assertTrue(received[0].getSubject().startsWith("Centrix ticket assigned: #"));
        assertTrue(received[0].getContent().toString().contains("Lift stuck – 2nd floor"));
        NotificationOutbox row = onlyRow();
        assertEquals(DeliveryStatus.SENT, row.getDeliveryStatus());
        assertEquals(1, row.getAttemptCount());
        assertNotNull(row.getSentAt());
        assertNull(row.getLastError());
    }

    @Test
    void waitsAndThenRetriesAfterAFailure() {
        assignTicket();

        sender.sendDue();

        NotificationOutbox row = onlyRow();
        assertEquals(DeliveryStatus.PENDING, row.getDeliveryStatus());
        assertEquals(1, row.getAttemptCount());
        assertNotNull(row.getLastError());

        startMailServer(PASSWORD);
        sender.sendDue();
        assertEquals(0, mailServer.getReceivedMessages().length, "not due yet");

        makeDue();
        sender.sendDue();
        assertEquals(1, mailServer.getReceivedMessages().length);
        row = onlyRow();
        assertEquals(DeliveryStatus.SENT, row.getDeliveryStatus());
        assertEquals(2, row.getAttemptCount());
        assertNull(row.getLastError());
    }

    @Test
    void stopsAtTheAttemptLimit() {
        startMailServer("a-different-password");
        assignTicket();

        for (int i = 0; i < MAX_ATTEMPTS + 2; i++) {
            makeDue();
            sender.sendDue();
        }

        NotificationOutbox row = onlyRow();
        assertEquals(DeliveryStatus.FAILED, row.getDeliveryStatus());
        assertEquals(MAX_ATTEMPTS, row.getAttemptCount());
        assertNotNull(row.getLastError());
        assertNull(row.getSentAt());
        assertEquals(0, mailServer.getReceivedMessages().length);
    }

    @Test
    void doesNotSendTheOldBacklog() {
        startMailServer(PASSWORD);
        assignTicket();
        jdbc.update("UPDATE notification_outbox SET created_at = now() - interval '25 hours'");

        sender.sendDue();

        assertEquals(DeliveryStatus.EXPIRED, onlyRow().getDeliveryStatus());
        assertEquals(0, mailServer.getReceivedMessages().length);
    }

    @Test
    void picksUpARowWhoseSenderStopped() {
        startMailServer(PASSWORD);
        assignTicket();
        jdbc.update("UPDATE notification_outbox SET delivery_status = 'SENDING', attempt_count = 1, "
                + "next_attempt_at = now() + interval '5 minutes'");
        sender.sendDue();
        assertEquals(DeliveryStatus.SENDING, onlyRow().getDeliveryStatus(), "still claimed");

        makeDue();
        sender.sendDue();
        assertEquals(DeliveryStatus.SENT, onlyRow().getDeliveryStatus());

        jdbc.update("UPDATE notification_outbox SET delivery_status = 'SENDING', attempt_count = ?", MAX_ATTEMPTS);
        makeDue();
        sender.sendDue();
        assertEquals(DeliveryStatus.FAILED, onlyRow().getDeliveryStatus());
        assertEquals(1, mailServer.getReceivedMessages().length);
    }

    @Test
    void leavesARowThatAnotherInstanceHasLocked() throws Exception {
        startMailServer(PASSWORD);
        assignTicket();

        transactions.executeWithoutResult(tx -> {
            assertTrue(notifications.lockNextDue(Instant.now()).isPresent());
            CompletableFuture.runAsync(sender::sendDue).orTimeout(10, TimeUnit.SECONDS).join();
        });
        assertEquals(0, mailServer.getReceivedMessages().length);

        sender.sendDue();
        assertEquals(1, mailServer.getReceivedMessages().length);
    }

    @Test
    void sendsNothingWhenUnconfigured() {
        startMailServer(PASSWORD);
        assignTicket();
        MailSettings unconfigured = new MailSettings(
                "", smtpPort, "", "", "", "", MailSettings.Security.NONE, MAX_ATTEMPTS, Duration.ofHours(24));

        new NotificationSender(notifications, mailSender, unconfigured, transactions).sendDue();

        NotificationOutbox row = onlyRow();
        assertEquals(DeliveryStatus.PENDING, row.getDeliveryStatus());
        assertEquals(0, row.getAttemptCount());
        assertEquals(0, mailServer.getReceivedMessages().length);
    }

    /** Assigns a new ticket the way an admin does, and returns the employee's email address. */
    private String assignTicket() {
        String unique = Long.toString(System.nanoTime());
        User customer = users.saveAndFlush(new User(
                "Customer", "customer" + unique + "@centrix.test", "x", AccountType.CORPORATE, "Tower", "1 Main St"));
        User employee = User.employee("Employee", "employee" + unique + "@centrix.test", "x", "5550100");
        employee.setAccountStatus(AccountStatus.APPROVED);
        employee = users.saveAndFlush(employee);
        var ticket = tickets.create(customer.getEmail(), new TicketService.CreateTicketRequest(
                "Lifts", "Lift stuck – 2nd floor", "5550101"));
        tickets.assignEmployee(ticket.id(), employee.getId());
        // Keep only the employee's email, so that each test follows a single row.
        jdbc.update("DELETE FROM notification_outbox WHERE recipient_email <> ?", employee.getEmail());
        return employee.getEmail();
    }

    private NotificationOutbox onlyRow() {
        var rows = notifications.findAll();
        assertEquals(1, rows.size());
        return rows.getFirst();
    }

    private void makeDue() {
        jdbc.update("UPDATE notification_outbox SET next_attempt_at = now() - interval '1 second'");
    }

    private void startMailServer(String password) {
        mailServer = new GreenMail(new ServerSetup(smtpPort, "127.0.0.1", ServerSetup.PROTOCOL_SMTP));
        mailServer.setUser(LOGIN, password);
        mailServer.start();
    }

    private static EmbeddedPostgres startPostgres() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static int freePort() {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
