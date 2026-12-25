package com.goodspace.api.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.goodspace.api.notification.MailSettings;
import com.goodspace.api.notification.NotificationOutbox;
import com.goodspace.api.notification.NotificationOutboxRepository;
import com.goodspace.api.push.PushMessage;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.AccountType;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRepository;
import com.goodspace.api.user.UserRole;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Drives TicketService the way the controllers do and checks who is emailed about each event. */
class TicketNotificationsTest {
    private static final String CUSTOMER = "customer@centrix.test";
    private static final String EMPLOYEE = "employee@centrix.test";
    private static final String SUPPORT = "support@centrix.test";
    private static final String ADMIN = "admin@centrix.test";

    private final List<NotificationOutbox> sent = new ArrayList<>();
    private final List<PushMessage> pushed = new ArrayList<>();
    private final TicketNoteRepository notes = mock(TicketNoteRepository.class);
    private final ServiceTicketRepository tickets = mock(ServiceTicketRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final User customer = withId(1, new User(
            "Customer", CUSTOMER, "x", AccountType.CORPORATE, "Tower", "1 Main St"));
    private final User employee = withId(2, User.employee("Asha", EMPLOYEE, "x", "5550100"));
    private final User admin = withId(3, new User("Admin", ADMIN, "x", null, null, null));
    private TicketService service;

    @BeforeEach
    void setUp() {
        employee.setAccountStatus(AccountStatus.APPROVED);
        admin.setRole(UserRole.ADMIN);
        for (User user : List.of(customer, employee, admin)) {
            when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
            when(users.findById(user.getId())).thenReturn(Optional.of(user));
        }
        when(tickets.saveAndFlush(any())).thenAnswer(call -> stored(call.getArgument(0)));
        when(tickets.save(any())).thenAnswer(call -> stored(call.getArgument(0)));
        service = service(SUPPORT);
    }

    @Test
    void openingATicketEmailsTheCustomerAndSupport() {
        open();
        assertEmails(CUSTOMER + " Centrix request received: #7", SUPPORT + " New Centrix ticket: #7");
        assertTrue(body(0).contains("Questions? Write to " + SUPPORT));
        assertTrue(body(1).contains("Lift stuck"));
    }

    @Test
    void phonesGetShortUpdatesWithoutPersonalDetails() {
        when(users.findByRoleInAndAccountStatus(any(), any())).thenReturn(List.of(admin));
        open();
        service.assignEmployee(7, 2);
        staffSet(TicketStatus.WAITING_FOR_USER_CONFIRMATION, "Is 5 pm fine?");
        assertEquals(List.of(
                new PushMessage(List.of(3L), 7, "New Centrix ticket", "Ticket #7: Lifts"),
                new PushMessage(List.of(2L), 7, "Centrix ticket assigned", "Ticket #7: Lifts"),
                new PushMessage(List.of(1L), 7, "Centrix request assigned", "Ticket #7: Lifts"),
                new PushMessage(List.of(1L), 7, "Centrix needs your response", "Ticket #7: Lifts")), pushed);
    }

    @Test
    void deletedAccountsAreNotEmailed() {
        openAndAssign();
        sent.clear();
        employee.erasePersonalDetails("x");
        staffSet(TicketStatus.COMPLETED, null);
        decide(FeedbackAction.REOPENED, null, "Broke again");
        assertEmails(CUSTOMER + " Centrix request completed: #7", SUPPORT + " Centrix ticket reopened: #7");

        sent.clear();
        customer.erasePersonalDetails("x");
        staffSet(TicketStatus.CANCELED, null);
        assertEmails();
    }

    @Test
    void assigningEmailsTheEmployeeAndTellsTheCustomerOnlyOnce() {
        open();
        sent.clear();
        service.assignEmployee(7, 2);
        assertEmails(EMPLOYEE + " Centrix ticket assigned: #7", CUSTOMER + " Centrix request assigned: #7");
        assertTrue(body(1).contains("Asha from Centrix"));

        sent.clear();
        service.assignExternal(7, new TicketService.ExternalAssigneeRequest("Lift Co", "5550102", 2L, null, null));
        assertEmails(EMPLOYEE + " Centrix vendor assigned: #7");
        assertTrue(body(0).contains("Lift Co"));
    }

    @Test
    void customerEmailsDoNotMentionTheVendor() {
        open();
        service.assignExternal(7, new TicketService.ExternalAssigneeRequest("Lift Co", "5550102", 2L, null, null));
        staffSet(TicketStatus.COMPLETED, null);
        sent.stream().filter(email -> email.getRecipientEmail().equals(CUSTOMER))
                .forEach(email -> assertFalse(email.getBody().contains("Lift Co")));
    }

    @Test
    void staffStatusChangesEmailTheCustomer() {
        open();
        sent.clear();
        staffSet(TicketStatus.IN_PROGRESS, null);
        staffSet(TicketStatus.IN_PROGRESS, null);
        staffSet(TicketStatus.WAITING_FOR_USER_CONFIRMATION, "Is 5 pm fine?");
        staffSet(TicketStatus.COMPLETED, null);
        staffSet(TicketStatus.OPEN, null);
        staffSet(TicketStatus.REJECTED, null);
        staffSet(TicketStatus.CANCELED, null);
        assertEmails(
                CUSTOMER + " Centrix request in progress: #7",
                CUSTOMER + " Centrix needs your response: #7",
                CUSTOMER + " Centrix request completed: #7",
                CUSTOMER + " Centrix request declined: #7",
                CUSTOMER + " Centrix request canceled: #7");
        assertTrue(body(1).contains("Is 5 pm fine?"));
    }

    @Test
    void customerActionsEmailTheAssignedEmployee() {
        openAndAssign();
        staffSet(TicketStatus.WAITING_FOR_USER_CONFIRMATION, "Is 5 pm fine?");
        sent.clear();
        TicketNote prompt = mock(TicketNote.class);
        ServiceTicket ticket = tickets.findById(7L).orElseThrow();
        when(prompt.getId()).thenReturn(9L);
        when(prompt.getTicket()).thenReturn(ticket);
        when(prompt.isCustomerVisible()).thenReturn(true);
        when(prompt.isRequiresCustomerResponse()).thenReturn(true);
        when(notes.findById(9L)).thenReturn(Optional.of(prompt));
        service.addCustomerReply(7, CUSTOMER, new TicketService.CustomerReplyRequest(9L, "Yes, thanks"));
        assertEmails(EMPLOYEE + " Centrix customer replied: #7");
        assertTrue(body(0).contains("Yes, thanks"));

        staffSet(TicketStatus.COMPLETED, null);
        sent.clear();
        decide(FeedbackAction.REOPENED, null, "Still noisy");
        assertEmails(EMPLOYEE + " Centrix ticket reopened: #7");
        assertTrue(body(0).contains("Still noisy"));

        staffSet(TicketStatus.COMPLETED, null);
        sent.clear();
        decide(FeedbackAction.CONFIRMED, 4, null);
        assertEmails(EMPLOYEE + " Centrix ticket confirmed: #7");
        assertTrue(body(0).contains("4 out of 5"));
    }

    @Test
    void cancelingEmailsTheEmployeeOrSupportWhenNobodyIsAssigned() {
        openAndAssign();
        sent.clear();
        service.updateCustomerStatus(7, CUSTOMER, TicketStatus.CANCELED);
        assertEmails(EMPLOYEE + " Centrix ticket canceled: #7");

        open();
        sent.clear();
        service.updateCustomerStatus(7, CUSTOMER, TicketStatus.CANCELED);
        assertEmails(SUPPORT + " Centrix ticket canceled: #7");
    }

    @Test
    void privateNotesEmailNobody() {
        openAndAssign();
        sent.clear();
        when(notes.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        service.addNote(7, EMPLOYEE, "Gate code is 1234");
        assertEmails();
    }

    @Test
    void supportAlertsAreSkippedWithoutASupportAddress() {
        service = service("");
        open();
        assertEmails(CUSTOMER + " Centrix request received: #7");
        assertFalse(body(0).contains("Questions?"));
    }

    private void open() {
        service.create(CUSTOMER, new TicketService.CreateTicketRequest("Lifts", "Lift stuck", "5550101"));
    }

    private void openAndAssign() {
        open();
        service.assignEmployee(7, 2);
    }

    private void staffSet(TicketStatus status, String message) {
        service.updateStatus(7, ADMIN, new TicketService.StatusRequest(status, message));
    }

    private void decide(FeedbackAction action, Integer rating, String feedback) {
        service.submitCompletionDecision(
                7, CUSTOMER, new TicketService.CompletionDecisionRequest(action, rating, feedback));
    }

    private void assertEmails(String... expected) {
        assertEquals(List.of(expected),
                sent.stream().map(email -> email.getRecipientEmail() + " " + email.getSubject()).toList());
    }

    private String body(int index) {
        return sent.get(index).getBody();
    }

    private TicketService service(String supportAddress) {
        NotificationOutboxRepository outbox = mock(NotificationOutboxRepository.class);
        when(outbox.save(any())).thenAnswer(call -> {
            sent.add(call.getArgument(0));
            return call.getArgument(0);
        });
        CustomerTicketFeedbackRepository feedback = mock(CustomerTicketFeedbackRepository.class);
        when(feedback.findFirstByTicketIdOrderByCreatedAtDesc(anyLong())).thenReturn(Optional.empty());
        MailSettings settings = new MailSettings("", 587, "", "", "", supportAddress,
                MailSettings.Security.STARTTLS, 5, Duration.ofHours(24));
        return new TicketService(tickets, notes, feedback, users, new TicketNotifications(outbox, settings, users, event -> pushed.add((PushMessage) event)));
    }

    private ServiceTicket stored(ServiceTicket ticket) {
        ReflectionTestUtils.setField(ticket, "id", 7L);
        when(tickets.findById(7L)).thenReturn(Optional.of(ticket));
        return ticket;
    }

    private static User withId(long id, User user) {
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
