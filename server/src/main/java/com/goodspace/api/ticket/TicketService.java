package com.goodspace.api.ticket;

import com.goodspace.api.notification.NotificationOutbox;
import com.goodspace.api.notification.NotificationOutboxRepository;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRepository;
import com.goodspace.api.user.UserRole;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TicketService {
    private final ServiceTicketRepository tickets;
    private final TicketNoteRepository notes;
    private final CustomerTicketFeedbackRepository customerFeedback;
    private final UserRepository users;
    private final NotificationOutboxRepository notifications;

    public TicketService(
            ServiceTicketRepository tickets,
            TicketNoteRepository notes,
            CustomerTicketFeedbackRepository customerFeedback,
            UserRepository users,
            NotificationOutboxRepository notifications) {
        this.tickets = tickets;
        this.notes = notes;
        this.customerFeedback = customerFeedback;
        this.users = users;
        this.notifications = notifications;
    }

    @Transactional
    public TicketView create(String email, CreateTicketRequest request) {
        User requester = userByEmail(email);
        requirePropertyDetails(requester);
        ServiceTicket ticket = tickets.saveAndFlush(new ServiceTicket(
                requester,
                request.requesterPhone().trim(),
                request.serviceName().trim(),
                request.requestDetails().trim()));
        return view(ticket);
    }

    @Transactional(readOnly = true)
    public List<TicketView> myTickets(String email) {
        User requester = userByEmail(email);
        return tickets.findByRequesterIdOrderByCreatedAtDesc(requester.getId()).stream().map(this::customerView).toList();
    }

    @Transactional(readOnly = true)
    public List<TicketView> assignedTickets(String email) {
        User employee = userByEmail(email);
        return tickets.findByAssignedEmployeeIdOrderByUpdatedAtDesc(employee.getId()).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<TicketView> allTickets() {
        return tickets.findAll().stream().map(this::view).toList();
    }

    @Transactional
    public TicketView updateStatus(long ticketId, String email, StatusRequest request) {
        ServiceTicket ticket = ticketById(ticketId);
        User actor = userByEmail(email);
        ensureAssignedOrAdmin(ticket, actor);
        if (request.status() == TicketStatus.WAITING_FOR_USER_CONFIRMATION) {
            if (request.customerMessage() == null || request.customerMessage().isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Add an update for the customer before requesting confirmation.");
            }
            String customerMessage = request.customerMessage().trim();
            ticket.setCustomerMessage(customerMessage);
            ticket.setStatus(request.status());
            ServiceTicket saved = tickets.saveAndFlush(ticket);
            notes.saveAndFlush(new TicketNote(
                    saved, actor, customerMessage, true, saved.getStatus(), true, null));
            return view(saved);
        }
        ticket.setStatus(request.status());
        return view(tickets.save(ticket));
    }

    @Transactional
    public TicketView updateCustomerStatus(long ticketId, String email, TicketStatus status) {
        ServiceTicket ticket = ticketById(ticketId);
        User requester = userByEmail(email);
        if (!ticket.getRequester().getId().equals(requester.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only update your own service requests.");
        }
        boolean canCancel = status == TicketStatus.CANCELED
                && (ticket.getStatus() == TicketStatus.OPEN
                        || ticket.getStatus() == TicketStatus.IN_PROGRESS
                        || ticket.getStatus() == TicketStatus.WAITING_FOR_USER_CONFIRMATION);
        if (!canCancel) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That status update is not available for this request.");
        }
        ticket.setStatus(status);
        return customerView(tickets.save(ticket));
    }

    @Transactional
    public TicketView submitCompletionDecision(long ticketId, String email, CompletionDecisionRequest request) {
        ServiceTicket ticket = ticketById(ticketId);
        User requester = userByEmail(email);
        if (!ticket.getRequester().getId().equals(requester.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only update your own service requests.");
        }
        if (ticket.getStatus() != TicketStatus.COMPLETED
                && ticket.getStatus() != TicketStatus.WAITING_FOR_USER_CONFIRMATION) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only completed tickets can be confirmed or reopened.");
        }

        if (request.action() == FeedbackAction.CONFIRMED) {
            if (request.rating() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A rating from 1 to 5 is required to confirm completion.");
            }
            ticket.setStatus(TicketStatus.COMPLETED);
            ticket.confirmCompletion(request.rating());
            tickets.saveAndFlush(ticket);
            customerFeedback.saveAndFlush(new CustomerTicketFeedback(
                    ticket, requester, FeedbackAction.CONFIRMED, request.rating(), cleanFeedback(request.feedback())));
        } else if (request.action() == FeedbackAction.REOPENED) {
            String feedback = cleanFeedback(request.feedback());
            if (feedback == null || feedback.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tell us what still needs attention to reopen this ticket.");
            }
            ticket.setStatus(TicketStatus.IN_PROGRESS);
            tickets.saveAndFlush(ticket);
            customerFeedback.saveAndFlush(new CustomerTicketFeedback(
                    ticket, requester, FeedbackAction.REOPENED, null, feedback));
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose whether to confirm or reopen the ticket.");
        }
        return customerView(ticket);
    }

    @Transactional
    public TicketView assignEmployee(long ticketId, long employeeId) {
        ServiceTicket ticket = ticketById(ticketId);
        User employee = approvedEmployee(employeeId);
        ticket.assignTo(employee);
        ServiceTicket saved = tickets.saveAndFlush(ticket);
        notifications.save(new NotificationOutbox(
                saved,
                employee.getEmail(),
                "Centrix ticket assigned: #" + saved.getId(),
                assignmentMessage(saved)));
        return view(saved);
    }

    @Transactional
    public TicketView assignExternal(long ticketId, ExternalAssigneeRequest request) {
        ServiceTicket ticket = ticketById(ticketId);
        User employee = approvedEmployee(request.employeeId());
        ticket.assignExternal(
                employee,
                request.name().trim(),
                request.phoneNumber().trim(),
                cleanOptional(request.company()),
                cleanOptional(request.address()));
        ServiceTicket saved = tickets.saveAndFlush(ticket);
        notifications.save(new NotificationOutbox(
                saved,
                employee.getEmail(),
                "Centrix vendor assigned: #" + saved.getId(),
                assignmentMessage(saved)));
        return view(saved);
    }

    @Transactional
    public TicketNoteView addNote(long ticketId, String email, String note) {
        ServiceTicket ticket = ticketById(ticketId);
        User author = userByEmail(email);
        ensureAssignedOrAdmin(ticket, author);
        TicketNote saved = notes.saveAndFlush(new TicketNote(
                ticket, author, note.trim(), false, ticket.getStatus(), false, null));
        return noteView(saved);
    }

    @Transactional(readOnly = true)
    public List<TicketNoteView> ticketNotes(long ticketId, String email) {
        ServiceTicket ticket = ticketById(ticketId);
        ensureAssignedOrAdmin(ticket, userByEmail(email));
        return notes.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId).stream().map(this::noteView).toList();
    }

    @Transactional(readOnly = true)
    public List<TicketNoteView> customerConversation(long ticketId, String email) {
        ServiceTicket ticket = ticketById(ticketId);
        ensureRequester(ticket, userByEmail(email));
        return customerVisibleNotes(ticketId);
    }

    @Transactional(readOnly = true)
    public List<TicketNoteView> staffConversation(long ticketId, String email) {
        ServiceTicket ticket = ticketById(ticketId);
        ensureAssignedOrAdmin(ticket, userByEmail(email));
        return customerVisibleNotes(ticketId);
    }

    @Transactional
    public TicketView addCustomerReply(long ticketId, String email, CustomerReplyRequest request) {
        ServiceTicket ticket = ticketById(ticketId);
        User requester = userByEmail(email);
        ensureRequester(ticket, requester);
        if (ticket.getStatus() != TicketStatus.WAITING_FOR_USER_CONFIRMATION) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This ticket is not waiting for a customer response.");
        }

        TicketNote prompt = notes.findById(request.replyToNoteId())
                .filter(note -> note.getTicket().getId().equals(ticketId)
                        && note.isCustomerVisible()
                        && note.isRequiresCustomerResponse())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Choose an update that is asking for your response."));
        if (notes.existsByReplyToNote_Id(prompt.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A response has already been added to this update.");
        }

        ticket.setStatus(TicketStatus.IN_PROGRESS);
        tickets.saveAndFlush(ticket);
        notes.saveAndFlush(new TicketNote(
                ticket,
                requester,
                request.note().trim(),
                true,
                TicketStatus.IN_PROGRESS,
                false,
                prompt));
        return customerView(ticket);
    }

    @Transactional(readOnly = true)
    public Map<TicketStatus, Long> counts() {
        Map<TicketStatus, Long> counts = new EnumMap<>(TicketStatus.class);
        for (TicketStatus status : TicketStatus.values()) {
            counts.put(status, 0L);
        }
        tickets.findAll().forEach(ticket -> counts.compute(ticket.getStatus(), (status, count) -> count + 1));
        return counts;
    }

    @Transactional(readOnly = true)
    public List<UserView> employees() {
        return users.findByRoleInOrderByNameAsc(List.of(UserRole.EMPLOYEE, UserRole.ADMIN, UserRole.SUPER_ADMIN))
                .stream().map(this::userView).toList();
    }

    @Transactional
    public UserView reviewEmployee(long id, boolean approve) {
        User employee = users.findById(id)
                .filter(user -> user.getRole() == UserRole.EMPLOYEE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Employee not found."));
        employee.setAccountStatus(approve ? AccountStatus.APPROVED : AccountStatus.REJECTED);
        return userView(users.save(employee));
    }

    @Transactional
    public UserView changeEmployeeRole(long id, UserRole role) {
        User employee = users.findById(id)
                .filter(user -> user.getRole() == UserRole.EMPLOYEE || user.getRole() == UserRole.ADMIN)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Employee not found."));
        if (role != UserRole.EMPLOYEE && role != UserRole.ADMIN && role != UserRole.SUPER_ADMIN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role must be EMPLOYEE, ADMIN, or SUPER_ADMIN.");
        }
        employee.setRole(role);
        employee.setAccountStatus(AccountStatus.APPROVED);
        return userView(users.save(employee));
    }

    public ServiceTicket ticketById(long id) {
        return tickets.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found."));
    }

    public User userByEmail(String email) {
        return users.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account not found."));
    }

    private User approvedEmployee(long employeeId) {
        return users.findById(employeeId)
                .filter(user -> user.getRole() == UserRole.EMPLOYEE && user.getAccountStatus() == AccountStatus.APPROVED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an approved Centrix employee."));
    }

    private void ensureAssignedOrAdmin(ServiceTicket ticket, User actor) {
        boolean admin = actor.getRole() == UserRole.ADMIN || actor.getRole() == UserRole.SUPER_ADMIN;
        boolean assigned = ticket.getAssignedEmployee() != null
                && ticket.getAssignedEmployee().getId().equals(actor.getId());
        if (!admin && !assigned) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This ticket is not assigned to your account.");
        }
    }

    private void requirePropertyDetails(User user) {
        if (user.getAccountType() == null || user.getPropertyName() == null || user.getPropertyAddress() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Complete your property details before creating a request.");
        }
    }

    private TicketView view(ServiceTicket ticket) {
        return view(ticket, true);
    }

    private TicketView customerView(ServiceTicket ticket) {
        return view(ticket, false);
    }

    private TicketView view(ServiceTicket ticket, boolean includeVendorDetails) {
        User assigned = ticket.getAssignedEmployee();
        CustomerFeedbackView latestFeedback = customerFeedback
                .findFirstByTicketIdOrderByCreatedAtDesc(ticket.getId())
                .map(item -> new CustomerFeedbackView(
                        item.getAction(),
                        item.getRating(),
                        item.getFeedback(),
                        item.getCreatedAt()))
                .orElse(null);
        return new TicketView(
                ticket.getId(),
                ticket.getPropertyName(),
                ticket.getPropertyAddress(),
                ticket.getRequesterName(),
                ticket.getRequesterEmail(),
                ticket.getRequesterPhone(),
                ticket.getServiceName(),
                ticket.getRequestDetails(),
                ticket.getStatus(),
                assigned == null ? null : assigned.getId(),
                assigned == null ? null : assigned.getName(),
                assigned == null ? null : assigned.getEmail(),
                assigned == null ? null : assigned.getPhoneNumber(),
                includeVendorDetails ? ticket.getExternalResourceName() : null,
                includeVendorDetails ? ticket.getExternalResourcePhone() : null,
                includeVendorDetails ? ticket.getExternalResourceCompany() : null,
                includeVendorDetails ? ticket.getExternalResourceAddress() : null,
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                ticket.getCompletedAt(),
                ticket.getCustomerRating(),
                ticket.getCustomerConfirmedAt(),
                latestFeedback,
                ticket.getCustomerMessage());
    }

    private String cleanFeedback(String feedback) {
        return feedback == null || feedback.isBlank() ? null : feedback.trim();
    }

    private String cleanOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private TicketNoteView noteView(TicketNote note) {
        TicketNote parent = note.getReplyToNote();
        return new TicketNoteView(
                note.getId(),
                note.getAuthor().getName(),
                note.getAuthorRole(),
                note.getNote(),
                note.getCreatedAt(),
                note.getStatusAtCreation(),
                note.isRequiresCustomerResponse(),
                parent == null ? null : parent.getId(),
                parent == null ? null : parent.getAuthor().getName());
    }

    private List<TicketNoteView> customerVisibleNotes(long ticketId) {
        return notes.findByTicketIdAndCustomerVisibleTrueOrderByCreatedAtAscIdAsc(ticketId)
                .stream().map(this::noteView).toList();
    }

    private void ensureRequester(ServiceTicket ticket, User actor) {
        if (!ticket.getRequester().getId().equals(actor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only view your own service request conversation.");
        }
    }

    private UserView userView(User user) {
        return new UserView(
                user.getId(), user.getName(), user.getEmail(), user.getPhoneNumber(),
                user.getRole(), user.getAccountStatus(), user.getCreatedAt(), user.getLastLoginAt());
    }

    private String assignmentMessage(ServiceTicket ticket) {
        String message = "Service: " + ticket.getServiceName()
                + "\nProperty: " + ticket.getPropertyName()
                + "\nAddress: " + ticket.getPropertyAddress()
                + "\nRequester: " + ticket.getRequesterName() + " (" + ticket.getRequesterEmail()
                + ", " + ticket.getRequesterPhone() + ")"
                + "\nDetails: " + ticket.getRequestDetails();
        if (ticket.getExternalResourceName() != null) {
            message += "\nExternal vendor: " + ticket.getExternalResourceName()
                    + "\nVendor phone: " + ticket.getExternalResourcePhone()
                    + (ticket.getExternalResourceCompany() == null ? "" : "\nVendor company: " + ticket.getExternalResourceCompany())
                    + (ticket.getExternalResourceAddress() == null ? "" : "\nVendor address: " + ticket.getExternalResourceAddress());
        }
        return message;
    }

    public record CreateTicketRequest(
            @NotBlank @Size(max = 120) String serviceName,
            @NotBlank @Size(max = 5000) String requestDetails,
            @NotBlank @Size(max = 30) String requesterPhone) {
    }

    public record ExternalAssigneeRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 30) String phoneNumber,
            @NotNull Long employeeId,
            @Size(max = 120) String company,
            @Size(max = 500) String address) {
    }

    public record StatusRequest(
            @NotNull TicketStatus status,
            @Size(max = 5000) String customerMessage) {
    }

    public record NoteRequest(@NotBlank @Size(max = 5000) String note) {
    }

    public record CustomerReplyRequest(
            @NotNull Long replyToNoteId,
            @NotBlank @Size(max = 5000) String note) {
    }

    public record CompletionDecisionRequest(
            @NotNull FeedbackAction action,
            @Min(1) @Max(5) Integer rating,
            @Size(max = 5000) String feedback) {
    }

    public record TicketView(
            Long id,
            String propertyName,
            String propertyAddress,
            String requesterName,
            String requesterEmail,
            String requesterPhone,
            String serviceName,
            String requestDetails,
            TicketStatus status,
            Long assignedEmployeeId,
            String assignedName,
            String assignedEmail,
            String assignedPhone,
            String externalResourceName,
            String externalResourcePhone,
            String externalResourceCompany,
            String externalResourceAddress,
            Instant createdAt,
            Instant updatedAt,
            Instant completedAt,
            Integer customerRating,
            Instant customerConfirmedAt,
            CustomerFeedbackView latestCustomerFeedback,
            String customerMessage) {
    }

    public record CustomerFeedbackView(FeedbackAction action, Integer rating, String feedback, Instant createdAt) {
    }
    public record TicketNoteView(
            Long id,
            String authorName,
            UserRole authorRole,
            String note,
            Instant createdAt,
            TicketStatus statusAtCreation,
            boolean requiresCustomerResponse,
            Long replyToNoteId,
            String replyToAuthorName) {
    }

    public record UserView(
            Long id,
            String name,
            String email,
            String phoneNumber,
            UserRole role,
            AccountStatus accountStatus,
            Instant createdAt,
            Instant lastLoginAt) {
    }
}
