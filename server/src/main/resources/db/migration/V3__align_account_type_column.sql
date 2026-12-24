ALTER TABLE users
    DROP CONSTRAINT IF EXISTS users_account_type_code_check;

ALTER TABLE users
    ALTER COLUMN account_type TYPE VARCHAR(1)
    USING BTRIM(account_type::text);

ALTER TABLE users
    ADD CONSTRAINT users_account_type_code_check
    CHECK (account_type IS NULL OR account_type IN ('R', 'C'));
