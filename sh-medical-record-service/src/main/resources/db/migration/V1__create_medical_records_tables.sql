-- One medical record per visit: what the doctor recommended, and the documents they attached, such as blood
-- tests. The visit itself (time, doctor, specialization) stays in sh-appointment-service.
CREATE TABLE medical_records
(
    id             UUID PRIMARY KEY,
    appointment_id UUID        NOT NULL UNIQUE,
    doctor_id      UUID        NOT NULL,
    client_id      UUID        NOT NULL,
    recommendation VARCHAR(4000),
    created_at     TIMESTAMPTZ NOT NULL,
    updated_at     TIMESTAMPTZ NOT NULL
);

CREATE TABLE medical_record_documents
(
    id                UUID PRIMARY KEY,
    medical_record_id UUID         NOT NULL REFERENCES medical_records (id),
    -- Where the file is in MinIO; clients download it through this service.
    document_url      VARCHAR(100) NOT NULL,
    file_name         VARCHAR(255) NOT NULL,
    content_type      VARCHAR(50)  NOT NULL,
    file_size         BIGINT       NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_medical_record_documents_medical_record_id ON medical_record_documents (medical_record_id, created_at);
