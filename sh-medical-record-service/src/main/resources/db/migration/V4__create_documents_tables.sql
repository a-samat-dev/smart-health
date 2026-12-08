-- Documents users upload themselves, such as test results from another lab, each of one or more pages and
-- optionally attached to a visit. sh-document-analyzer's analysis is kept with the document as JSON metadata.
CREATE TABLE documents
(
    id                    UUID PRIMARY KEY,
    owner_id              UUID         NOT NULL,
    -- The visit it is attached to, in sh-appointment-service; null for a document of its own.
    appointment_id        UUID,
    title                 VARCHAR(255) NOT NULL,
    -- NOT_ANALYZED, ANALYZING, COMPLETED or FAILED.
    analysis_status       VARCHAR(20)  NOT NULL,
    -- The latest completed analysis, as sh-document-analyzer returned it.
    metadata              JSONB,
    analysis_requested_at TIMESTAMPTZ,
    analyzed_at           TIMESTAMPTZ,
    created_at            TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_documents_owner_id ON documents (owner_id, created_at DESC);
CREATE INDEX idx_documents_appointment_id ON documents (appointment_id, created_at DESC) WHERE appointment_id IS NOT NULL;

CREATE TABLE document_pages
(
    id           UUID PRIMARY KEY,
    document_id  UUID         NOT NULL REFERENCES documents (id) ON DELETE CASCADE,
    -- 1 for the first page, in the order the user uploaded them.
    page_number  INT          NOT NULL,
    -- Where the file is in RustFS; clients download it through this service.
    storage_key  VARCHAR(100) NOT NULL,
    file_name    VARCHAR(255) NOT NULL,
    content_type VARCHAR(50)  NOT NULL,
    file_size    BIGINT       NOT NULL,
    UNIQUE (document_id, page_number)
);
