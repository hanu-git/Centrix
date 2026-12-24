package com.goodspace.api.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.goodspace.api.billing.InvoiceService;
import com.goodspace.api.billing.InvoiceType;
import com.goodspace.api.support.ApiIntegrationTest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks what admins still see after the people behind a ticket and its invoice delete their accounts. */
class DeletedUserRecordsTest extends ApiIntegrationTest {
    private static final String DELETED = "Deleted user";

    @Autowired
    private InvoiceService invoices;

    private RequestPostProcessor viewer;
    private User customer;
    private User employee;
    private User invoiceAdmin;
    private long ticketId;
    private long invoiceId;

    @BeforeEach
    void completeAndInvoiceATicket() throws Exception {
        viewer = signIn(admin());
        customer = customer();
        employee = employee();
        invoiceAdmin = admin();
        RequestPostProcessor worker = signIn(employee);

        ticketId = body(call(signIn(customer), POST, "/api/tickets", Map.of(
                "serviceName", "Lifts", "requestDetails", "Lift stuck", "requesterPhone", "5550101"))
                .andExpect(status().is2xxSuccessful())).get("id").asLong();
        call(viewer, POST, "/api/admin/tickets/" + ticketId + "/assign", Map.of("employeeId", employee.getId()))
                .andExpect(status().is2xxSuccessful());
        call(worker, POST, "/api/employee/attendance/clock-in").andExpect(status().is2xxSuccessful());
        call(worker, POST, "/api/employee/tickets/" + ticketId + "/notes", Map.of("note", "Replaced the cable"))
                .andExpect(status().is2xxSuccessful());
        call(worker, PATCH, "/api/employee/tickets/" + ticketId + "/status", Map.of("status", "COMPLETED"))
                .andExpect(status().is2xxSuccessful());

        invoiceId = invoices.create(new InvoiceService.CreateInvoiceRequest(
                InvoiceType.CUSTOMER, customer.getId(), ticketId, "Lift repair", new BigDecimal("1250.00"),
                LocalDate.now(), null, null, null, null), null, invoiceAdmin.getEmail()).id();
        call(signIn(invoiceAdmin), PUT, "/api/admin/invoices/" + invoiceId + "/paid", Map.of("paid", true))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void staffWhoLeaveAreShownAsDeletedUsers() throws Exception {
        delete(employee);
        delete(invoiceAdmin);

        assertThat(find("/api/admin/tickets", "id", ticketId).get("assignedName").asText()).isEqualTo(DELETED);
        JsonNode note = body(call(viewer, GET, "/api/admin/tickets/" + ticketId + "/notes")).get(0);
        assertThat(note.get("note").asText()).isEqualTo("Replaced the cable");
        assertThat(note.get("authorName").asText()).isEqualTo(DELETED);
        assertThat(find("/api/admin/attendance", "employeeId", employee.getId()).get("name").asText())
                .isEqualTo(DELETED);
        JsonNode invoice = find("/api/admin/invoices", "id", invoiceId);
        assertThat(invoice.get("createdByName").asText()).isEqualTo(DELETED);
        assertThat(invoice.get("updatedByName").asText()).isEqualTo(DELETED);
    }

    @Test
    void aDeletedCustomersTicketAndInvoiceStayWithoutTheirDetails() throws Exception {
        delete(customer);

        JsonNode ticket = find("/api/admin/tickets", "id", ticketId);
        assertThat(ticket.get("requesterName").asText()).isEqualTo(DELETED);
        assertThat(ticket.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(ticket.toString()).doesNotContain(customer.getEmail(), "5550101", "Lift stuck", "123 Main Street");
        JsonNode invoice = find("/api/admin/invoices", "id", invoiceId);
        assertThat(invoice.get("customerName").asText()).isEqualTo(DELETED);
        assertThat(invoice.get("description").asText()).isEqualTo("Lift repair");
        assertThat(invoice.get("paid").asBoolean()).isTrue();
        assertThat(find("/api/admin/invoices/customers", "id", customer.getId())).isNull();
    }

    private void delete(User user) throws Exception {
        call(signIn(user), POST, "/api/users/me/delete", Map.of("password", PASSWORD))
                .andExpect(status().is2xxSuccessful());
    }

    private JsonNode find(String path, String idField, long id) throws Exception {
        JsonNode list = body(call(viewer, GET, path).andExpect(status().isOk()));
        return StreamSupport.stream(list.spliterator(), false)
                .filter(item -> item.get(idField).asLong() == id).findFirst().orElse(null);
    }
}
