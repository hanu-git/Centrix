ALTER TABLE notification_outbox
    ADD COLUMN attempt_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN next_attempt_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN last_attempt_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN sent_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN last_error VARCHAR(500);

CREATE INDEX notification_outbox_due_idx ON notification_outbox(next_attempt_at)
    WHERE delivery_status IN ('PENDING', 'SENDING');
