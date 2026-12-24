-- Makes an existing Centrix account the first super admin.
-- Register the account first, then put its email address between the quotes below and run this script.
DO $$
DECLARE
    admin_email TEXT := '';
BEGIN
    admin_email := lower(trim(admin_email));
    IF admin_email = '' THEN
        RAISE EXCEPTION 'Set admin_email at the top of this script to the address you registered with.';
    END IF;

    UPDATE users
    SET role = 'SUPER_ADMIN',
        account_status = 'APPROVED'
    WHERE email = admin_email;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'No account uses %. Register it first, then rerun this script.', admin_email;
    END IF;
END;
$$;
