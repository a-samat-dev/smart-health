-- A patient under 18 asks an adult to be their guardian; once the adult accepts, they book the dependent's
-- appointments, see their medical history and get their notifications. A declined or ended guardianship is
-- deleted. A dependent has at most 2 guardians and a guardian at most 10 dependents, which the service checks.
CREATE TABLE guardianships
(
    id           UUID PRIMARY KEY,
    guardian_id  UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    dependent_id UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    status       VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED')),
    created_at   TIMESTAMPTZ NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL,
    UNIQUE (guardian_id, dependent_id),
    CHECK (guardian_id <> dependent_id)
);

CREATE INDEX idx_guardianships_dependent_id ON guardianships (dependent_id);
