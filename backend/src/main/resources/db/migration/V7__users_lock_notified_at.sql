-- Lock mail throttle (spec §6.1): the owner is mailed about a login lock at most once per notify interval (24 hours),
-- so that an attacker who keeps the account locked cannot flood the owner's inbox.
-- Null: no lock mail has been sent yet.
ALTER TABLE shop.users ADD COLUMN lock_notified_at timestamptz;
