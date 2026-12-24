package com.goodspace.api.billing;

public enum InvoiceDocumentType {
    INVOICE,
    // Payment proofs are no longer accepted or shown; rows from earlier versions still exist.
    CUSTOMER_PAYMENT_PROOF,
    VENDOR_PAYMENT_PROOF
}
