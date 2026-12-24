package com.goodspace.api.ticket;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/employee/tickets")
public class EmployeeTicketController {
    private final TicketService tickets;

    public EmployeeTicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    @GetMapping
    public List<TicketService.TicketView> assigned(Principal principal) {
        return tickets.assignedTickets(principal.getName());
    }

    @PatchMapping("/{id}/status")
    public TicketService.TicketView updateStatus(
            Principal principal,
            @PathVariable long id,
            @Valid @RequestBody TicketService.StatusRequest request) {
        return tickets.updateStatus(id, principal.getName(), request);
    }

    @GetMapping("/{id}/conversation")
    public List<TicketService.TicketNoteView> conversation(Principal principal, @PathVariable long id) {
        return tickets.staffConversation(id, principal.getName());
    }

    @GetMapping("/{id}/notes")
    public List<TicketService.TicketNoteView> notes(Principal principal, @PathVariable long id) {
        return tickets.ticketNotes(id, principal.getName());
    }

    @PostMapping("/{id}/notes")
    public TicketService.TicketNoteView addNote(
            Principal principal,
            @PathVariable long id,
            @Valid @RequestBody TicketService.NoteRequest request) {
        return tickets.addNote(id, principal.getName(), request.note());
    }
}
