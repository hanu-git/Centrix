package com.goodspace.api.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.goodspace.api.attendance.AttendanceRecord;
import com.goodspace.api.attendance.AttendanceRecordRepository;
import com.goodspace.api.notification.NotificationOutboxRepository;
import com.goodspace.api.push.PushDevices;
import com.goodspace.api.ticket.CustomerTicketFeedbackRepository;
import com.goodspace.api.ticket.ServiceTicketRepository;
import com.goodspace.api.ticket.TicketNoteRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class AccountDeletionServiceTest {
    private static final String EMAIL = "sam@example.com";
    private static final String PASSWORD = "correct-password";

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final UserRepository users = mock(UserRepository.class);
    private final ServiceTicketRepository tickets = mock(ServiceTicketRepository.class);
    private final TicketNoteRepository notes = mock(TicketNoteRepository.class);
    private final CustomerTicketFeedbackRepository feedback = mock(CustomerTicketFeedbackRepository.class);
    private final NotificationOutboxRepository notifications = mock(NotificationOutboxRepository.class);
    private final PushDevices pushDevices = mock(PushDevices.class);
    private final AttendanceRecordRepository attendance = mock(AttendanceRecordRepository.class);
    private final PaymentProofEraser paymentProofs = mock(PaymentProofEraser.class);
    private final AccountDeletionService service = new AccountDeletionService(
            users, tickets, notes, feedback, notifications, pushDevices, attendance, paymentProofs, encoder);
    private User user;

    @BeforeEach
    void setUp() {
        user = new User("Sam", EMAIL, encoder.encode(PASSWORD),
                AccountType.RESIDENTIAL_COMMUNITY, "Cedar Grove", "123 Main Street");
        ReflectionTestUtils.setField(user, "id", 7L);
        ReflectionTestUtils.setField(user, "phoneNumber", "5550100");
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    @Test
    void erasesTheAccountAndEverythingLinkedToIt() {
        service.delete(EMAIL, PASSWORD);

        assertThat(user.getName()).isEqualTo("Deleted user");
        assertThat(user.getEmail()).isEqualTo("deleted-7@deleted.invalid");
        assertThat(encoder.matches(PASSWORD, user.getPasswordHash())).isFalse();
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.REJECTED);
        assertThat(user).extracting(User::getPhoneNumber, User::getPropertyName, User::getPropertyAddress,
                User::getAccountType, User::getLastLoginAt).containsOnlyNulls();
        verify(tickets).eraseRequester(7L);
        verify(tickets).unassignUnfinished(7L);
        verify(notes).deleteForRequester(7L);
        verify(feedback).eraseTextBy(7L);
        verify(notifications).deleteForUser(7L, EMAIL);
        verify(pushDevices).removeAll(7L);
        verify(paymentProofs).erase(7L);
    }

    @Test
    void aWrongPasswordChangesNothing() {
        assertThatThrownBy(() -> service.delete(EMAIL, "wrong-password"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Password is incorrect");

        assertThat(user.getEmail()).isEqualTo(EMAIL);
        verifyNoInteractions(tickets, notes, feedback, notifications, paymentProofs);
    }

    @Test
    void theLastSuperAdminCannotLeave() {
        user.setRole(UserRole.SUPER_ADMIN);
        when(users.countByRoleAndAccountStatus(UserRole.SUPER_ADMIN, AccountStatus.APPROVED)).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(EMAIL, PASSWORD))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("only super admin");
        assertThat(user.getEmail()).isEqualTo(EMAIL);
    }

    @Test
    void anEmployeeIsClockedOutAndLeavesTheStaffList() {
        user.setRole(UserRole.EMPLOYEE);
        AttendanceRecord open = new AttendanceRecord(user);
        when(attendance.findFirstByEmployeeIdAndClockOutAtIsNullOrderByClockInAtDesc(7L)).thenReturn(Optional.of(open));

        service.delete(EMAIL, PASSWORD);

        assertThat(open.getClockOutAt()).isNotNull();
        verify(notifications).deleteContaining("Sam from Centrix is now looking after your request.");
        assertThat(user.getRole()).isEqualTo(UserRole.CUSTOMER);
    }
}
