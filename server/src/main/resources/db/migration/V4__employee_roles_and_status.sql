ALTER TABLE users
    ADD COLUMN phone_number VARCHAR(30),
    ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
    ADD COLUMN account_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED';

ALTER TABLE users
    ADD CONSTRAINT users_role_check
        CHECK (role IN ('CUSTOMER', 'EMPLOYEE', 'ADMIN', 'SUPER_ADMIN')),
    ADD CONSTRAINT users_account_status_check
        CHECK (account_status IN ('APPROVED', 'PENDING', 'REJECTED'));
