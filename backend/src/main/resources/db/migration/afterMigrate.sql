-- RLS on and no policy (ADR-0002) for Flyway's own table. This is a callback and not part of a versioned
-- migration because Flyway locks the table while migrating: ALTER TABLE inside a migration deadlocks.
ALTER TABLE shop.flyway_schema_history ENABLE ROW LEVEL SECURITY;
