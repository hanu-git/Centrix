package com.goodspace.api.billing;

/**
 * Payments happen outside the app, so this only records whether an admin has marked the invoice as paid.
 * PAYMENT_REVIEW is no longer set. Older rows may still have it, and it counts as not paid.
 */
public enum InvoiceStatus {
    AWAITING_PAYMENT,
    PAYMENT_REVIEW,
    PAID
}
