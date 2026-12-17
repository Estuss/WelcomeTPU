-- Card edit history: full JSON snapshot of the card after each admin action.
-- card_id has no FK on purpose: history must survive card deletion (audit log).

CREATE TABLE card_revisions (
    id                  BIGSERIAL PRIMARY KEY,
    card_id             UUID NOT NULL,
    action              VARCHAR(20) NOT NULL, -- CREATE | UPDATE | PUBLISH | UNPUBLISH | ATTACH_IMAGE | DETACH_IMAGE | DELETE
    changed_by_user_id  BIGINT,
    changed_by_username TEXT,
    snapshot            JSONB NOT NULL,
    created_at          TIMESTAMP NOT NULL DEFAULT now()
);

CREATE INDEX idx_card_revisions_card ON card_revisions (card_id, created_at DESC);

-- Last editor shown in the admin card list
ALTER TABLE cards ADD COLUMN updated_by_user_id  BIGINT;
ALTER TABLE cards ADD COLUMN updated_by_username TEXT;
