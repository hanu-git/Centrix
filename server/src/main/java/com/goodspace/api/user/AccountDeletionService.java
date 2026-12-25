package com.goodspace.api.user;

import com.goodspace.api.attendance.AttendanceRecord;
import com.goodspace.api.attendance.AttendanceRecordRepository;
import com.goodspace.api.notification.NotificationOutboxRepository;
import com.goodspace.api.push.PushDevices;
import com.goodspace.api.ticket.CustomerTicketFeedbackRepository;
import com.goodspace.api.ticket.ServiceTicketRepository;
import com.goodspace.api.ticket.TicketNoteRepository;
import com.goodspace.api.ticket.TicketNotifications;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Deletes an account at its owner's request. Personal details and everything written on the person's own tickets are
 * erased. An anonymous record of each ticket stays: service, dates, status, rating and who was assigned.
 */
@Service
public class AccountDeletionService {
    private final UserRepository users;
    private final ServiceTicketRepository tickets;
    private final TicketNoteRepository notes;
    private final CustomerTicketFeedbackRepository feedback;
    private final NotificationOutboxRepository notifications;
    private final PushDevices pushDevices;
    private final AttendanceRecordRepository attendance;
    private final PaymentProofEraser paymentProofs;
    private final PasswordEncoder passwordEncoder;

    public AccountDeletionService(
            UserRepository users,
            ServiceTicketRepository tickets,
            TicketNoteRepository notes,
            CustomerTicketFeedbackRepository feedback,
            NotificationOutboxRepository notifications,
            PushDevices pushDevices,
            AttendanceRecordRepository attendance,
            PaymentProofEraser paymentProofs,
            PasswordEncoder passwordEncoder) {
        this.users = users;
        this.tickets = tickets;
        this.notes = notes;
        this.feedback = feedback;
        this.notifications = notifications;
        this.pushDevices = pushDevices;
        this.attendance = attendance;
        this.paymentProofs = paymentProofs;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void delete(String email, String password) {
        User user = users.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found."));
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is incorrect.");
        }
        if (user.getRole() == UserRole.SUPER_ADMIN
                && users.countByRoleAndAccountStatus(UserRole.SUPER_ADMIN, AccountStatus.APPROVED) <= 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "You are the only super admin. Make someone else a super admin first.");
        }
        Long userId = user.getId();
        // Staff may also have tickets of their own from before they joined, so every step runs for every role.
        notes.deleteForRequester(userId);
        feedback.eraseTextBy(userId);
        notifications.deleteForUser(userId, email);
        if (user.getRole() != UserRole.CUSTOMER) {
            notifications.deleteContaining(TicketNotifications.introduction(user.getName()));
        }
        pushDevices.removeAll(userId);
        tickets.eraseRequester(userId);
        tickets.unassignUnfinished(userId);
        paymentProofs.erase(userId);
        attendance.findFirstByEmployeeIdAndClockOutAtIsNullOrderByClockInAtDesc(userId)
                .ifPresent(AttendanceRecord::clockOut);
        user.erasePersonalDetails(passwordEncoder.encode(UUID.randomUUID().toString()));
    }
}
