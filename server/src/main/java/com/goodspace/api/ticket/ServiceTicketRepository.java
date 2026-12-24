package com.goodspace.api.ticket;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceTicketRepository extends JpaRepository<ServiceTicket, Long> {
    List<ServiceTicket> findByRequesterIdOrderByCreatedAtDesc(Long requesterId);
    List<ServiceTicket> findByAssignedEmployeeIdOrderByUpdatedAtDesc(Long employeeId);
}
