package com.goodspace.api.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.goodspace.api.support.ApiIntegrationTest;
import com.goodspace.api.ticket.ServiceTicketRepository;
import com.goodspace.api.user.User;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class InvoicePaidTrackingTest extends ApiIntegrationTest {
    @Autowired
    private InvoiceRepository invoices;
    @Autowired
    private InvoiceDocumentRepository documents;
    @Autowired
    private ServiceTicketRepository tickets;

    private User customer;
    private RequestPostProcessor customerSession;
    private RequestPostProcessor adminSession;
    private Invoice invoice;

    @BeforeEach
    void createInvoice() throws Exception {
        customer = customer();
        User admin = admin();
        customerSession = signIn(customer);
        adminSession = signIn(admin);
        long ticketId = body(call(customerSession, POST, "/api/tickets", Map.of(
                "serviceName", "Plumbing", "requestDetails", "Leak", "requesterPhone", "5550100"))
                .andExpect(status().isCreated())).get("id").asLong();
        invoice = invoices.saveAndFlush(new Invoice(
                "CX-" + System.nanoTime(), InvoiceType.CUSTOMER, customer, tickets.findById(ticketId).orElseThrow(),
                "Pump repair", new BigDecimal("900.00"), LocalDate.now(), null, null, null, null, admin));
    }

    @Test
    void adminCanMarkAnInvoicePaidAndUndoIt() throws Exception {
        JsonNode paid = markPaid(true);
        assertThat(paid.get("paid").asBoolean()).isTrue();
        assertThat(paid.get("paidAt").isNull()).isFalse();
        assertThat(markPaid(true).get("paidAt").asText()).startsWith(paid.get("paidAt").asText().substring(0, 23));

        JsonNode undone = markPaid(false);
        assertThat(undone.get("paid").asBoolean()).isFalse();
        assertThat(undone.get("paidAt").isNull()).isTrue();
    }

    @Test
    void customerIsNotShownThePaidMarkAndCannotSetIt() throws Exception {
        markPaid(true);

        JsonNode seen = body(call(customerSession, GET, "/api/customer/invoices").andExpect(status().isOk())).get(0);
        assertThat(seen.get("id").asLong()).isEqualTo(invoice.getId());
        assertThat(seen.get("paid").isNull()).isTrue();
        assertThat(seen.get("paidAt").isNull()).isTrue();
        call(customerSession, PUT, paidPath(), Map.of("paid", false)).andExpect(status().isForbidden());
    }

    @Test
    void oldPaymentProofsAreNotListedOrServed() throws Exception {
        InvoiceDocument proof = new InvoiceDocument(InvoiceDocumentType.CUSTOMER_PAYMENT_PROOF,
                "proof-" + invoice.getId() + ".pdf", "proof.pdf", "application/pdf", 10, customer);
        proof.setInvoice(invoice);
        documents.saveAndFlush(proof);

        JsonNode seen = body(call(customerSession, GET, "/api/customer/invoices").andExpect(status().isOk())).get(0);
        assertThat(seen.get("documents")).isEmpty();
        String path = "/invoices/" + invoice.getId() + "/documents/" + proof.getId();
        JsonNode refused = body(call(customerSession, GET, "/api/customer" + path).andExpect(status().isNotFound()));
        assertThat(refused.get("message").asText()).isEqualTo("Document not found.");
        call(adminSession, GET, "/api/admin" + path).andExpect(status().isNotFound());
    }

    private JsonNode markPaid(boolean paid) throws Exception {
        return body(call(adminSession, PUT, paidPath(), Map.of("paid", paid)).andExpect(status().isOk()));
    }

    private String paidPath() {
        return "/api/admin/invoices/" + invoice.getId() + "/paid";
    }
}
