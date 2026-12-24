package com.goodspace.api.ticket;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketNoteRepository extends JpaRepository<TicketNote, Long> {
    List<TicketNote> findByTicketIdOrderByCreatedAtAscIdAsc(Long ticketId);
    List<TicketNote> findByTicketIdAndCustomerVisibleTrueOrderByCreatedAtAscIdAsc(Long ticketId);
    boolean existsByReplyToNote_Id(Long replyToNoteId);
}
