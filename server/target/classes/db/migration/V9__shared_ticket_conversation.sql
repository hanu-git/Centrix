ALTER TABLE ticket_notes
    ADD COLUMN author_role VARCHAR(20),
    ADD COLUMN customer_visible BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN status_at_creation VARCHAR(40),
    ADD COLUMN requires_customer_response BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN reply_to_note_id BIGINT REFERENCES ticket_notes(id);

UPDATE ticket_notes note
SET author_role = author.role,
    status_at_creation = ticket.status
FROM users author, request_tickets ticket
WHERE note.author_id = author.id
  AND note.ticket_id = ticket.id;

ALTER TABLE ticket_notes
    ALTER COLUMN author_role SET NOT NULL,
    ALTER COLUMN status_at_creation SET NOT NULL;

INSERT INTO ticket_notes (
    ticket_id,
    author_id,
    note,
    created_at,
    author_role,
    customer_visible,
    status_at_creation,
    requires_customer_response
)
SELECT ticket.id,
       ticket.assigned_employee_id,
       ticket.customer_message,
       ticket.updated_at,
       author.role,
       TRUE,
       ticket.status,
       ticket.status = 'WAITING_FOR_USER_CONFIRMATION'
FROM request_tickets ticket
JOIN users author ON author.id = ticket.assigned_employee_id
WHERE ticket.customer_message IS NOT NULL;

CREATE INDEX ticket_notes_customer_conversation_idx
    ON ticket_notes(ticket_id, created_at, id)
    WHERE customer_visible = TRUE;

CREATE INDEX ticket_notes_reply_to_idx
    ON ticket_notes(reply_to_note_id)
    WHERE reply_to_note_id IS NOT NULL;
