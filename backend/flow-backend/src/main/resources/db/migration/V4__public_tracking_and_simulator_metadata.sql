-- Phase 1 (v2.0): Public customer tracking links & idempotent telemetry burst-sync

alter table trips add column if not exists tracking_token varchar(96);
alter table trips add column if not exists tracking_token_expires_at timestamp with time zone;

create unique index if not exists idx_trips_tracking_token
    on trips(tracking_token)
    where tracking_token is not null;

alter table trip_locations add column if not exists idempotency_key varchar(96);

create unique index if not exists idx_trip_locations_idempotency_key
    on trip_locations(idempotency_key)
    where idempotency_key is not null;
