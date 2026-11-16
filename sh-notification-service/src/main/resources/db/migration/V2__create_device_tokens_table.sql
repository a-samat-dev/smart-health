-- The Firebase Cloud Messaging tokens of the patients' phones, which push notifications are sent to. A token
-- belongs to one app install, so it moves to whoever signs in on that phone last.
CREATE TABLE device_tokens
(
    token      VARCHAR(500) PRIMARY KEY,
    user_id    UUID         NOT NULL,
    -- Only ANDROID for now.
    platform   VARCHAR(20)  NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_device_tokens_user_id ON device_tokens (user_id);
