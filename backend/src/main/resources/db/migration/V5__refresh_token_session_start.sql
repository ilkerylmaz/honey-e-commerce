-- Absolute session lifetime (spec §5): a refresh token family may not outlive session_started_at + the configured
-- maximum (90 days), however often it is rotated. Every token of a family carries the login time of its session.
ALTER TABLE shop.refresh_tokens ADD COLUMN session_started_at timestamptz;

-- Existing tokens: the session started when the first token of the family was issued.
UPDATE shop.refresh_tokens t
SET session_started_at = f.started_at
FROM (SELECT family_id, min(created_at) AS started_at FROM shop.refresh_tokens GROUP BY family_id) f
WHERE t.family_id = f.family_id;

ALTER TABLE shop.refresh_tokens ALTER COLUMN session_started_at SET NOT NULL;
ALTER TABLE shop.refresh_tokens
    ADD CONSTRAINT refresh_tokens_session_started_at_ck CHECK (session_started_at <= created_at);
