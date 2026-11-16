ALTER TABLE notifications ADD COLUMN medical_record_id UUID;
ALTER TABLE notifications ADD COLUMN scheduled_at TIMESTAMPTZ;
ALTER TABLE notifications ADD COLUMN sent_at TIMESTAMPTZ;
ALTER TABLE notifications ADD COLUMN cancelled_at TIMESTAMPTZ;
ALTER TABLE notifications ADD COLUMN next_attempt_at TIMESTAMPTZ;
ALTER TABLE notifications ADD COLUMN attempts INTEGER NOT NULL DEFAULT 0;

CREATE INDEX idx_notifications_due ON notifications (next_attempt_at)
    WHERE scheduled_at IS NOT NULL AND sent_at IS NULL AND cancelled_at IS NULL;
CREATE INDEX idx_notifications_medical_record ON notifications (medical_record_id);

-- Serializes saved/analyzed events per record, rejects older results and deduplicates RabbitMQ redeliveries.
CREATE TABLE medical_record_notification_states
(
    medical_record_id UUID PRIMARY KEY,
    record_updated_at TIMESTAMPTZ,
    analysis_requested_at TIMESTAMPTZ
);
