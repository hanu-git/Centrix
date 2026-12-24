ALTER TABLE request_tickets
    ADD COLUMN external_resource_company VARCHAR(120),
    ADD COLUMN external_resource_address VARCHAR(500);
