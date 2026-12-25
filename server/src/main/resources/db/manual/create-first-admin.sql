-- Makes an existing Centrix employee account the first super admin. Customer accounts are refused.
-- Register with Create account > Centrix employee first, then put its email address between the quotes below and run this script.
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
    WHERE email = admin_email
      AND role IN ('EMPLOYEE', 'ADMIN', 'SUPER_ADMIN');

    IF NOT FOUND THEN
        IF EXISTS (SELECT 1 FROM users WHERE email = admin_email) THEN
            RAISE EXCEPTION '% is a customer account. Only employees can be super admins. Register as a Centrix employee with another email address, then rerun this script.', admin_email;
        END IF;
        RAISE EXCEPTION 'No account uses %. Register it first, then rerun this script.', admin_email;
    END IF;
END;
$$;
