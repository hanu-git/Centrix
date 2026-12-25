package com.goodspace.api.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;

/** A user's latest password reset code, and the counts that limit how many they can request and guess. */
@Entity
@Table(name = "password_reset_codes")
public class PasswordResetCode {
    static final Duration LIFETIME = Duration.ofMinutes(10);
    static final Duration RESEND_WAIT = Duration.ofMinutes(1);
    static final int MAX_FAILED_ATTEMPTS = 5;
    static final int MAX_CODES_PER_WINDOW = 10;
    private static final Duration WINDOW = Duration.ofHours(24);

    @Id
    @Column(name = "user_id")
    private Long userId;

    /** Null once the code has been used. */
    @Column(name = "code_hash", length = 100)
    private String codeHash;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "window_started_at", nullable = false)
    private Instant windowStartedAt;

    @Column(name = "codes_in_window", nullable = false)
    private int codesInWindow;

    protected PasswordResetCode() {
    }

    PasswordResetCode(Long userId, Instant now) {
        this.userId = userId;
        this.windowStartedAt = now;
    }

    boolean canIssue(Instant now) {
        // A code that was used or guessed wrong too often can be replaced at once.
        if (usable(now) && now.isBefore(issuedAt.plus(RESEND_WAIT))) {
            return false;
        }
        return codesInWindow < MAX_CODES_PER_WINDOW || windowEnded(now);
    }

    void issue(String newCodeHash, Instant now) {
        if (windowEnded(now)) {
            windowStartedAt = now;
            codesInWindow = 0;
        }
        codeHash = newCodeHash;
        failedAttempts = 0;
        issuedAt = now;
        codesInWindow++;
    }

    boolean usable(Instant now) {
        return codeHash != null && failedAttempts < MAX_FAILED_ATTEMPTS && now.isBefore(issuedAt.plus(LIFETIME));
    }

    void recordFailure() {
        failedAttempts++;
    }

    void markUsed() {
        codeHash = null;
    }

    String getCodeHash() {
        return codeHash;
    }

    private boolean windowEnded(Instant now) {
        return !now.isBefore(windowStartedAt.plus(WINDOW));
    }
}
