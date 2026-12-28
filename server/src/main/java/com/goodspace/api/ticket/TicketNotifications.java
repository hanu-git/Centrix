package com.goodspace.api.ticket;

import com.goodspace.api.notification.MailSettings;
import com.goodspace.api.notification.NotificationOutbox;
import com.goodspace.api.notification.NotificationOutboxRepository;
import com.goodspace.api.push.PushMessage;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRepository;
import com.goodspace.api.user.UserRole;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Decides who is emailed, and notified in the phone app, about each ticket event. The emails are only added to the
 * outbox here, in the caller's transaction, and push notifications wait for its commit, so an event that is rolled
 * back sends nothing.
 *
 * <p>Customers are never told about vendors or private staff notes, matching what the app shows them.
 */
@Component
public class TicketNotifications {
    private final NotificationOutboxRepository outbox;
    private final MailSettings settings;
    private final UserRepository users;
    private final ApplicationEventPublisher events;

    TicketNotifications(
            NotificationOutboxRepository outbox,
            MailSettings settings,
            UserRepository users,
            ApplicationEventPublisher events) {
        this.outbox = outbox;
        this.settings = settings;
        this.users = users;
        this.events = events;
    }

    void opened(ServiceTicket ticket) {
        // No push: the customer has just sent it from the app.
        emailCustomer(ticket, "Centrix request received", "We have received your request and will assign someone to it."
                + "\n\nYour request: " + ticket.getRequestDetails());
        toSupport(ticket, "New Centrix ticket", staffDetails(ticket));
    }

    void assigned(ServiceTicket ticket, boolean vendor, boolean employeeChanged) {
        toStaff(ticket, vendor ? "Centrix vendor assigned" : "Centrix ticket assigned", staffDetails(ticket));
        if (employeeChanged) {
            toCustomer(ticket, "Centrix request assigned",
                    introduction(ticket.getAssignedEmployee().getName()));
        }
    }

    /** The sentence that names an employee to a customer. Deleting the employee's account removes emails with it. */
    public static String introduction(String employeeName) {
        return employeeName + " from Centrix is now looking after your request.";
    }

    /** Tells the customer, and the other admins' phones, so that every admin page shows the change. */
    void statusChangedByStaff(ServiceTicket ticket, User changedBy) {
        pushToAdmins(ticket, switch (ticket.getStatus()) {
            case OPEN -> "Centrix ticket reopened";
            case IN_PROGRESS -> "Centrix ticket in progress";
            case WAITING_FOR_USER_CONFIRMATION -> "Centrix ticket waiting for customer";
            case COMPLETED -> "Centrix ticket completed";
            case REJECTED -> "Centrix ticket rejected";
            case CANCELED -> "Centrix ticket canceled";
        }, changedBy);
        switch (ticket.getStatus()) {
            case OPEN -> { }
            case IN_PROGRESS -> toCustomer(ticket, "Centrix request in progress", "Work on your request is in progress.");
            case WAITING_FOR_USER_CONFIRMATION -> toCustomer(ticket, "Centrix needs your response",
                    "There is an update on your request:\n\n" + ticket.getCustomerMessage()
                            + "\n\nPlease sign in to Centrix to respond.");
            case COMPLETED -> toCustomer(ticket, "Centrix request completed",
                    "Your request has been marked as completed. Please sign in to Centrix to confirm and rate the work, "
                            + "or to reopen the request if something still needs attention.");
            case REJECTED -> toCustomer(ticket, "Centrix request declined",
                    "Centrix is not able to take on this request.");
            case CANCELED -> toCustomer(ticket, "Centrix request canceled", "Your request has been canceled by Centrix.");
        }
    }

    void customerReplied(ServiceTicket ticket, String reply) {
        fromCustomer(ticket, "Centrix customer replied", "The customer replied:\n\n" + reply);
    }

    void customerConfirmed(ServiceTicket ticket, String feedback) {
        fromCustomer(ticket, "Centrix ticket confirmed", "The customer confirmed the work and rated it "
                + ticket.getCustomerRating() + " out of 5." + (feedback == null ? "" : "\n\nFeedback: " + feedback));
    }

    void customerReopened(ServiceTicket ticket, String feedback) {
        fromCustomer(ticket, "Centrix ticket reopened", "The customer reopened this ticket:\n\n" + feedback);
    }

    void customerCanceled(ServiceTicket ticket) {
        fromCustomer(ticket, "Centrix ticket canceled", "The customer canceled this ticket. No more work is needed.");
    }

    /** Each of these changes the ticket's status, so admins' phones hear about it as well as the assigned employee. */
    private void fromCustomer(ServiceTicket ticket, String subject, String message) {
        toStaff(ticket, subject, message);
        if (hasActiveEmployee(ticket)) {
            // Otherwise toStaff has already told the admins.
            pushToAdmins(ticket, subject, null);
        }
    }

    private static boolean hasActiveEmployee(ServiceTicket ticket) {
        return ticket.getAssignedEmployee() != null && !ticket.getAssignedEmployee().isDeleted();
    }

    private void toCustomer(ServiceTicket ticket, String subject, String message) {
        if (ticket.getRequester().isDeleted()) {
            return;
        }
        emailCustomer(ticket, subject, message);
        push(ticket, List.of(ticket.getRequester()), subject);
    }

    private void emailCustomer(ServiceTicket ticket, String subject, String message) {
        String body = "Hello " + ticket.getRequesterName() + ",\n\n" + message
                + "\n\nService: " + ticket.getServiceName()
                + "\nProperty: " + ticket.getPropertyName();
        if (settings.hasSupportAddress()) {
            body += "\n\nQuestions? Write to " + settings.supportAddress() + ".";
        }
        // The account address, because the one copied to the ticket does not follow later changes.
        add(ticket, ticket.getRequester().getEmail(), subject, body);
    }

    /** Tells the assigned employee, or support when nobody is assigned or that account was deleted. */
    private void toStaff(ServiceTicket ticket, String subject, String message) {
        if (!hasActiveEmployee(ticket)) {
            toSupport(ticket, subject, message);
        } else {
            User employee = ticket.getAssignedEmployee();
            add(ticket, employee.getEmail(), subject, message);
            push(ticket, List.of(employee), subject);
        }
    }

    /** Emails the support inbox and notifies every admin's phone. */
    private void toSupport(ServiceTicket ticket, String subject, String message) {
        if (settings.hasSupportAddress()) {
            add(ticket, settings.supportAddress(), subject, message);
        }
        pushToAdmins(ticket, subject, null);
    }

    /** Notifies admins' phones, except the admin who made the change. Admins get no extra email for this. */
    private void pushToAdmins(ServiceTicket ticket, String title, User except) {
        List<User> admins = users.findByRoleInAndAccountStatus(
                        List.of(UserRole.ADMIN, UserRole.SUPER_ADMIN), AccountStatus.APPROVED).stream()
                .filter(admin -> except == null || !admin.getId().equals(except.getId()))
                .toList();
        if (!admins.isEmpty()) {
            push(ticket, admins, title);
        }
    }

    private void add(ServiceTicket ticket, String recipient, String subject, String body) {
        outbox.save(new NotificationOutbox(ticket, recipient, subject + ": #" + ticket.getId(), body));
    }

    private void push(ServiceTicket ticket, List<User> recipients, String title) {
        events.publishEvent(new PushMessage(recipients.stream().map(User::getId).toList(), ticket.getId(), title,
                "Ticket #" + ticket.getId() + ": " + ticket.getServiceName()));
    }

    private String staffDetails(ServiceTicket ticket) {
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
}
