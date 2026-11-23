-- The language the user reads Smart Health in: the apps show it, and sh-notification-service writes in it.
ALTER TABLE users
    ADD COLUMN language VARCHAR(2) NOT NULL DEFAULT 'EN';
