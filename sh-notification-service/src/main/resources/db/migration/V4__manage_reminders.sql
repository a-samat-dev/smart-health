ALTER TABLE notifications ADD COLUMN appointment_id UUID;
ALTER TABLE notifications ADD COLUMN series_id UUID;
ALTER TABLE notifications ADD COLUMN time_zone VARCHAR(100) NOT NULL DEFAULT 'UTC';

UPDATE notifications SET appointment_id = split_part(link, '/', 3)::uuid
WHERE link ~ '^/visits/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$';

-- Existing AI reminders with identical text for the same record form a series too.
WITH series AS (
    SELECT user_id, medical_record_id, message,
           md5(user_id::text || medical_record_id::text || message)::uuid AS id
    FROM notifications WHERE type = 'MEDICAL_RECORD_REMINDER' AND cancelled_at IS NULL
    GROUP BY user_id, medical_record_id, message HAVING count(*) > 1
)
UPDATE notifications n SET series_id = s.id FROM series s
WHERE n.user_id = s.user_id AND n.medical_record_id = s.medical_record_id
  AND n.message = s.message AND n.type = 'MEDICAL_RECORD_REMINDER' AND n.cancelled_at IS NULL;

CREATE INDEX idx_notifications_configured ON notifications (user_id, appointment_id, scheduled_at)
    WHERE sent_at IS NULL AND cancelled_at IS NULL AND type IN ('MEDICAL_RECORD_REMINDER', 'PATIENT_REMINDER');
CREATE INDEX idx_notifications_series ON notifications (user_id, series_id) WHERE series_id IS NOT NULL;
