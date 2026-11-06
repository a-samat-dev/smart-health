-- An administrator approves new doctors before patients can find and book them, and can deactivate them.
-- Doctors registered before approval existed stay visible.
ALTER TABLE doctors
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('PENDING', 'ACTIVE', 'INACTIVE'));

ALTER TABLE doctors
    ALTER COLUMN status SET DEFAULT 'PENDING';

CREATE INDEX idx_doctors_status ON doctors (status);
