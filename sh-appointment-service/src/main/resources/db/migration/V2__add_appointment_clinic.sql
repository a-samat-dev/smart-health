-- A doctor sees patients at their own practice or at clinics they work at. clinic_id is null for the
-- doctor's own practice; the clinic's name is copied like the doctor's.
ALTER TABLE appointments
    ADD COLUMN clinic_id   UUID,
    ADD COLUMN clinic_name VARCHAR(200);
