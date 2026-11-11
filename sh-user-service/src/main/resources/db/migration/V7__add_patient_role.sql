-- Patients now hold a role too: PATIENT, which every user but an administrator has. A doctor can do everything a
-- patient can, so DOCTOR takes the place of PATIENT rather than joining it.
ALTER TABLE user_roles
    DROP CONSTRAINT user_roles_role_check,
    ADD CONSTRAINT user_roles_role_check CHECK (role IN ('PATIENT', 'DOCTOR', 'CLINIC_ADMIN', 'ADMIN'));

INSERT INTO user_roles (user_id, role)
SELECT id, 'PATIENT'
FROM users
WHERE NOT EXISTS (SELECT 1
                  FROM user_roles
                  WHERE user_roles.user_id = users.id
                    AND user_roles.role IN ('DOCTOR', 'ADMIN'));
