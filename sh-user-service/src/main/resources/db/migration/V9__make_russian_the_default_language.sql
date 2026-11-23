-- Russian is the default language. No released version let users choose one yet, so every account moves to it.
ALTER TABLE users ALTER COLUMN language SET DEFAULT 'RU';
UPDATE users SET language = 'RU';
