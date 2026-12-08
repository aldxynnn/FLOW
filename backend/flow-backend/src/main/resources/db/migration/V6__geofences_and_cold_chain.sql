-- Phase 3 (v2.0): PostGIS Real-Time Geofencing & Cold-Chain IoT Telemetry
-- Additive, idempotent migration with graceful fallback when PostGIS is unavailable (e.g., postgres:18-alpine test containers).

do $$
begin
    if exists (select 1 from pg_available_extensions where name = 'postgis') then
        create extension if not exists postgis;
    end if;
end
$$;

create table if not exists geofences (
    id bigserial primary key,
    name varchar(120) not null unique,
    zone_type varchar(32) not null,
    active boolean not null default true,
    polygon_json text not null,
    center_lat double precision not null,
    center_lng double precision not null,
    created_by varchar(80),
    created_at timestamp with time zone not null default now(),
    updated_at timestamp with time zone not null default now()
);

create index if not exists idx_geofences_zone_type
    on geofences(zone_type);

create index if not exists idx_geofences_active
    on geofences(active);

-- Attach native PostGIS SRID 4326 polygon geometry column + GIST spatial index when PostGIS is enabled.
do $$
begin
    if exists (select 1 from pg_extension where extname = 'postgis') then
        if not exists (
            select 1
            from information_schema.columns
            where table_name = 'geofences' and column_name = 'geom'
        ) then
            execute 'alter table geofences add column geom geometry(Polygon, 4326)';
        end if;
        execute 'create index if not exists idx_geofences_geom on geofences using gist (geom)';
    end if;
end
$$;

create table if not exists geofence_events (
    id bigserial primary key,
    geofence_id bigint not null references geofences(id) on delete cascade,
    geofence_name varchar(120) not null,
    zone_type varchar(32) not null,
    subject_id varchar(64) not null,
    vehicle_plate varchar(32),
    trip_code varchar(64),
    event_type varchar(16) not null,
    dwell_seconds bigint,
    latitude double precision not null,
    longitude double precision not null,
    occurred_at timestamp with time zone not null default now()
);

create index if not exists idx_geofence_events_geofence_time
    on geofence_events(geofence_id, occurred_at desc);

create index if not exists idx_geofence_events_subject_time
    on geofence_events(subject_id, occurred_at desc);

create index if not exists idx_geofence_events_occurred_at
    on geofence_events(occurred_at desc);

-- Extend trip_locations with optional Cold-Chain IoT telemetry fields
alter table trip_locations
    add column if not exists cargo_temp_celsius double precision;

alter table trip_locations
    add column if not exists door_open boolean;

alter table trip_locations
    add column if not exists fuel_percent double precision;
