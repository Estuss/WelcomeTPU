-- A tag can be a plain hashtag or a collection (подборка) marker for the frontend.
ALTER TABLE tags ADD COLUMN is_collection BOOLEAN NOT NULL DEFAULT false;
