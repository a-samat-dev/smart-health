-- Advice for the patient after a visit, written by sh-dummy-appointment-recommender through this service's
-- internal API. It used to sit on the appointment in sh-appointment-service, but a visit's advice belongs to its
-- medical record, next to the doctor's own recommendation.
ALTER TABLE medical_records
    ADD COLUMN visit_recommendation    VARCHAR(4000),
    ADD COLUMN visit_recommended_at    TIMESTAMPTZ;
