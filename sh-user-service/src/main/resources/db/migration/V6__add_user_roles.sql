-- A user can hold several roles: a doctor may also run a clinic. Everyone is a patient, which needs no role.
-- The roles replace the single type column; doctors keep their DOCTOR role.
CREATE TABLE user_roles
(
    user_id UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role    VARCHAR(20) NOT NULL CHECK (role IN ('DOCTOR', 'CLINIC_ADMIN', 'ADMIN')),
    PRIMARY KEY (user_id, role)
);

INSERT INTO user_roles (user_id, role)
SELECT id, 'DOCTOR'
FROM users
WHERE type = 'DOCTOR';

ALTER TABLE users
    DROP COLUMN type;
