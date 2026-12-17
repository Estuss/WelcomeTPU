-- Admins registry (in addition to bootstrap env lists auth.admin-user-ids/usernames).
CREATE TABLE admins (
    user_id          BIGINT PRIMARY KEY,
    username         VARCHAR(255),
    added_by_user_id BIGINT,
    created_at       TIMESTAMP NOT NULL DEFAULT now()
);
