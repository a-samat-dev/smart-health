ALTER TABLE medical_records ADD COLUMN ai_recommendation VARCHAR(4000);

ALTER TABLE medical_record_analyses ADD COLUMN request_id UUID;
ALTER TABLE medical_record_analyses ADD COLUMN record_updated_at TIMESTAMPTZ;
