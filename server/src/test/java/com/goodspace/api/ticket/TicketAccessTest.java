package com.goodspace.api.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.goodspace.api.support.ApiIntegrationTest;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRole;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class TicketAccessTest extends ApiIntegrationTest {
    private static final String PRIVATE_NOTE = "Private: customer is behind on payments";
    private static final String CUSTOMER_UPDATE = "Please confirm the pump is working";

    @Autowired
    private ServiceTicketRepository tickets;
    @Autowired
    private TicketNoteRepository notes;

    private User assignedEmployee;
    private RequestPostProcessor owner;
    private RequestPostProcessor otherCustomer;
    private RequestPostProcessor assigned;
    private RequestPostProcessor otherEmployee;
    private RequestPostProcessor admin;
    /** Belongs to {@link #owner} and is assigned to {@link #assigned}. */
    private long ticketId;

    @BeforeEach
    void createAssignedTicket() throws Exception {
        assignedEmployee = employee();
        owner = signIn(customer());
        otherCustomer = signIn(customer());
        assigned = signIn(assignedEmployee);
        otherEmployee = signIn(employee());
        admin = signIn(admin());
        ticketId = createTicket(owner);
        assign(ticketId, assignedEmployee);
    }

    @Test
    void customerSeesOnlyTheirOwnTickets() throws Exception {
        long othersTicket = createTicket(otherCustomer);

        assertThat(ticketIds(owner, "/api/tickets/mine")).containsExactly(ticketId);
        assertThat(ticketIds(otherCustomer, "/api/tickets/mine")).containsExactly(othersTicket);
    }

    @Test
    void employeeSeesOnlyTicketsAssignedToThem() throws Exception {
        createTicket(owner); // Unassigned, so no employee should see it.

        assertThat(ticketIds(assigned, "/api/employee/tickets")).containsExactly(ticketId);
        assertThat(ticketIds(otherEmployee, "/api/employee/tickets")).isEmpty();
    }

    @Test
    void adminSeesAndCanOpenEveryTicket() throws Exception {
        long unassigned = createTicket(otherCustomer);

        for (RequestPostProcessor session : List.of(admin, signIn(superAdmin()))) {
            assertThat(ticketIds(session, "/api/admin/tickets")).contains(ticketId, unassigned);
            for (long id : List.of(ticketId, unassigned)) {
                call(session, GET, "/api/admin/tickets/" + id + "/conversation").andExpect(status().isOk());
                call(session, GET, "/api/admin/tickets/" + id + "/notes").andExpect(status().isOk());
            }
        }
    }

    @Test
    void customerCannotOpenOrChangeSomeoneElsesTicket() throws Exception {
        long promptId = requestConfirmation(ticketId, assigned);
        String ticket = "/api/tickets/" + ticketId;

        call(otherCustomer, GET, ticket + "/conversation").andExpect(status().isForbidden());
        call(otherCustomer, POST, ticket + "/conversation", Map.of("replyToNoteId", promptId, "note", "Hi"))
                .andExpect(status().isForbidden());
        call(otherCustomer, PATCH, ticket + "/status", Map.of("status", "CANCELED"))
                .andExpect(status().isForbidden());
        call(otherCustomer, POST, ticket + "/completion", Map.of("action", "CONFIRMED", "rating", 1))
                .andExpect(status().isForbidden());

        assertThat(statusOf(ticketId)).isEqualTo(TicketStatus.WAITING_FOR_USER_CONFIRMATION);
        assertThat(notes.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId)).hasSize(1);

        // The same requests succeed for the owner, so the refusals above are about ownership.
        call(owner, GET, ticket + "/conversation").andExpect(status().isOk());
        call(owner, POST, ticket + "/conversation", Map.of("replyToNoteId", promptId, "note", "Hi"))
                .andExpect(status().isOk());
        requestConfirmation(ticketId, assigned);
        call(owner, POST, ticket + "/completion", Map.of("action", "CONFIRMED", "rating", 5))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerRating").value(5));
    }

    @Test
    void customerCannotReplyToAnUpdateFromSomeoneElsesTicket() throws Exception {
        long foreignPrompt = requestConfirmation(ticketId, assigned);
        long othersTicket = createTicket(otherCustomer);
        requestConfirmation(othersTicket, admin);

        call(otherCustomer, POST, "/api/tickets/" + othersTicket + "/conversation",
                Map.of("replyToNoteId", foreignPrompt, "note", "Hi"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void employeeCannotOpenOrChangeATicketAssignedToSomeoneElse() throws Exception {
        assertStaffAccess(otherEmployee, 403);

        assertThat(statusOf(ticketId)).isEqualTo(TicketStatus.OPEN);
        assertThat(notes.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId)).isEmpty();

        assertStaffAccess(assigned, 200);
    }

    @Test
    void reassigningATicketMovesAccessToTheNewEmployee() throws Exception {
        User replacement = employee();
        assign(ticketId, replacement);

        assertStaffAccess(assigned, 403);
        assertThat(ticketIds(assigned, "/api/employee/tickets")).isEmpty();
        assertStaffAccess(signIn(replacement), 200);
    }

    @Test
    void customerNeverSeesPrivateStaffNotes() throws Exception {
        call(assigned, POST, "/api/employee/tickets/" + ticketId + "/notes", Map.of("note", PRIVATE_NOTE))
                .andExpect(status().isOk());
        requestConfirmation(ticketId, assigned);

        assertThat(text(assigned, "/api/employee/tickets/" + ticketId + "/notes")).contains(PRIVATE_NOTE);
        assertThat(text(owner, "/api/tickets/" + ticketId + "/conversation"))
                .contains(CUSTOMER_UPDATE).doesNotContain(PRIVATE_NOTE);
        assertThat(text(owner, "/api/tickets/mine")).doesNotContain(PRIVATE_NOTE);
    }

    @Test
    void customerNeverSeesVendorDetails() throws Exception {
        call(admin, POST, "/api/admin/tickets/" + ticketId + "/external-assignee",
                Map.of("name", "Vera Vendor", "phoneNumber", "5550999", "employeeId", assignedEmployee.getId(),
                        "company", "Vendor Co", "address", "9 Vendor Way"))
                .andExpect(status().isOk());

        assertThat(text(assigned, "/api/employee/tickets"))
                .contains("Vera Vendor", "5550999", "Vendor Co", "9 Vendor Way");
        assertThat(text(owner, "/api/tickets/mine"))
                .doesNotContain("Vera Vendor", "5550999", "Vendor Co", "9 Vendor Way");
    }

    @Test
    void customerCanCancelButNotSetStaffStatuses() throws Exception {
        String path = "/api/tickets/" + ticketId + "/status";
        for (TicketStatus staffStatus : TicketStatus.values()) {
            if (staffStatus != TicketStatus.CANCELED) {
                call(owner, PATCH, path, Map.of("status", staffStatus)).andExpect(status().isConflict());
            }
        }
        assertThat(statusOf(ticketId)).isEqualTo(TicketStatus.OPEN);

        call(owner, PATCH, path, Map.of("status", "CANCELED")).andExpect(status().isOk());
        assertThat(statusOf(ticketId)).isEqualTo(TicketStatus.CANCELED);
    }

    @Test
    void ticketsCanOnlyBeAssignedToApprovedEmployees() throws Exception {
        List<User> ineligible = List.of(
                customer(),
                staff(UserRole.EMPLOYEE, AccountStatus.PENDING),
                staff(UserRole.EMPLOYEE, AccountStatus.REJECTED));
        for (User user : ineligible) {
            call(admin, POST, "/api/admin/tickets/" + ticketId + "/assign", Map.of("employeeId", user.getId()))
                    .andExpect(status().isBadRequest());
        }

        assertThat(ticketIds(assigned, "/api/employee/tickets")).containsExactly(ticketId);
    }

    /** Tries everything an employee can do with the ticket. */
    private void assertStaffAccess(RequestPostProcessor session, int expected) throws Exception {
        String ticket = "/api/employee/tickets/" + ticketId;
        call(session, GET, ticket + "/conversation").andExpect(status().is(expected));
        call(session, GET, ticket + "/notes").andExpect(status().is(expected));
        call(session, POST, ticket + "/notes", Map.of("note", "Hello")).andExpect(status().is(expected));
        call(session, PATCH, ticket + "/status", Map.of("status", "IN_PROGRESS"))
                .andExpect(status().is(expected));
    }

    private long createTicket(RequestPostProcessor customer) throws Exception {
        return body(call(customer, POST, "/api/tickets",
                Map.of("serviceName", "Plumbing", "requestDetails", "Leaking tap", "requesterPhone", "5550123"))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private void assign(long id, User employee) throws Exception {
        call(admin, POST, "/api/admin/tickets/" + id + "/assign", Map.of("employeeId", employee.getId()))
                .andExpect(status().isOk());
    }

    /** Asks the customer to confirm, and returns the id of the update they can reply to. */
    private long requestConfirmation(long id, RequestPostProcessor staff) throws Exception {
        call(staff, PATCH, "/api/employee/tickets/" + id + "/status",
                Map.of("status", "WAITING_FOR_USER_CONFIRMATION", "customerMessage", CUSTOMER_UPDATE))
                .andExpect(status().isOk());
        return notes.findByTicketIdAndCustomerVisibleTrueOrderByCreatedAtAscIdAsc(id).getLast().getId();
    }

    private List<Long> ticketIds(RequestPostProcessor session, String path) throws Exception {
        return body(call(session, GET, path).andExpect(status().isOk()))
                .findValues("id").stream().map(JsonNode::asLong).toList();
    }

    private String text(RequestPostProcessor session, String path) throws Exception {
        return body(call(session, GET, path).andExpect(status().isOk())).toString();
    }

    private TicketStatus statusOf(long id) {
        return tickets.findById(id).orElseThrow().getStatus();
    }
}
