-- An appointment now has a state. Cancelling no longer deletes it: it stays, as CANCELLED_BY_PATIENT or
-- CANCELLED_BY_DOCTOR, so its history is kept. Appointments booked before this change are COMPLETED.
ALTER TABLE appointments
    ADD COLUMN status VARCHAR(30) NOT NULL DEFAULT 'COMPLETED',
    ADD CONSTRAINT chk_appointments_status
        CHECK (status IN ('RESERVED', 'BOOKED', 'CANCELLED_BY_PATIENT', 'CANCELLED_BY_DOCTOR', 'COMPLETED'));
ALTER TABLE appointments
    ALTER COLUMN status DROP DEFAULT;

-- Recommendations sh-appointment-recommender writes for the patient.
ALTER TABLE appointments
    ADD COLUMN recommendation VARCHAR(4000),
    ADD COLUMN recommended_at TIMESTAMPTZ;

-- A cancelled appointment frees its slot, so only appointments that are not cancelled hold one.
ALTER TABLE appointments
    DROP CONSTRAINT appointments_doctor_id_start_time_key;
CREATE UNIQUE INDEX uq_appointments_doctor_id_start_time
    ON appointments (doctor_id, start_time)
    WHERE status NOT IN ('CANCELLED_BY_PATIENT', 'CANCELLED_BY_DOCTOR');

-- sh-appointment-recommender reads the booked appointments of the last hour.
CREATE INDEX idx_appointments_status_start_time ON appointments (status, start_time);

-- Every change to an appointment: one row per change, holding who made it and the appointment's state after it,
-- so the row before it holds the state before. changed_by is the user who made the change, or null for this
-- system, such as a recommendation or this migration. The id orders changes made in the same instant.
CREATE TABLE appointment_history
(
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    appointment_id UUID         NOT NULL REFERENCES appointments (id) ON DELETE CASCADE,
    action         VARCHAR(30)  NOT NULL,
    changed_by     UUID,
    status         VARCHAR(30)  NOT NULL,
    start_time     TIMESTAMPTZ  NOT NULL,
    end_time       TIMESTAMPTZ  NOT NULL,
    notes          VARCHAR(1000),
    recommendation VARCHAR(4000),
    changed_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_appointment_history_appointment_id ON appointment_history (appointment_id, id);

INSERT INTO appointment_history (appointment_id, action, changed_by, status, start_time, end_time, notes, changed_at)
SELECT id, 'MIGRATED', NULL, status, start_time, end_time, notes, now()
FROM appointments;
