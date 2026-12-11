# FLOW v2.0 — System Architecture

> **Real-Time 3D Fleet Dispatch & Edge Telematics Platform** — connecting a **Kotlin / Spring Boot 4 Backend**, **React 19 + MapLibre + deck.gl Web Operations Console**, **Mobile PWA Field Views**, and an **Offline-First Android Jetpack Compose Driver App**.

---

## 1. High-Level System Topology (All 6 v2.0 Pillars)

```mermaid
flowchart TB
    subgraph Clients["Client Surfaces"]
        Web["Web Ops Console (React 19 + TS + MapLibre GL + deck.gl)"]
        PWA["Phone-as-a-Truck PWA (/driver-live/:token)"]
        Track["Customer Live Tracking (/track/:token, zero login)"]
        Android["Android Driver App (Compose + Hilt + Room + WorkManager + SensorManager)"]
    end

    subgraph Edge["Edge & Proxy Layer"]
        Proxy["Vercel SPA / Nginx Reverse Proxy (HTTPS, WSS upgrade, SSE unbuffered)"]
    end

    subgraph Core["Spring Boot 4.1.1 Backend (Kotlin 2.2 / Java 21)"]
        Sec["Security Chain (JWT Rotation, RBAC, Single-Use WS Ticket, RateLimitFilter)"]
        P1["Pillar 1: Digital Twin Simulator & Chaos Engine (OSRM + Detour + Rescue + Deadzone)"]
        P2["Pillar 2: QR Driver Bridge & 3-Layer Vision AI POD Audit"]
        P3["Pillar 3: PostGIS Geofencing & Cold-Chain / Anti-Theft Engine"]
        P4["Pillar 4: Voice AI Operations Dispatcher (Tool Calling + Execution Trace)"]
        P5["Pillar 5: Fleet Time-Machine Replay & SHA-256 Audit Ledger"]
        P6["Pillar 6: TelemetryBatchWriter (3s Flush) & Engineering X-Ray SSE (1Hz)"]
        WS["WebSocket Broker (/ws/ops & /ws/driver-bridge)"]
    end

    subgraph Data["Persistence & External Services"]
        PG[("PostgreSQL 18 + PostGIS (SRID 4326, GIST, Flyway V1-V8)")]
        PodFS[("POD Media Storage (/var/lib/flow/pod)")]
        Gemini["Gemini 2.5 Flash API (Vision + Function Calling, deterministic fallback)"]
        OSRM["OSRM Public Router (4s timeout, cached, interpolation fallback)"]
        Tiles["OpenFreeMap Positron Vector / OSM Raster Tiles (zero API key)"]
    end

    Web -->|"HTTPS / WSS / SSE"| Proxy
    PWA -->|"HMAC Token + WSS/REST + Camera POD"| Proxy
    Track -->|"Signed Tracking Token (Read-Only)"| Proxy
    Android -->|"HTTPS + Idempotency-Key + Multipart POD"| Proxy
    Web -.->|"3D Vector / Raster Tiles"| Tiles
    Track -.->|"Map Tiles"| Tiles

    Proxy -->|"/api/*, /ws/*"| Sec
    Sec --> P1
    Sec --> P2
    Sec --> P3
    Sec --> P4
    Sec --> P5
    Sec --> P6
    Sec --> WS

    P1 --> OSRM
    P1 --> P3
    P1 --> P6
    P1 --> WS
    P2 --> Gemini
    P2 --> PodFS
    P2 --> WS
    P3 --> PG
    P3 --> WS
    P4 --> Gemini
    P4 --> P1
    P4 --> P3
    P4 --> WS
    P5 --> PG
    P6 -->|"Batched saveAll (3s)"| PG
```

---

## 2. The 6 Architectural Pillars (FLOW v2.0)

