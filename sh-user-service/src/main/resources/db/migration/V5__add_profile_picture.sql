-- The picture itself is kept in MinIO; this is its content type, such as image/png, or null for no picture.
ALTER TABLE users
    ADD COLUMN profile_picture_type VARCHAR(20);
