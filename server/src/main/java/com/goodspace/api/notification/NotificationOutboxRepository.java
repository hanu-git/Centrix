package com.goodspace.api.notification;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutbox, Long> {
    List<NotificationOutbox> findAllByOrderByCreatedAtDesc();

    /** Locks one due row, skipping rows that another server instance has locked. */
    @Query(value = """
            SELECT * FROM notification_outbox
            WHERE delivery_status IN ('PENDING', 'SENDING') AND next_attempt_at <= :now
            ORDER BY next_attempt_at, id
            LIMIT 1
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<NotificationOutbox> lockNextDue(Instant now);

    @Modifying
    @Query("""
            UPDATE NotificationOutbox n
            SET n.deliveryStatus = com.goodspace.api.notification.DeliveryStatus.EXPIRED
            WHERE n.deliveryStatus = com.goodspace.api.notification.DeliveryStatus.PENDING
              AND n.attemptCount = 0 AND n.createdAt < :cutoff
            """)
    int expireUnattempted(Instant cutoff);

    /** Removes emails to this person, and emails about their tickets, which repeat their contact details. */
    @Modifying
    @Query("""
            delete from NotificationOutbox item where item.recipientEmail = :email or item.ticket.id in (
                select ticket.id from ServiceTicket ticket where ticket.requester.id = :userId)""")
    void deleteForUser(Long userId, String email);

    @Modifying
    @Query("delete from NotificationOutbox item where locate(:text, item.body) > 0")
    void deleteContaining(String text);
}
