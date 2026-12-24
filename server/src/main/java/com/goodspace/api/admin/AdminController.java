package com.goodspace.api.admin;

import com.goodspace.api.attendance.AttendanceService;
import com.goodspace.api.notification.DeliveryStatus;
import com.goodspace.api.notification.NotificationOutboxRepository;
import com.goodspace.api.ticket.TicketService;
import com.goodspace.api.ticket.TicketStatus;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.goodspace.api.user.UserRepository;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final TicketService tickets;
    private final AttendanceService attendance;
    private final UserRepository users;
    private final NotificationOutboxRepository notifications;
    private final PasswordEncoder passwordEncoder;

    public AdminController(
            TicketService tickets,
            AttendanceService attendance,
            UserRepository users,
            NotificationOutboxRepository notifications,
            PasswordEncoder passwordEncoder) {
        this.tickets = tickets;
        this.attendance = attendance;
        this.users = users;
        this.notifications = notifications;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard() {
        List<TicketService.TicketView> allTickets = tickets.allTickets();
        Map<TicketStatus, Long> counts = new EnumMap<>(TicketStatus.class);
        for (TicketStatus status : TicketStatus.values()) {
            counts.put(status, 0L);
        }
        allTickets.forEach(ticket -> counts.compute(ticket.status(), (status, count) -> count + 1));
        long pendingEmployees = users.findByRoleAndAccountStatusOrderByCreatedAtDesc(
                UserRole.EMPLOYEE, AccountStatus.PENDING).size();
        return new Dashboard(allTickets.size(), counts, pendingEmployees);
    }

    @GetMapping("/tickets")
    public List<TicketService.TicketView> tickets() {
        return tickets.allTickets();
    }

    @GetMapping("/employees")
    public List<TicketService.UserView> employees() {
        return tickets.employees();
    }

    @PostMapping("/employees/{id}/approve")
    public TicketService.UserView approveEmployee(@PathVariable long id) {
        return tickets.reviewEmployee(id, true);
    }

    @PostMapping("/employees/{id}/reject")
    public TicketService.UserView rejectEmployee(@PathVariable long id) {
        return tickets.reviewEmployee(id, false);
    }

    @PutMapping("/employees/{id}/role")
    public TicketService.UserView updateEmployeeRole(
            Principal principal,
            @PathVariable long id,
            @Valid @RequestBody RoleRequest request) {
        if (users.findById(id).filter(user -> user.getEmail().equals(principal.getName())).isPresent()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot change your own administrator role.");
        }
        return tickets.changeEmployeeRole(id, request.role());
    }

    @PostMapping("/tickets/{id}/assign")
    public TicketService.TicketView assignEmployee(
            @PathVariable long id,
            @Valid @RequestBody EmployeeAssignmentRequest request) {
        if (request.employeeId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An employee ID is required.");
        }
        return tickets.assignEmployee(id, request.employeeId());
    }

    @PostMapping("/tickets/{id}/external-assignee")
    public TicketService.TicketView assignExternal(
            @PathVariable long id,
            @Valid @RequestBody TicketService.ExternalAssigneeRequest request) {
        return tickets.assignExternal(id, request);
    }

    @PatchMapping("/tickets/{id}/status")
    public TicketService.TicketView updateTicketStatus(
            Principal principal,
            @PathVariable long id,
            @Valid @RequestBody TicketService.StatusRequest request) {
        return tickets.updateStatus(id, principal.getName(), request);
    }

    @GetMapping("/tickets/{id}/conversation")
    public List<TicketService.TicketNoteView> ticketConversation(Principal principal, @PathVariable long id) {
        return tickets.staffConversation(id, principal.getName());
    }

    @GetMapping("/tickets/{id}/notes")
    public List<TicketService.TicketNoteView> ticketNotes(Principal principal, @PathVariable long id) {
        return tickets.ticketNotes(id, principal.getName());
    }

    @PostMapping("/tickets/{id}/notes")
    public TicketService.TicketNoteView addTicketNote(
            Principal principal,
            @PathVariable long id,
            @Valid @RequestBody TicketService.NoteRequest request) {
        return tickets.addNote(id, principal.getName(), request.note());
    }

    @GetMapping("/attendance")
    public List<AttendanceService.AttendanceSummary> attendance() {
        return attendance.teamSummary();
    }

    @GetMapping("/notifications")
    public List<NotificationView> notifications() {
        return notifications.findAllByOrderByCreatedAtDesc().stream()
                .map(item -> new NotificationView(
                        item.getId(),
                        item.getTicket().getId(),
                        item.getRecipientEmail(),
                        item.getSubject(),
                        item.getBody(),
                        item.getCreatedAt(),
                        item.getDeliveryStatus(),
                        item.getAttemptCount(),
                        item.getSentAt(),
                        item.getLastError()))
                .toList();
    }

    @PostMapping("/employees")
    public TicketService.UserView createEmployee(@Valid @RequestBody CreateEmployeeRequest request) {
        String email = request.email().trim().toLowerCase(java.util.Locale.ROOT);
        if (users.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }
        var employee = com.goodspace.api.user.User.employee(
                request.name().trim(), email, passwordEncoder.encode(request.password()), request.phoneNumber().trim());
        employee.setAccountStatus(AccountStatus.APPROVED);
        var saved = users.saveAndFlush(employee);
        return new TicketService.UserView(
                saved.getId(), saved.getName(), saved.getEmail(), saved.getPhoneNumber(),
                saved.getRole(), saved.getAccountStatus(), saved.getCreatedAt(), saved.getLastLoginAt());
    }

    public record Dashboard(long totalTickets, Map<TicketStatus, Long> ticketCounts, long pendingEmployeeApprovals) {
    }

    public record EmployeeAssignmentRequest(@NotNull Long employeeId) {
    }

    public record RoleRequest(@NotNull UserRole role) {
    }

    public record CreateEmployeeRequest(
            @NotBlank @Size(max = 80) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 30) String phoneNumber) {
    }

    public record NotificationView(
            Long id,
            Long ticketId,
            String recipientEmail,
            String subject,
            String body,
            Instant createdAt,
            DeliveryStatus deliveryStatus,
            int attemptCount,
            Instant sentAt,
            String lastError) {
    }
}