### Pillar 1 — 3D Tactical Digital Twin, Chaos Injector & Customer Tracking
- **3D Rendering (`web/src/components/map/LiveTrackingMap.tsx`):** Combines MapLibre GL JS (OpenFreeMap Positron vector style + `fill-extrusion` 3D buildings at zoom `>= 13.5`, automatic fallback to OSM raster tiles) with `deck.gl` (`MapboxOverlay`) rendering directional vehicle `IconLayer` arrows, route `PathLayer` polylines, extruded hazard `PolygonLayer` volumes, geofence polygons, and selection rings at 60fps.
- **WebGL Crash Protection:** Automatic capability check (`detectWebGLCapability`) + React `ErrorBoundary` fall back seamlessly to `MapFallback2D` (SVG coordinate radar + interactive telemetry list) on headless browsers, software-only GPUs, or `webglcontextlost` events.
- **Real-Road Digital Twin (`FleetSimulatorService` + `OsrmRoutingService`):** Simulates 20–50 vehicles (`STANDARD` and `COLD_CHAIN`) along real Indonesian Trans-Java corridors (Jakarta–Bandung–Semarang–Surabaya) at 1-second WebSocket ticks. `OsrmRoutingService` applies a 4-second timeout, in-memory route cache, and deterministic waypoint interpolation fallback when OSRM is unreachable.
- **God-Mode Chaos Injector (`OpsSimulatorController`):**
  - `POST /api/ops/chaos/hazard` — drops a circular/polygon flood or roadblock zone, detects intersecting routes, recomputes detours, updates ETAs, and broadcasts `HAZARD_REROUTE`.
  - `POST /api/ops/chaos/breakdown` — disables an active truck, selects the nearest available idle vehicle with sufficient cargo capacity, spawns a mid-route rescue handoff trip, and broadcasts `RESCUE_DISPATCHED`.
  - `POST /api/ops/chaos/deadzone` — buffers a truck's pings offline for 15 seconds (marking it `STALE`), then burst-syncs deduplicated coordinates with idempotency keys (`DEADZONE_SYNCED`).
- **Public Customer Tracking (`/track/:token` & `GET /api/public/track/{token}`):** Unguessable, expiring `tracking_token` (default 168h TTL) exposes only sanitized shipment progress, ETA, route coordinates, milestone timeline, and verified POD recipient/photo — strictly stripping driver usernames, accounts, and internal operational notes.

### Pillar 2 — Instant "Phone-as-a-Truck" QR Bridge & 3-Layer Anti-Fraud Vision AI POD
- **QR Bridge (`DriverBridgeController`, `DriverBridgeTokenService`, `DriverLivePage.tsx`):**
  - `POST /api/driver-bridge/pair` (Admin/Dispatcher) issues an HMAC-signed pairing token (30-minute default TTL) rendered as a scannable QR code (`qrcode.react`).
  - Scanning opens `/driver-live/:token` (mobile-first zero-login PWA) which connects over `/ws/driver-bridge?token=...` (with REST + `localStorage` offline retry queue fallback) to stream live `navigator.geolocation.watchPosition` GPS, compass heading, and speed directly onto the 3D Operations Map.
- **3-Layer Anti-Fraud POD Pipeline (`PodVerificationService` + `PodVisionAuditService`):**
  1. **Layer 1 — Geo-Lock:** Computes Haversine distance between capture GPS and trip destination; flags `OUT_OF_GEOFENCE` when `> 150 m`.
  2. **Layer 2 — Integrity Check:** Validates allowed image MIME types, multipart size caps (5 MB file / 6 MB request), and non-empty camera capture metadata (`capture="environment"`).
  3. **Layer 3 — Multimodal Vision AI Audit:** Submits POD imagery to Gemini 2.5 Flash Vision (`GEMINI_API_KEY`) for clarity, package/waybill/signature verification, and structured verdict (`VERIFIED` | `NEEDS_REVIEW` | `REJECTED` + confidence + extracted waybill). Automatically degrades to a deterministic local image heuristic (resolution/brightness/variance analysis) when `GEMINI_API_KEY` is unset or rate-limited.

