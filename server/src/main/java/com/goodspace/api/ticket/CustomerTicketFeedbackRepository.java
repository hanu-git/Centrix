package com.goodspace.api.ticket;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerTicketFeedbackRepository extends JpaRepository<CustomerTicketFeedback, Long> {
    List<CustomerTicketFeedback> findByTicketIdOrderByCreatedAtAsc(Long ticketId);
    Optional<CustomerTicketFeedback> findFirstByTicketIdOrderByCreatedAtDesc(Long ticketId);

    @Modifying
    @Query("update CustomerTicketFeedback item set item.feedback = null where item.author.id = :userId")
    void eraseTextBy(Long userId);
}
