BEGIN;

UPDATE users
SET role = 'SUPER_ADMIN',
    account_status = 'APPROVED'
WHERE email = 'admin@centrix.com';

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM users WHERE email = 'admin@centrix.com' AND role = 'SUPER_ADMIN') THEN
        RAISE EXCEPTION 'Register admin@centrix.com first, then rerun this script.';
    END IF;
END;
$$;

COMMIT;
