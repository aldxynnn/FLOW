-- Phase 5: Cryptographic SHA-256 Hash-Chained Audit Ledger
-- Additive-only migration with safe deterministic backfill for existing audit_logs rows.

alter table audit_logs add column if not exists prev_hash varchar(64);
alter table audit_logs add column if not exists entry_hash varchar(64);

create index if not exists idx_audit_logs_entry_hash on audit_logs(entry_hash);

do $$
declare
    rec record;
    v_prev_hash varchar(64) := repeat('0', 64);
    v_ts_millis text;
    v_canonical text;
    v_preimage text;
    v_entry_hash varchar(64);
begin
    for rec in
        select
            id,
            actor_username,
            actor_role,
            action,
            entity_type,
            entity_id,
            details,
            ip_address,
            created_at,
            prev_hash,
            entry_hash
        from audit_logs
        order by id asc
    loop
        if rec.entry_hash is not null and rec.prev_hash is not null then
            v_prev_hash := rec.entry_hash;
        else
            v_ts_millis := (floor(extract(epoch from rec.created_at) * 1000))::bigint::text;
            v_canonical := 'entityType=' || coalesce(rec.entity_type, '')
                || '|entityId=' || coalesce(rec.entity_id, '')
                || '|details=' || coalesce(rec.details, '')
                || '|actorRole=' || coalesce(rec.actor_role, '')
                || '|ipAddress=' || coalesce(rec.ip_address, '');
            v_preimage := v_prev_hash
                || '|' || v_ts_millis
                || '|' || coalesce(rec.actor_username, '')
                || '|' || coalesce(rec.action, '')
                || '|' || v_canonical;
            v_entry_hash := encode(sha256(convert_to(v_preimage, 'UTF8')), 'hex');

            update audit_logs
            set prev_hash = v_prev_hash,
                entry_hash = v_entry_hash
            where id = rec.id;

            v_prev_hash := v_entry_hash;
        end if;
    end loop;
end $$;
