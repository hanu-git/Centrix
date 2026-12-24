package com.goodspace.api.ticket;

import com.goodspace.api.notification.MailSettings;
import com.goodspace.api.notification.NotificationOutbox;
import com.goodspace.api.notification.NotificationOutboxRepository;
import com.goodspace.api.user.User;
import org.springframework.stereotype.Component;

/**
 * Decides who is emailed about each ticket event. The emails are only added to the outbox here, in the caller's
 * transaction, so an event that is rolled back sends nothing.
 *
 * <p>Customers are never told about vendors or private staff notes, matching what the app shows them.
 */
@Component
public class TicketNotifications {
    private final NotificationOutboxRepository outbox;
    private final MailSettings settings;

    TicketNotifications(NotificationOutboxRepository outbox, MailSettings settings) {
        this.outbox = outbox;
        this.settings = settings;
    }

    void opened(ServiceTicket ticket) {
        toCustomer(ticket, "Centrix request received", "We have received your request and will assign someone to it."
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

    void statusChangedByStaff(ServiceTicket ticket) {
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
        toStaff(ticket, "Centrix customer replied", "The customer replied:\n\n" + reply);
    }

    void customerConfirmed(ServiceTicket ticket, String feedback) {
        toStaff(ticket, "Centrix ticket confirmed", "The customer confirmed the work and rated it "
                + ticket.getCustomerRating() + " out of 5." + (feedback == null ? "" : "\n\nFeedback: " + feedback));
    }

    void customerReopened(ServiceTicket ticket, String feedback) {
        toStaff(ticket, "Centrix ticket reopened", "The customer reopened this ticket:\n\n" + feedback);
    }

    void customerCanceled(ServiceTicket ticket) {
        toStaff(ticket, "Centrix ticket canceled", "The customer canceled this ticket. No more work is needed.");
    }

    private void toCustomer(ServiceTicket ticket, String subject, String message) {
        if (ticket.getRequester().isDeleted()) {
            return;
        }
        String body = "Hello " + ticket.getRequesterName() + ",\n\n" + message
                + "\n\nService: " + ticket.getServiceName()
                + "\nProperty: " + ticket.getPropertyName();
        if (settings.hasSupportAddress()) {
            body += "\n\nQuestions? Write to " + settings.supportAddress() + ".";
        }
        // The account address, because the one copied to the ticket does not follow later changes.
        add(ticket, ticket.getRequester().getEmail(), subject, body);
    }

    /** Emails the assigned employee, or the support inbox when nobody is assigned or that account was deleted. */
    private void toStaff(ServiceTicket ticket, String subject, String message) {
        User employee = ticket.getAssignedEmployee();
        if (employee == null || employee.isDeleted()) {
            toSupport(ticket, subject, message);
        } else {
            add(ticket, employee.getEmail(), subject, message);
        }
    }

    private void toSupport(ServiceTicket ticket, String subject, String message) {
        if (settings.hasSupportAddress()) {
            add(ticket, settings.supportAddress(), subject, message);
        }
    }

    private void add(ServiceTicket ticket, String recipient, String subject, String body) {
        outbox.save(new NotificationOutbox(ticket, recipient, subject + ": #" + ticket.getId(), body));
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
