-- Scheduled publishing: publish_at = time from which the card is visible publicly.
-- null = visible immediately once published; published_at = null still means draft.
ALTER TABLE cards ADD COLUMN publish_at TIMESTAMP;
