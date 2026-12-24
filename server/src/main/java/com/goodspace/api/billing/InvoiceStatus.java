package com.goodspace.api.billing;

/** Not shown or changed by the app: payments are handled elsewhere. The column is required, and older rows use every value. */
public enum InvoiceStatus {
    AWAITING_PAYMENT,
    PAYMENT_REVIEW,
    PAID
}
