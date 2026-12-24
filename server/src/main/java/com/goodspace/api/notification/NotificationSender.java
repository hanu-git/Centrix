package com.goodspace.api.notification;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Emails the rows of the notification outbox.
 *
 * <p>Each row is claimed in one short transaction, sent outside any transaction, and its outcome is recorded in
 * another. A row whose sender dies between sending and recording is sent again, so delivery is at least once.
 */
@Service
public class NotificationSender {
    private static final Logger log = LoggerFactory.getLogger(NotificationSender.class);
    private static final int MAX_PER_RUN = 50;
    /** Longer than one send can take with the connection timeouts in MailConfig. */
    private static final Duration CLAIM_LEASE = Duration.ofMinutes(10);
    private static final Duration[] RETRY_DELAYS = {
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2)
    };

    private final NotificationOutboxRepository notifications;
    private final JavaMailSender mailSender;
    private final MailSettings settings;
    private final TransactionTemplate transactions;

    public NotificationSender(
            NotificationOutboxRepository notifications,
            JavaMailSender mailSender,
            MailSettings settings,
            TransactionTemplate transactions) {
        this.notifications = notifications;
        this.mailSender = mailSender;
        this.settings = settings;
        this.transactions = transactions;
        if (settings.configured()) {
            log.info("Notification email is on, using {}:{}.", settings.host(), settings.port());
        } else {
            log.info("Notification email is off. Not set: {}.", String.join(", ", settings.missing()));
        }
    }

    @Scheduled(
            initialDelayString = "${centrix.mail.poll-interval}",
            fixedDelayString = "${centrix.mail.poll-interval}")
    public void sendDue() {
        if (!settings.configured()) {
            return;
        }
        Instant now = Instant.now();
        Integer expired = transactions.execute(tx ->
                notifications.expireUnattempted(now.minus(settings.maxAge())));
        if (expired != null && expired > 0) {
            log.warn("{} notifications were older than {} and will not be emailed.", expired, settings.maxAge());
        }
        for (int i = 0; i < MAX_PER_RUN; i++) {
            Optional<Email> email = claimNext();
            // After a failure, leave the rest for the next run: the mail server itself may be the problem.
            if (email.isEmpty() || !send(email.get())) {
                return;
            }
        }
    }

    private Optional<Email> claimNext() {
        return transactions.execute(tx -> {
            Instant now = Instant.now();
            return notifications.lockNextDue(now).map(row -> {
                row.claim(now, now.plus(CLAIM_LEASE));
                return new Email(
                        row.getId(), row.getAttemptCount(), row.getRecipientEmail(), row.getSubject(), row.getBody());
            });
        });
    }

    private boolean send(Email email) {
        // Only possible when a sender stopped during the last allowed attempt.
        if (email.attempt() > settings.maxAttempts()) {
            record(email, row -> row.markFailed("The last attempt was interrupted before its outcome was recorded."));
            return true;
        }
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(settings.from());
            if (settings.hasSupportAddress()) {
                helper.setReplyTo(settings.supportAddress());
            }
            helper.setTo(email.recipient());
            helper.setSubject(email.subject());
            helper.setText(email.body());
            mailSender.send(message);
        } catch (MailException | MessagingException exception) {
            String error = describe(exception);
            boolean lastAttempt = email.attempt() >= settings.maxAttempts();
            log.warn("Notification {} attempt {} of {} failed: {}",
                    email.id(), email.attempt(), settings.maxAttempts(), error);
            record(email, row -> {
                if (lastAttempt) {
                    row.markFailed(error);
                } else {
                    row.retryAt(Instant.now().plus(retryDelay(email.attempt())), error);
                }
            });
            return false;
        }
        record(email, row -> row.markSent(Instant.now()));
        return true;
    }

    private void record(Email email, Consumer<NotificationOutbox> outcome) {
        transactions.executeWithoutResult(tx -> notifications.findById(email.id())
                // Skip if the claim ran out and another sender has taken the row over.
                .filter(row -> row.getDeliveryStatus() == DeliveryStatus.SENDING
                        && row.getAttemptCount() == email.attempt())
                .ifPresent(outcome));
    }

    static Duration retryDelay(int attempt) {
        return RETRY_DELAYS[Math.min(attempt, RETRY_DELAYS.length) - 1];
    }

    private static String describe(Exception exception) {
        String message = exception.getMessage();
        return message == null ? exception.getClass().getSimpleName() : message;
    }

    private record Email(long id, int attempt, String recipient, String subject, String body) {
    }
}
