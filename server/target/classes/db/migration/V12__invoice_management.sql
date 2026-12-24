CREATE TABLE invoices (
    id BIGSERIAL PRIMARY KEY,
    invoice_number VARCHAR(40) NOT NULL UNIQUE,
    invoice_type VARCHAR(20) NOT NULL CHECK (invoice_type IN ('CUSTOMER', 'VENDOR')),
    status VARCHAR(30) NOT NULL CHECK (status IN ('AWAITING_PAYMENT', 'PAYMENT_REVIEW', 'PAID')),
    customer_id BIGINT REFERENCES users(id),
    ticket_id BIGINT REFERENCES request_tickets(id),
    description VARCHAR(1000) NOT NULL,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    due_date DATE NOT NULL,
    vendor_name VARCHAR(120),
    vendor_phone VARCHAR(30),
    vendor_company VARCHAR(120),
    vendor_address VARCHAR(500),
    payment_reference VARCHAR(100),
    admin_note VARCHAR(1000),
    created_by BIGINT NOT NULL REFERENCES users(id),
    updated_by BIGINT REFERENCES users(id),
    paid_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT invoices_customer_or_vendor_check CHECK (
        (invoice_type = 'CUSTOMER' AND customer_id IS NOT NULL AND ticket_id IS NOT NULL
            AND vendor_name IS NULL AND vendor_phone IS NULL)
        OR
        (invoice_type = 'VENDOR' AND customer_id IS NULL AND ticket_id IS NULL AND vendor_name IS NOT NULL AND vendor_phone IS NOT NULL)
    )
);

CREATE INDEX invoices_customer_created_at_idx ON invoices(customer_id, created_at DESC);
CREATE INDEX invoices_created_at_idx ON invoices(created_at DESC);

CREATE TABLE invoice_documents (
    id BIGSERIAL PRIMARY KEY,
    invoice_id BIGINT NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    document_type VARCHAR(30) NOT NULL CHECK (
        document_type IN ('INVOICE', 'CUSTOMER_PAYMENT_PROOF', 'VENDOR_PAYMENT_PROOF')
    ),
    storage_key VARCHAR(100) NOT NULL UNIQUE,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL CHECK (file_size > 0),
    uploaded_by BIGINT NOT NULL REFERENCES users(id),
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX invoice_documents_invoice_id_idx ON invoice_documents(invoice_id, uploaded_at);

CREATE TABLE billing_payment_settings (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    upi_id VARCHAR(120),
    gpay_phone VARCHAR(30),
    updated_by BIGINT REFERENCES users(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT billing_payment_settings_method_check CHECK (upi_id IS NOT NULL OR gpay_phone IS NOT NULL)
);

INSERT INTO billing_payment_settings (id, upi_id, gpay_phone)
VALUES (1, NULL, '9603939169');
