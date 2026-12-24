package com.goodspace.api.notification;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutbox, Long> {
    List<NotificationOutbox> findAllByOrderByCreatedAtDesc();

    /** Removes emails to this person, and emails about their tickets, which repeat their contact details. */
    @Modifying
    @Query("""
            delete from NotificationOutbox item where item.recipientEmail = :email or item.ticket.id in (
                select ticket.id from ServiceTicket ticket where ticket.requester.id = :userId)""")
    void deleteForUser(Long userId, String email);
}
