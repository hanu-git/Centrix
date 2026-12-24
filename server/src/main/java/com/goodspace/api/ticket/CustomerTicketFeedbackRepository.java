package com.goodspace.api.ticket;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerTicketFeedbackRepository extends JpaRepository<CustomerTicketFeedback, Long> {
    List<CustomerTicketFeedback> findByTicketIdOrderByCreatedAtAsc(Long ticketId);
    Optional<CustomerTicketFeedback> findFirstByTicketIdOrderByCreatedAtDesc(Long ticketId);
}
