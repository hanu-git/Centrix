package com.goodspace.api.auth;

import com.goodspace.api.notification.MailSettings;
import com.goodspace.api.notification.Mailer;
import com.goodspace.api.push.PushDevices;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRepository;
import jakarta.annotation.PreDestroy;
import jakarta.mail.MessagingException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * Replaces a password after the account's owner proves they can read its email.
 *
 * <p>These emails skip the notification outbox, because admins can read it and could use a code to take over an
 * account.
 */
@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final UserRepository users;
    private final PasswordResetCodeRepository codes;
    private final PushDevices pushDevices;
    private final PasswordEncoder passwordEncoder;
    private final Mailer mailer;
    private final MailSettings mailSettings;
    private final TransactionTemplate transactions;
    private final SecureRandom random = new SecureRandom();
    private final ThreadPoolTaskExecutor background = new ThreadPoolTaskExecutor();

    public PasswordResetService(
            UserRepository users,
            PasswordResetCodeRepository codes,
            PushDevices pushDevices,
            PasswordEncoder passwordEncoder,
            Mailer mailer,
            MailSettings mailSettings,
            TransactionTemplate transactions) {
        this.users = users;
        this.codes = codes;
        this.pushDevices = pushDevices;
        this.passwordEncoder = passwordEncoder;
        this.mailer = mailer;
        this.mailSettings = mailSettings;
        this.transactions = transactions;
        background.setCorePoolSize(2);
        background.setQueueCapacity(100);
        background.setThreadNamePrefix("password-reset-");
        background.setWaitForTasksToCompleteOnShutdown(true);
        background.setAwaitTerminationSeconds(20);
        background.initialize();
    }

    @PreDestroy
    void stop() {
        background.shutdown();
    }

    /**
     * Emails a code if the address belongs to an account. All of that happens in the background, so neither the
     * answer nor how long it takes tells the caller whether the account exists.
     */
    public void requestCode(String email) {
        if (!mailSettings.configured()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Password reset emails are not available yet. Please contact Centrix.");
        }
        try {
            background.execute(() -> issueAndSend(AuthService.normalizeEmail(email)));
        } catch (TaskRejectedException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Centrix is busy. Please try again in a few minutes.");
        }
    }

    public void resetPassword(String email, String code, String newPassword) {
        Optional<User> changed = transactions.execute(tx -> changePassword(email, code, newPassword));
        // Thrown outside the transaction, which has to commit the failed attempt.
        User user = changed.orElseThrow(() -> new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "That code is wrong or has expired. Check it, or request a new one."));
        try {
            background.execute(() -> send(user, "Your Centrix password was changed",
                    "The password for your Centrix account was just changed, and every device was signed out."
                            + "\n\nIf this wasn't you, use Forgot password on the sign-in page to choose a new one"
                            + contactSupport() + "."));
        } catch (TaskRejectedException exception) {
            log.warn("Too busy to email user {} that their password was changed.", user.getId());
        }
    }

    private Optional<User> changePassword(String email, String code, String newPassword) {
        Instant now = Instant.now();
        User user = findActive(AuthService.normalizeEmail(email)).orElse(null);
        if (user == null) {
            return Optional.empty();
        }
        PasswordResetCode issued = codes.lockByUserId(user.getId()).filter(row -> row.usable(now)).orElse(null);
        if (issued == null) {
            return Optional.empty();
        }
        if (!passwordEncoder.matches(code, issued.getCodeHash())) {
            issued.recordFailure();
            return Optional.empty();
        }
        issued.markUsed();
        user.changePassword(passwordEncoder.encode(newPassword));
        // This signs out every device. Each one registers again at the next sign-in.
        pushDevices.removeAll(user.getId());
        return Optional.of(user);
    }

    private void issueAndSend(String email) {
        User user = findActive(email).orElse(null);
        if (user == null) {
            return;
        }
        String code = "%06d".formatted(random.nextInt(1_000_000));
        String codeHash = passwordEncoder.encode(code);
        boolean issued = Boolean.TRUE.equals(transactions.execute(tx -> {
            Instant now = Instant.now();
            PasswordResetCode row = codes.lockByUserId(user.getId())
                    .orElseGet(() -> new PasswordResetCode(user.getId(), now));
            if (!row.canIssue(now)) {
                return false;
            }
            row.issue(codeHash, now);
            codes.save(row);
            return true;
        }));
        if (!issued) {
            log.info("No new password reset code for user {}: too soon, or too many in a day.", user.getId());
            return;
        }
        send(user, "Your Centrix password reset code",
                "Your code to reset your Centrix password is:\n\n" + code
                        + "\n\nIt works once and expires in " + PasswordResetCode.LIFETIME.toMinutes() + " minutes."
                        + " Centrix will never ask you for this code."
                        + "\n\nIf you didn't ask for it, ignore this email. Your password has not changed.");
    }

    private Optional<User> findActive(String email) {
        return users.findByEmail(email).filter(user -> user.getAccountStatus() != AccountStatus.REJECTED);
    }

    private void send(User user, String subject, String message) {
        try {
            mailer.send(user.getEmail(), subject, "Hello " + user.getName() + ",\n\n" + message);
        } catch (MailException | MessagingException exception) {
            log.warn("Could not send \"{}\" to user {}: {}", subject, user.getId(), exception.getMessage());
        }
    }

    private String contactSupport() {
        return mailSettings.hasSupportAddress() ? " and write to " + mailSettings.supportAddress() : "";
    }
}
