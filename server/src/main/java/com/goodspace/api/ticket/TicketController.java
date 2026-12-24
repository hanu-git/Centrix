package com.goodspace.api.ticket;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {
    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketService.TicketView create(Principal principal,
            @Valid @RequestBody TicketService.CreateTicketRequest request) {
        return ticketService.create(principal.getName(), request);
    }

    @GetMapping("/mine")
    public List<TicketService.TicketView> mine(Principal principal) {
        return ticketService.myTickets(principal.getName());
    }

    @PatchMapping("/{id}/status")
    public TicketService.TicketView updateStatus(
            Principal principal,
            @PathVariable long id,
            @Valid @RequestBody TicketService.StatusRequest request) {
        return ticketService.updateCustomerStatus(id, principal.getName(), request.status());
    }

    @GetMapping("/{id}/conversation")
    public List<TicketService.TicketNoteView> conversation(Principal principal, @PathVariable long id) {
        return ticketService.customerConversation(id, principal.getName());
    }

    @PostMapping("/{id}/conversation")
    public TicketService.TicketView reply(
            Principal principal,
            @PathVariable long id,
            @Valid @RequestBody TicketService.CustomerReplyRequest request) {
        return ticketService.addCustomerReply(id, principal.getName(), request);
    }

    @PostMapping("/{id}/completion")
    public TicketService.TicketView submitCompletionDecision(
            Principal principal,
            @PathVariable long id,
            @Valid @RequestBody TicketService.CompletionDecisionRequest request) {
        return ticketService.submitCompletionDecision(id, principal.getName(), request);
    }
}
