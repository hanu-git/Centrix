package com.goodspace.api.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRole;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class InvoiceTest {
    @Test
    void customerPaymentCanBeRejectedThenVerifiedWithAuditActors() {
        User admin = user("Admin");
        admin.setRole(UserRole.ADMIN);
        User customer = user("Customer");
        Invoice invoice = new Invoice(
                "CX-2026-TEST0001",
                InvoiceType.CUSTOMER,
                customer,
                null,
                "Out-of-contract repair",
                new BigDecimal("1250.00"),
                LocalDate.now(),
                null,
                null,
                null,
                null,
                admin);

        invoice.submitPayment("UPI-REF-1", customer);
        assertEquals(InvoiceStatus.PAYMENT_REVIEW, invoice.getStatus());
        assertSame(customer, invoice.getUpdatedBy());

        invoice.reviewPayment(false, "Please upload a clearer receipt.", admin);
        assertEquals(InvoiceStatus.AWAITING_PAYMENT, invoice.getStatus());
        assertEquals("Please upload a clearer receipt.", invoice.getAdminNote());
        assertNull(invoice.getPaidAt());
        assertSame(admin, invoice.getUpdatedBy());

        invoice.submitPayment("UPI-REF-2", customer);
        invoice.reviewPayment(true, null, admin);
        assertEquals(InvoiceStatus.PAID, invoice.getStatus());
        assertNotNull(invoice.getPaidAt());
        assertSame(admin, invoice.getUpdatedBy());
    }

    @Test
    void vendorPaymentIsAuditedAsPaid() {
        User admin = user("Admin");
        admin.setRole(UserRole.ADMIN);
        Invoice invoice = new Invoice(
                "CX-2026-TEST0002",
                InvoiceType.VENDOR,
                null,
                null,
                "Vendor repair bill",
                new BigDecimal("500.00"),
                LocalDate.now(),
                "Vendor",
                "5550100",
                null,
                null,
                admin);

        invoice.markVendorPaid(admin);

        assertEquals(InvoiceStatus.PAID, invoice.getStatus());
        assertNotNull(invoice.getPaidAt());
        assertSame(admin, invoice.getUpdatedBy());
    }

    private User user(String name) {
        return new User(name, name.toLowerCase() + "@centrix.test", "not-a-password", null, null, null);
    }
}
