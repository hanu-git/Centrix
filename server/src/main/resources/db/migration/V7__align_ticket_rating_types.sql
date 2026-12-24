ALTER TABLE request_tickets
    ALTER COLUMN customer_rating TYPE INTEGER
    USING customer_rating::INTEGER;

ALTER TABLE ticket_customer_feedback
    ALTER COLUMN rating TYPE INTEGER
    USING rating::INTEGER;
