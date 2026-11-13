-- The latest analysis of a medical record, which the visit's patient asks for and sh-medical-record-analyzer
-- answers through RabbitMQ.
CREATE TABLE medical_record_analyses
(
    id                UUID PRIMARY KEY,
    medical_record_id UUID          NOT NULL UNIQUE REFERENCES medical_records (id),
    -- REQUESTED until the analyzer answers, then COMPLETED.
    status            VARCHAR(20)   NOT NULL,
    -- LOW, MEDIUM or HIGH.
    risk_level        VARCHAR(20),
    summary           VARCHAR(4000),
    recommendations   TEXT[],
    requested_at      TIMESTAMPTZ   NOT NULL,
    analyzed_at       TIMESTAMPTZ
);
