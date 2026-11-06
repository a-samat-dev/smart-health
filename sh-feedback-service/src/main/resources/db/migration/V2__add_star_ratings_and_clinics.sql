-- Users rate doctors and clinics from 0 to 5 stars and may add a review. Feedback written before stars
-- existed keeps its text and has no rating.
ALTER TABLE feedbacks
    DROP CONSTRAINT feedbacks_rating_check,
    ADD CONSTRAINT feedbacks_rating_check CHECK (rating BETWEEN 0 AND 5),
    ALTER COLUMN text DROP NOT NULL,
    ADD CONSTRAINT feedbacks_text_or_rating CHECK (text IS NOT NULL OR rating IS NOT NULL);

-- A feedback is about a doctor or a clinic.
ALTER TABLE feedbacks
    ALTER COLUMN doctor_id DROP NOT NULL,
    ALTER COLUMN doctor_name DROP NOT NULL,
    ADD COLUMN clinic_id   UUID,
    ADD COLUMN clinic_name VARCHAR(200),
    ADD CONSTRAINT feedbacks_doctor_or_clinic CHECK ((doctor_id IS NULL) <> (clinic_id IS NULL));

CREATE INDEX idx_feedbacks_clinic_id_created_at ON feedbacks (clinic_id, created_at DESC);