### Pillar 3 — PostGIS Real-Time Geofencing & Cold-Chain / Anti-Theft Engine
- **Spatial Geofencing (`GeofenceService`, `GeofenceSpatialDao`):**
  - Supports `HUB`, `WAREHOUSE`, `COLD_STORAGE`, and `RESTRICTED` polygon zones stored in SRID 4326.
  - When PostgreSQL provides the `postgis` extension (e.g., Neon / PostGIS image), `V6__geofences_and_cold_chain.sql` attaches a native `geometry(Polygon, 4326)` column with a `GIST` spatial index and evaluates `ST_Contains`. On plain PostgreSQL containers lacking PostGIS, evaluation transparently uses an exact ray-casting polygon fallback so CI and local tests stay green without special images.
  - Tracks state transitions per vehicle (`ENTER` / `EXIT`), calculates automatic `dwell_seconds` upon exit, and broadcasts `GEOFENCE_ENTER` / `GEOFENCE_EXIT` over `/ws/ops`.
- **Cold-Chain IoT & Anti-Theft (`ColdChainAnomalyService`):**
  - Evaluates `cargoTempCelsius`, `doorOpen`, and `fuelPercent` on incoming telemetry.
  - Fires `THERMAL_EXCURSION` if temperature leaves the `2.0°C–8.0°C` pharma compliance band, computes `timeToSpoilageMinutes`, and recommends the nearest active `COLD_STORAGE` geofence.
  - Fires critical `CARGO_THEFT_RISK` if `doorOpen == true` while outside all authorized `HUB` / `WAREHOUSE` zones.

### Pillar 4 — Voice-Controlled AI Operations Dispatcher
- **Agentic Tool Calling (`AiDispatcherService`, `POST /api/ops/ai-dispatch/command`):**
  - Protected by `ADMIN` / `DISPATCHER` RBAC. Invokes Gemini Function Calling (or a deterministic bilingual Indonesian/English intent parser fallback when `GEMINI_API_KEY` is unset/rate-limited).
  - Strictly validated internal tools:
    - `create_hazard_zone(lat, lng, radiusMeters, label)`
    - `reroute_affected_trips(hazardId)`
    - `prioritize_cold_chain_fleet()`
    - `find_rescue_vehicle(tripId)`
    - `draft_delay_notifications(minDelayMinutes)` *(PII-redacted customer SLA templates)*
    - `query_fleet_summary(filter)`
  - Every step executes real backend services and is logged in `executionTrace` (`stepIndex`, `toolName`, `category`, `arguments`, `durationMs`, `status`, `outcomeSummary`) alongside structured `mapMutation` directives (`focusLatitude`, `focusLongitude`, `highlightedVehicleIds`, `highlightedHazardId`).
- **Voice UI (`AiDispatcherPalette.tsx`):** `Ctrl+K` / Mic trigger using browser Web Speech API (`id-ID` and `en-US`), text input, and 3 one-click demo command chips.

### Pillar 5 — Global Fleet Time Machine & SHA-256 Tamper-Proof Audit Ledger
- **Cryptographic Hash-Chained Audit Ledger (`AuditService.kt`):**
  - Serialized writes guarded by `ReentrantLock` + `TransactionTemplate` chain every `audit_logs` row to the preceding `entry_hash` (seeded by 64-zero `GENESIS_HASH`).
  - Canonical digest formula:
    ```text
    canonicalPayload = "entityType={entityType}|entityId={entityId}|details={details}|actorRole={actorRole}|ipAddress={ipAddress}"
    preimage         = "{prevHash}|{timestampMillis}|{actorUsername}|{action}|{canonicalPayload}"
    entry_hash       = hex(SHA-256(UTF-8(preimage)))
    ```
  - Critical domain events explicitly tagged: `TRIP_ASSIGNED`, `HAZARD_REROUTE`, `RESCUE_DISPATCHED`, `GEOFENCE_ENTER`, `GEOFENCE_EXIT`, `THERMAL_EXCURSION`, `CARGO_THEFT_RISK`, `POD_AUDITED`.
  - `GET /api/audit/verify-chain` (`ADMIN` / `FLEET_MANAGER`) replays the entire ordered table, verifying both `prev_hash` linkage and recomputed SHA-256 digests, pinpointing `firstBrokenRecordId` if even one character or timestamp was altered in PostgreSQL.
