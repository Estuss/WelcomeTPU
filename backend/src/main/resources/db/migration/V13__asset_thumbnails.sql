-- Low-res thumbnail for fast image loading (generated at upload / on demand).
ALTER TABLE assets ADD COLUMN thumb_url VARCHAR(1024);
