# FLOW — System Architecture (`v2.2.0`)

FLOW is a full-stack fleet dispatch and driver telemetry platform centered on an **offline-first native Android Driver App** (`Kotlin` + `Jetpack Compose`), backed by a **Spring Boot 4 / Kotlin** API (`PostgreSQL 17` + `PostGIS 3.5`) and a **React 19 + MapLibre GL** Web Operations Console.

## 1. High-Level Topology

```mermaid
flowchart TB
    subgraph Mobile["Android Driver App (Primary Field Client)"]
        UI["Jetpack Compose Material 3 + Hilt DI + Theme Tokens"]
        GPS["Foreground LocationService (FusedLocationProvider + Stale Fix Filter)"]
        Safe["DrivingSafetyMonitor (SensorManager + 5-20s GPS Speed Delta)"]
        Queue["Room Offline Queue (OfflineActionEntity) + WorkManager SyncWorker"]
        Net["Retrofit 3 + OkHttp 5 (Keystore SessionStore + Synchronized TokenAuthenticator)"]
        POD["PodImageCompressor (ImageDecoder/EXIF -> <= 1 MB JPEG)"]
    end

    subgraph Web["Web Operations Console & Customer Link"]
        Console["React 19 + TS + TanStack Query + Zustand + Native MapLibre GL"]
        Track["Public Tracking Page (/track/:token, zero login, zero driver PII)"]
    end

    subgraph Backend["Spring Boot 4 Backend (Kotlin 2.2 / Java 21)"]
        Sec["Spring Security (JWT Rotation, RBAC, RateLimitFilter, WS Tickets)"]
        Trips["TripService · VehicleController · DashboardController · DriverController"]
        Batch["TelemetryBatchWriter (Bounded Queue + JdbcTemplate.batchUpdate)"]
        Geo["GeofenceService (PostGIS ST_Contains + JVM Ray-Casting Fallback)"]
        Safety["DriverSafetyService (Idempotent Safety Scoring + Scheduled Pruning)"]
        PodAudit["PodVerificationService (MIME/Size Integrity + Optional Gemini Vision)"]
        Audit["AuditService (REQUIRES_NEW + Advisory Lock SHA-256 Ledger)"]
        WS["OpsEventBroadcaster (/ws/ops)"]
    end

    subgraph Data["Storage"]
        PG[("PostgreSQL 17 + PostGIS 3.5 (Flyway V1-V9)")]
        FS[("POD Media Volume")]
    end

    UI --> GPS --> Safe
    UI --> POD
    GPS --> Queue --> Net
    Net -->|"HTTPS + Bearer JWT + Idempotency-Key"| Sec
    Console -->|"HTTPS + WSS (/ws/ops via single-use ticket)"| Sec
    Track -->|"GET /api/public/track/{token}"| Sec

    Sec --> Trips
    Sec --> Geo
    Sec --> Safety
    Sec --> Audit
    Trips --> Batch -->|"JDBC batchUpdate every 3s"| PG
    Trips --> PodAudit --> FS
    Trips --> Geo --> PG
    Trips --> Safety --> PG
    Trips --> Audit --> PG
    Trips -->|"afterCommit"| WS
```

## 2. Android Driver App Offline-First Flow

1. **Foreground Location & Edge Telematics:**
   - `LocationService` runs as a foreground service (`location` type) collecting GPS fixes via `FusedLocationProviderClient`, filtering out stale (`> 60s`) or low-accuracy (`> 100m`) cached fixes and safely re-crediting safety deltas if a ping fails before enqueue.
   - `DrivingSafetyMonitor` subscribes to `Sensor.TYPE_LINEAR_ACCELERATION` and feeds accelerometer samples plus GPS speed deltas (supporting both rapid 0.5–5s and realistic 5–20s FusedLocation intervals) into the pure-JVM `DrivingSafetyEngine` (formula aligned 1:1 with backend `DriverSafetyService`). Counters reset whenever a new trip starts.
2. **Durable Local Queue (`Room` + `WorkManager`):**
   - Before attempting a direct online call, `TripRepository` checks `offlineQueue.hasPendingForTrip(tripId)` so newly emitted pings or completions never jump ahead of queued actions.
   - Trip transitions (`START`, `COMPLETE`) and GPS telemetry pings (`LOCATION` with `recordedAtIso`, safety deltas, and a UUID `idempotencyKey`) are persisted to `offline_actions` (`OfflineActionEntity`). Repeated `START`/`COMPLETE` taps preserve the earliest queued row rather than pushing it behind `LOCATION` pings.
   - `OfflineSyncScheduler` enqueues a network-constrained `SyncWorker` (`HiltWorker`, `ExistingWorkPolicy.KEEP`).
   - `OfflineSyncProcessor` runs under a `Mutex`, replays actions in strict creation order with **per-trip FIFO blocking** (`blockedTripIds`), and drops poison items once `attempts >= 10` (`MAX_RETRY_ATTEMPTS`).
   - `SyncPolicy` maps HTTP statuses deterministically: `401` clears auth and retains queued actions until re-login; `5xx`/`429` retries with backoff; permanent `4xx` drops the invalid action. Switching accounts or logging out cancels sync work and clears both the Room queue and cached trips.
