-- V10: Store optional real origin and destination coordinates on trips so map pins,
-- remaining distance, and Android Google Maps navigation reflect actual locations.

ALTER TABLE trips
    ADD COLUMN IF NOT EXISTS origin_latitude DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS origin_longitude DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS destination_latitude DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS destination_longitude DOUBLE PRECISION;
