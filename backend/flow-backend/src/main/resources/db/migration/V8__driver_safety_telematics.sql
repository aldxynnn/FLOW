-- Phase 6: Edge Telematics Driver Safety Profiles & Idempotent Telemetry Ingestion

CREATE TABLE IF NOT EXISTS driver_safety_profiles (
    driver_username VARCHAR(80) PRIMARY KEY,
    safety_score INTEGER NOT NULL DEFAULT 100,
    harsh_braking_count INTEGER NOT NULL DEFAULT 0,
    rapid_acceleration_count INTEGER NOT NULL DEFAULT 0,
    overspeed_count INTEGER NOT NULL DEFAULT 0,
    total_telemetry_pings BIGINT NOT NULL DEFAULT 0,
    last_event_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS telemetry_idempotency_keys (
    idempotency_key VARCHAR(128) PRIMARY KEY,
    driver_username VARCHAR(80) NOT NULL,
    trip_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_telemetry_idempotency_created_at
    ON telemetry_idempotency_keys (created_at DESC);
