package com.goodspace.api.ticket;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketNoteRepository extends JpaRepository<TicketNote, Long> {
    List<TicketNote> findByTicketIdOrderByCreatedAtAscIdAsc(Long ticketId);
    List<TicketNote> findByTicketIdAndCustomerVisibleTrueOrderByCreatedAtAscIdAsc(Long ticketId);
    boolean existsByReplyToNote_Id(Long replyToNoteId);

    @Modifying
    @Query("""
            delete from TicketNote note where note.ticket.id in (
                select ticket.id from ServiceTicket ticket where ticket.requester.id = :userId)""")
    void deleteForRequester(Long userId);
}
