-- Login lockout window (spec §6.1): failed logins count towards the lock only while each follows the previous one
-- within the lock duration (15 minutes). The same rule applies to the in-memory counters of unknown e-mails, so that
-- waiting between attempts cannot tell a registered address from an unregistered one.
-- Null: no failed login since the last successful one, password reset or lock.
ALTER TABLE shop.users ADD COLUMN last_failed_login_at timestamptz;
