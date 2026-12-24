package com.goodspace.api.notification;

import com.goodspace.api.ticket.ServiceTicket;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "notification_outbox")
public class NotificationOutbox {
    private static final int MAX_ERROR_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private ServiceTicket ticket;

    @Column(name = "recipient_email", nullable = false, length = 254)
    private String recipientEmail;

    @Column(nullable = false, length = 200)
    private String subject;

    @Column(nullable = false, columnDefinition = "text")
    private String body;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_status", nullable = false, length = 20)
    private DeliveryStatus deliveryStatus = DeliveryStatus.PENDING;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    /** When a pending row is due, or when the claim on a row being sent runs out. */
    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt = Instant.now();

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "last_error", length = MAX_ERROR_LENGTH)
    private String lastError;

    protected NotificationOutbox() {
    }

    public NotificationOutbox(ServiceTicket ticket, String recipientEmail, String subject, String body) {
        this.ticket = ticket;
        this.recipientEmail = recipientEmail;
        this.subject = subject;
        this.body = body;
    }

    void claim(Instant now, Instant leaseEnd) {
        deliveryStatus = DeliveryStatus.SENDING;
        attemptCount++;
        lastAttemptAt = now;
        nextAttemptAt = leaseEnd;
    }

    void markSent(Instant now) {
        deliveryStatus = DeliveryStatus.SENT;
        sentAt = now;
        lastError = null;
    }

    void retryAt(Instant when, String error) {
        deliveryStatus = DeliveryStatus.PENDING;
        nextAttemptAt = when;
        lastError = truncate(error);
    }

    void markFailed(String error) {
        deliveryStatus = DeliveryStatus.FAILED;
        lastError = truncate(error);
    }

    private static String truncate(String error) {
        return error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
    }

    public Long getId() { return id; }
    public ServiceTicket getTicket() { return ticket; }
    public String getRecipientEmail() { return recipientEmail; }
    public String getSubject() { return subject; }
    public String getBody() { return body; }
    public Instant getCreatedAt() { return createdAt; }
    public DeliveryStatus getDeliveryStatus() { return deliveryStatus; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getSentAt() { return sentAt; }
    public String getLastError() { return lastError; }
}
