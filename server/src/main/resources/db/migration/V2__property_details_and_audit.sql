ALTER TABLE users
    ADD COLUMN property_name VARCHAR(120),
    ADD COLUMN property_address VARCHAR(500),
    ADD COLUMN created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN last_login_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE users
    DROP CONSTRAINT IF EXISTS users_account_type_check;

ALTER TABLE users
    ALTER COLUMN account_type TYPE CHAR(1)
    USING CASE
        WHEN account_type IN ('CORPORATE', 'C') THEN 'C'
        WHEN account_type IN ('RESIDENTIAL_COMMUNITY', 'R') THEN 'R'
        ELSE NULL
    END;

ALTER TABLE users
    ADD CONSTRAINT users_account_type_code_check
    CHECK (account_type IS NULL OR account_type IN ('R', 'C'));