- **Global Fleet Time-Machine Replay (`FleetReplayService`, `GET /api/ops/replay`):**
  - Returns time-bucketed multi-vehicle fleet snapshots (positions, bearings, speeds, cargo temperatures, hazards, and anomaly markers) over a selectable window (`5m` / `15m` / `1h`, capped at `maxBuckets` for bounded payloads).
  - The Web Console's `TimeMachineScrubber` switches seamlessly between `LIVE` and `REPLAY` with `Play/Pause`, `1x / 4x / 16x` playback speed, anomaly jump ticks, and synchronized 3D canvas movement.

### Pillar 6 — Buffered Telemetry Pipeline, Engineering X-Ray & Android Edge Telematics
- **Bounded Batch Ingestion (`TelemetryBatchWriter.kt`):**
  - Uses an in-memory bounded `ArrayBlockingQueue` (default capacity `10,000` entries; up to `2,000` rows per drain) to decouple incoming GPS bursts from PostgreSQL writes.
  - Background scheduler flushes every **3 seconds** via batched `saveAll()`. Drops excess entries cleanly under extreme backpressure while incrementing `flow.telemetry.pings.dropped`.
  - Read-your-writes helper (`pendingLocationsForTrip`) merges unflushed entries into immediate route queries.
  - Transient DB errors re-offer rows back to the bounded queue to avoid silent data loss.
- **Engineering X-Ray Observability (`XrayObservabilityController`, `GET /api/ops/xray/metrics`):**
  - Admin-only `1Hz` Server-Sent Events (`text/event-stream`) stream authenticated via `Authorization: Bearer` headers (using `fetch` + `ReadableStream`, never leaking JWTs into query strings), with automatic snapshot polling fallback (`/api/ops/xray/snapshot`).
  - Nginx disables response buffering (`proxy_buffering off`, `X-Accel-Buffering: no`) specifically for `/api/ops/xray/metrics`.
  - Includes a free-tier-safe bounded burst trigger (`POST /api/ops/xray/burst-test`) injecting 600 synthetic pings (`200 vehicles × 3 ticks`) and flushing them as a single compressed batch.
  - Micrometer / Prometheus metrics (`/actuator/prometheus`, `ADMIN` only):
    - `flow.telemetry.pings.received`
    - `flow.telemetry.pings.dropped`
    - `flow.telemetry.db.batches.written`
    - `flow.telemetry.buffer.size`
    - `flow.ws.sessions.active`
    - `flow.api.latency.p95`
    - `flow.ratelimit.rejected`
- **Android Edge Telematics (`DrivingSafetyMonitor.kt` + Room + WorkManager):**
  - `LocationService` runs as an Android Foreground Service with Android 13–15+ location & notification permission flows.
  - `DrivingSafetyMonitor` subscribes to `SensorManager` (`TYPE_LINEAR_ACCELERATION`) paired with GPS speed deltas to detect **harsh braking**, **rapid acceleration**, and **overspeeding** locally on-device.
  - Offline mutations and telemetry deltas are persisted in **Room** (`FlowDatabase`) and synced by **WorkManager** (`SyncWorker` with `NetworkType.CONNECTED`) carrying `Idempotency-Key` headers recorded in `telemetry_idempotency_keys` so retries never double-count driver safety events.

---

## 3. Database Schema & Flyway Migration Timeline

All schema changes are strictly additive, forward-only Flyway migrations (`spring.jpa.hibernate.ddl-auto=validate` enforced in `prod`):

