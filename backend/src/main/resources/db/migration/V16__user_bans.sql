-- Identity module (docs/specs/F5-admin.md §4.4): who banned an account, when and why.
-- All three may stay empty on a banned account: one banned by hand before this migration has none of them.

ALTER TABLE shop.users
    ADD COLUMN banned_at  timestamptz,
    -- Only for the admins; never mailed, logged or copied to the audit log.
    ADD COLUMN ban_reason varchar(500),
    ADD COLUMN banned_by  uuid,
    ADD CONSTRAINT users_banned_by_fk FOREIGN KEY (banned_by) REFERENCES shop.users (id),
    ADD CONSTRAINT users_ban_ck CHECK (
        status = 'BANNED' OR (banned_at IS NULL AND ban_reason IS NULL AND banned_by IS NULL));

CREATE INDEX users_banned_by_idx ON shop.users (banned_by);
