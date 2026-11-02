-- The author's and doctor's names are copied in when the feedback is written, so a doctor's page can list
-- its feedback without asking sh-user-service about every author.
CREATE TABLE feedbacks
(
    id          UUID PRIMARY KEY,
    author_id   UUID          NOT NULL,
    author_name VARCHAR(201)  NOT NULL,
    doctor_id   UUID          NOT NULL,
    doctor_name VARCHAR(201)  NOT NULL,
    text        VARCHAR(2000) NOT NULL,
    -- From 1 to 5, to be worked out from the text later; null until then.
    rating      SMALLINT CHECK (rating BETWEEN 1 AND 5),
    created_at  TIMESTAMPTZ   NOT NULL,
    updated_at  TIMESTAMPTZ   NOT NULL
);

CREATE INDEX idx_feedbacks_doctor_id_created_at ON feedbacks (doctor_id, created_at DESC);
CREATE INDEX idx_feedbacks_author_id_created_at ON feedbacks (author_id, created_at DESC);
