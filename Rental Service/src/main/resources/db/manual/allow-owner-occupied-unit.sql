-- Run once on existing PostgreSQL databases before starting the updated service.
-- Hibernate does not backfill an existing nullable version column or replace status checks.
BEGIN;
ALTER TABLE rental_units ADD COLUMN IF NOT EXISTS version bigint DEFAULT 0;
UPDATE rental_units SET version = 0 WHERE version IS NULL;
ALTER TABLE rental_units ALTER COLUMN version SET DEFAULT 0;
ALTER TABLE rental_units ALTER COLUMN version SET NOT NULL;
ALTER TABLE rental_units ADD COLUMN IF NOT EXISTS electricity_history_revision bigint DEFAULT 0;
UPDATE rental_units SET electricity_history_revision = 0 WHERE electricity_history_revision IS NULL;
ALTER TABLE rental_units ALTER COLUMN electricity_history_revision SET DEFAULT 0;
ALTER TABLE rental_units ALTER COLUMN electricity_history_revision SET NOT NULL;
ALTER TABLE rental_units DROP CONSTRAINT IF EXISTS rental_units_status_check;
ALTER TABLE rental_units ADD CONSTRAINT rental_units_status_check
    CHECK (status IN ('VACANT', 'OCCUPIED', 'NOTICE_PERIOD', 'MAINTENANCE', 'OWNER_OCCUPIED'));
COMMIT;
