-- V9: Query performance indexes and referential integrity constraints for safety & telemetry tables.
-- Additive and safe for live databases: removes any orphaned rows before adding foreign keys.

CREATE INDEX IF NOT EXISTS idx_trips_vehicle_plate
    ON trips (vehicle_plate);

CREATE INDEX IF NOT EXISTS idx_telemetry_idempotency_trip_id
    ON telemetry_idempotency_keys (trip_id);

DELETE FROM driver_safety_profiles
WHERE driver_username NOT IN (SELECT username FROM users);

DELETE FROM telemetry_idempotency_keys
WHERE trip_id NOT IN (SELECT id FROM trips)
   OR driver_username NOT IN (SELECT username FROM users);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_driver_safety_profiles_user'
    ) THEN
        ALTER TABLE driver_safety_profiles
            ADD CONSTRAINT fk_driver_safety_profiles_user
            FOREIGN KEY (driver_username) REFERENCES users (username) ON DELETE CASCADE;
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_telemetry_idempotency_trip'
    ) THEN
        ALTER TABLE telemetry_idempotency_keys
            ADD CONSTRAINT fk_telemetry_idempotency_trip
            FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE CASCADE;
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_telemetry_idempotency_user'
    ) THEN
        ALTER TABLE telemetry_idempotency_keys
            ADD CONSTRAINT fk_telemetry_idempotency_user
            FOREIGN KEY (driver_username) REFERENCES users (username) ON DELETE CASCADE;
    END IF;
END $$;
