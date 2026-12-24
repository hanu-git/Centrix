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
       staff_note.author_id,
       staff_note.note,
       ticket.updated_at,
       staff_note.author_role,
       TRUE,
       'WAITING_FOR_USER_CONFIRMATION',
       TRUE
FROM request_tickets ticket
JOIN LATERAL (
    SELECT note.author_id, note.note, note.author_role
    FROM ticket_notes note
    WHERE note.ticket_id = ticket.id
      AND note.customer_visible = FALSE
      AND note.author_role IN ('EMPLOYEE', 'ADMIN', 'SUPER_ADMIN')
    ORDER BY note.created_at DESC, note.id DESC
    LIMIT 1
) staff_note ON TRUE
WHERE ticket.status = 'WAITING_FOR_USER_CONFIRMATION'
  AND NOT EXISTS (
      SELECT 1
      FROM ticket_notes visible_note
      WHERE visible_note.ticket_id = ticket.id
        AND visible_note.customer_visible = TRUE
  );
