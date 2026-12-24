package com.goodspace.api.ticket;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceTicketRepository extends JpaRepository<ServiceTicket, Long> {
    List<ServiceTicket> findByRequesterIdOrderByCreatedAtDesc(Long requesterId);
    List<ServiceTicket> findByAssignedEmployeeIdOrderByUpdatedAtDesc(Long employeeId);

    /** Cancels a customer's unfinished tickets and erases who asked, where, and what they wrote. */
    @Modifying
    @Query("""
            update ServiceTicket ticket set
                ticket.propertyName = 'Deleted', ticket.propertyAddress = 'Deleted',
                ticket.requesterName = 'Deleted account', ticket.requesterEmail = 'Deleted',
                ticket.requesterPhone = 'Deleted', ticket.requestDetails = 'Deleted at the customer''s request',
                ticket.customerMessage = null,
                ticket.status = case when ticket.status in (
                    com.goodspace.api.ticket.TicketStatus.OPEN,
                    com.goodspace.api.ticket.TicketStatus.IN_PROGRESS,
                    com.goodspace.api.ticket.TicketStatus.WAITING_FOR_USER_CONFIRMATION)
                    then com.goodspace.api.ticket.TicketStatus.CANCELED else ticket.status end
            where ticket.requester.id = :userId""")
    void eraseRequester(Long userId);

    @Modifying
    @Query("""
            update ServiceTicket ticket set ticket.assignedEmployee = null
            where ticket.assignedEmployee.id = :userId and ticket.status in (
                com.goodspace.api.ticket.TicketStatus.OPEN,
                com.goodspace.api.ticket.TicketStatus.IN_PROGRESS,
                com.goodspace.api.ticket.TicketStatus.WAITING_FOR_USER_CONFIRMATION)""")
    void unassignUnfinished(Long userId);
}