3. **Encrypted Session & Concurrency-Safe Token Rotation:**
   - `SessionStore` encrypts access and refresh tokens via Android Keystore AES-256-GCM (`TokenCrypto`) and isolates `cachedTrips` in a separate Preferences DataStore (`flow_trips_cache`) so 15-second GPS updates do not rewrite session credentials.
   - When concurrent requests receive `401 Unauthorized`, `TokenAuthenticator` coordinates via `synchronized(refreshLock)` so only one `/api/auth/refresh` call executes, clearing credentials on `400`/`401`/`403` and surviving malformed JSON responses.
4. **POD Compression (`PodImageCompressor`):**
   - Hilt-injected `PodImageCompressor` copies camera/gallery URIs into an app-private cache directory, decodes with `ImageDecoder` (API 28+) or `BitmapFactory` + `ExifInterface` orientation correction (API 26–27), caps dimensions at `1280px` using `Bitmap.scale`, iteratively compresses JPEG output to `<= 1 MB`, and cleans up temporary camera files.

## 3. Backend Core Subsystems

- **Schema Management:** Flyway migrations `V1` through `V9` govern users, refresh tokens, vehicles, maintenance logs, trips (including `idx_trips_vehicle_plate`), location history, PODs, issues, audit logs (`prev_hash`/`entry_hash`), geofences (PostGIS `SRID 4326` + GIST index), and driver safety telemetry (`idempotency_keys` + foreign keys to `users` and `trips`). `application-prod.properties` enforces `spring.jpa.hibernate.ddl-auto=validate`.
- **Transactional Concurrency & Real Batch Telemetry:**
  - `TripService`, `VehicleController`, `AuthService`, and `DriverSafetyService` acquire pessimistic row locks (`PESSIMISTIC_WRITE`) on mutable entities and execute WebSocket broadcasts, cache invalidations, and telemetry enqueues strictly in `TransactionSynchronization.afterCommit`.
  - `TelemetryBatchWriter` buffers GPS pings in a bounded `ArrayBlockingQueue` (`10,000` capacity) and flushes via **`JdbcTemplate.batchUpdate()`** (chunk size 200) every 3 seconds, isolating per-row integrity errors so one bad row never becomes a poison pill. An `inFlight` volatile snapshot eliminates any read-your-writes gap on `/locations`, `/route`, and `/api/public/track/{token}`.
- **POD Audit Pipeline (`PodVerificationService`):**
  - Runs MIME/magic-byte and file-size validation plus optional Gemini Vision HTTP inspection **outside** `@Transactional`, persisting results atomically afterwards and deleting replaced photos only after DB commit.
- **Security Controls:**
  - Stateless JWT access tokens (`15m`) + pessimistically locked rotated refresh tokens (`7d`) with family reuse detection.
  - Single-use `30s` WebSocket tickets (`POST /api/auth/ws-ticket`).
  - Bounded TTL/LRU `InMemoryRateLimiter` covering auth (`IP + username` login key), public tracking, WS ticket issuance, telemetry ingestion, POD uploads, and audit chain verification.
  - OpenAPI/Swagger disabled by default (`OPENAPI_ENABLED=false`).
  - Fail-fast `ProductionConfigValidator` under `SPRING_PROFILES_ACTIVE=prod`.
  - SHA-256 hash-chained `audit_logs` serialized via `ReentrantLock` + `PROPAGATION_REQUIRES_NEW` + PostgreSQL `pg_advisory_xact_lock`, verified via keyset-paginated `GET /api/audit/verify-chain`.
  - Formula-injection neutralization (`=`, `+`, `-`, `@`) on trip CSV exports.

## 4. Web Operations Console

- Built with React 19, TypeScript, Vite, Tailwind CSS 4, TanStack Query, Zustand, and native **MapLibre GL JS** GeoJSON sources/layers (OpenFreeMap Positron vector tiles with automatic OSM raster fallback and a WebGL-free 2D SVG fallback via `MapFallback2D`).
- Single stable WebSocket connection (`useOpsWebSocket` + `OpsWebSocketClient`), non-thrashing `RoutePlaybackMap`, automatic tracking-token renewal before opening `/track/:token`, CSP & hardened headers (`vercel.json`, `nginx.conf`), `VITE_DEMO_MODE`-gated demo login buttons, and explicit loading/empty/error states across every console view.
- Public customer tracking (`/track/:token`) uses expiring tokens, handles missing/broken POD image fallbacks gracefully, and exposes only sanitized shipment progress without driver PII.
