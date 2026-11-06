-- What other services tell a user, such as a clinic inviting a doctor. The user reads them in the app.
CREATE TABLE notifications
(
    id         UUID PRIMARY KEY,
    user_id    UUID          NOT NULL,
    -- Such as CLINIC_INVITATION, for clients that show some kinds differently.
    type       VARCHAR(50)   NOT NULL,
    title      VARCHAR(200)  NOT NULL,
    message    VARCHAR(1000) NOT NULL,
    -- A web app path to open, such as /clinics/{id}; null when there is nothing to open.
    link       VARCHAR(300),
    read_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ   NOT NULL
);

CREATE INDEX idx_notifications_user_id_created_at ON notifications (user_id, created_at DESC);
CREATE INDEX idx_notifications_unread ON notifications (user_id) WHERE read_at IS NULL;
