-- Every table of the application lives in this schema, which is not exposed to the Supabase Data API.
-- Flyway creates it before this script because it keeps its history table there.
CREATE SCHEMA IF NOT EXISTS shop;