| Version | File | Scope |
| :--- | :--- | :--- |
| `V1` | `V1__baseline.sql` | Core `users`, `vehicles`, `trips` baseline tables and constraints |
| `V2` | `V2__trip_location_history.sql` | `trip_locations` historical GPS breadcrumbs & indexes |
| `V3` | `V3__production_backend_features.sql` | Refresh tokens, `trip_pods`, `trip_issues`, `vehicle_maintenance_logs`, `audit_logs` |
| `V4` | `V4__public_tracking_and_simulator_metadata.sql` | Expiring `tracking_token` on `trips`, unique `idempotency_key` on `trip_locations` |
| `V5` | `V5__pod_verifications.sql` | `pod_verifications` table for 3-layer anti-fraud POD audit outcomes |
| `V6` | `V6__geofences_and_cold_chain.sql` | Conditional PostGIS extension, `geofences` (SRID 4326 + GIST), `geofence_events`, cold-chain columns on `trip_locations` |
| `V7` | `V7__audit_log_hash_chain.sql` | `prev_hash` / `entry_hash` (`VARCHAR(64)`) + deterministic SHA-256 backfill for legacy rows |
| `V8` | `V8__driver_safety_telematics.sql` | `driver_safety_profiles` & `telemetry_idempotency_keys` for edge telematics |

---

## 4. Security Architecture & Boundaries

| Control | Implementation |
| :--- | :--- |
| **Authentication** | Stateless JWT access tokens (`15m` default) + rotated persisted refresh tokens (`7d` default) with single-device & all-device revocation on logout |
| **RBAC Enforcement** | Explicit `@PreAuthorize` checks across every controller for `ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, and `DRIVER` (drivers scoped strictly to own trips) |
| **WebSocket Auth** | Single-use short-lived tickets (`POST /api/auth/ws-ticket`, `30s` TTL) exchanged on `/ws/ops` handshake; long-lived JWTs never appear in WS URLs |
| **Ephemeral Links** | HMAC-signed 30-minute tokens for `/driver-live/:token`; unguessable expiring tokens (168h default) for `/track/:token` |
| **Rate Limiting** | Token-bucket `RateLimitFilter` inside Spring Security filter chain (preserving CORS on `429` + `Retry-After` / `X-RateLimit-*` headers) protecting `/api/auth/*`, `/api/public/*`, `/api/driver-bridge/live/*`, `/api/health`, plus per-user login & WS ticket limits |
| **Fail-Fast Production Profile** | `ProductionConfigValidator` (`@Profile("prod")`) aborts startup if `DB_*`, `JWT_SECRET` (`>= 32` bytes, no placeholder words), CORS/WS origin allowlists (no `*` wildcards) are missing, or if `FLOW_BOOTSTRAP_ADMIN_*` static credentials are set |
| **Actuator & OpenAPI** | `/actuator/health` public for probes; `/actuator/metrics` & `/actuator/prometheus` restricted to `ADMIN`; Swagger/OpenAPI disabled by default in `prod` (`OPENAPI_ENABLED=false`) |
| **Android Release Hardening** | `verifyReleaseApiBaseUrl` Gradle task enforces non-placeholder `https://` API URL; R8 minification (`isMinifyEnabled = true`) & resource shrinking (`isShrinkResources = true`) |

---

## 5. Free-Tier Resilience & Deterministic Fallback Matrix

| Dependency | Timeout / Limit | Automatic Fallback |
| :--- | :--- | :--- |
| **OSRM Routing** | 4,000 ms timeout + in-memory cache | Deterministic multi-waypoint polyline interpolation along Indonesian corridors |
| **Gemini Vision API** | Optional `GEMINI_API_KEY` | Deterministic local image resolution/brightness/variance heuristic auditor |
| **Gemini Function Calling** | Optional `GEMINI_API_KEY` | Deterministic bilingual Indonesian/English intent parser calling the same RBAC backend tools |
| **PostGIS Extension** | Checked at migration & runtime | Pure-JVM ray-casting polygon containment fallback |
| **Hardware WebGL** | Pre-mount `detectWebGLCapability()` + `ErrorBoundary` | `MapFallback2D` SVG coordinate radar & interactive telemetry list |
| **OpenFreeMap Vector Style** | `map.on('error')` fallback hook | Standard OpenStreetMap raster tiles (`tile.openstreetmap.org`) |
| **X-Ray 1Hz SSE Stream** | Auto-catch disconnect / proxy abort | 2-second snapshot polling fallback (`/api/ops/xray/snapshot`) |
| **Web Speech API** | Feature-detected `SpeechRecognition` | Text command bar + 3 one-click example command chips |
