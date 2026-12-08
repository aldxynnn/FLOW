-- Phase 2 (v2.0): 3-Layer Anti-Fraud Proof of Delivery (POD) Verification Pipeline

create table if not exists pod_verifications (
    id bigserial primary key,
    trip_id bigint references trips(id) on delete cascade,
    pod_id bigint references trip_pods(id) on delete set null,
    bridge_session_id varchar(64),
    recipient_name varchar(120),
    driver_username varchar(80),
    geo_distance_meters double precision,
    geo_lock_status varchar(32) not null default 'UNAVAILABLE',
    capture_source varchar(64) not null default 'CAMERA',
    integrity_passed boolean not null default true,
    integrity_notes text,
    ai_confidence double precision not null default 0.0,
    ai_status varchar(32) not null default 'NEEDS_REVIEW',
    extracted_waybill varchar(120),
    ai_summary text not null,
    audit_provider varchar(32) not null default 'HEURISTIC',
    photo_path varchar(255),
    photo_content_type varchar(64),
    photo_size_bytes bigint,
    latitude double precision,
    longitude double precision,
    audited_at timestamp with time zone not null default now()
);

create index if not exists idx_pod_verifications_trip_id
    on pod_verifications(trip_id);

create index if not exists idx_pod_verifications_bridge_session_id
    on pod_verifications(bridge_session_id);

create index if not exists idx_pod_verifications_audited_at
    on pod_verifications(audited_at desc);
