# FLOW — System Architecture (`v3.0.0`)

FLOW is a full-stack fleet dispatch and driver telemetry platform centered on an **offline-first native Android Driver App** (`Kotlin` + `Jetpack Compose`), backed by a **Spring Boot 4 / Kotlin** API (`PostgreSQL 17` + `PostGIS 3.5`) and a **React 19 + TypeScript + Three.js + MapLibre GL** Web Operations Console.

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

    subgraph Web["Web Operations Console, 3D Tour & Customer Link"]
        Tour["Interactive 3D Truck Tour (/, Three.js 0.188 WebGL2 + Still Fallback)"]
        Console["React 19 + TS + TanStack Query + Zustand + Native MapLibre GL"]
        Demo["Isolated In-Memory Demo (/demo & /demo/track/4, Zero API/WS)"]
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

## 4. Web Operations Console & Interactive 3D Tour

- **Interactive 3D Product Tour (`web/src/features/tour/`):** Five-chapter scroll-driven Three.js `0.188.0` WebGL2 scene (`Tour.tsx`, `studio.ts`, `truck.ts`, `tractor.ts`, `cabin.ts`, `lighting.ts`, `timeline.ts`) showcasing vehicle `B 9204 FLW` with rotatable truck inspection, interactive cab interior view, 30-second guided playback, synchronized daylight/night lighting, and immediate static-image fallback (`flow-hero.webp`, `stage-1..4.webp`) when `prefers-reduced-motion` is active or WebGL2 is unavailable.
- **Operations Console (`web/src/Workspace.tsx`):** Built with React 19, TypeScript, Vite 6, Tailwind CSS 4, TanStack Query, Zustand, and native **MapLibre GL JS** GeoJSON sources/layers (OpenFreeMap Positron vector tiles with automatic OSM raster fallback and a WebGL-free 2D SVG fallback via `MapFallback2D`). Includes `Ctrl+K` / `Cmd+K` quick find (`QuickFind.tsx`), printable consignment waybills (`Waybill.tsx`), role-scoped dashboard queries and account-isolated query cache, single stable WebSocket connection (`useOpsWebSocket` + `OpsWebSocketClient`), non-thrashing `RoutePlaybackMap`, persistent dark/light theme synchronization across tabs (`lib/theme.ts`), CSP & hardened headers (`vercel.json`, `nginx.conf`), and `VITE_DEMO_MODE`-gated demo login buttons.
- **Isolated Web Demo (`web/src/demo/`):** `/demo` and `/demo/track/4` operate against an in-memory fixture without initiating authenticated API requests or WebSocket connections, guaranteeing a reliable zero-login evaluation path.
- **Public Customer Tracking (`/track/:token`):** Uses expiring tokens with auto-renewal checks, handles missing/broken POD image fallbacks gracefully, and exposes only sanitized shipment progress without driver PII.

## 5. Implementation Reference

> Moved from the README in v2.2.1 so the README stays short. File links are relative to the repository root.

### 5.1 Android Driver App

| Concern | Implementation | Key Files |
| :--- | :--- | :--- |
| **UI & State Management** | Jetpack Compose Material 3 with centralized design tokens (`ui/Theme.kt`), modular screen components, MVVM + Unidirectional Data Flow (`StateFlow`), Hilt DI (`@HiltAndroidApp`, `@HiltViewModel`, `@HiltWorker`) | [`FlowViewModel.kt`](../android/app/src/main/java/com/aldxynnn/flow/FlowViewModel.kt), [`ui/Theme.kt`](../android/app/src/main/java/com/aldxynnn/flow/ui/Theme.kt), [`core/di/`](../android/app/src/main/java/com/aldxynnn/flow/core/di) |
| **Offline-First Queue & Sync** | Room (`OfflineActionEntity` / `OfflineActionDao`, tested `MIGRATION_1_2`) + WorkManager (`SyncWorker`). Checks pending queue per-`tripId` before direct API calls, replays `START`, `LOCATION` (with `recordedAt` & `Idempotency-Key`), and `COMPLETE` under a `Mutex` with per-trip FIFO blocking and a retry circuit breaker (`MAX_RETRY_ATTEMPTS = 10`) | [`TripRepository.kt`](../android/app/src/main/java/com/aldxynnn/flow/core/data/TripRepository.kt), [`OfflineSyncProcessor.kt`](../android/app/src/main/java/com/aldxynnn/flow/core/work/OfflineSyncProcessor.kt), [`OfflineQueueStore.kt`](../android/app/src/main/java/com/aldxynnn/flow/core/local/OfflineQueueStore.kt) |
| **Auth, Keystore & Token Rotation** | Android Keystore AES-256-GCM encrypted token storage (`TokenCrypto` + `SessionStore`), isolated trip cache cleared on logout/account switch, and OkHttp `TokenAuthenticator` with double-checked locking (`refreshLock`) so concurrent `401` responses trigger only one refresh call | [`TokenCrypto.kt`](../android/app/src/main/java/com/aldxynnn/flow/core/session/TokenCrypto.kt), [`SessionStore.kt`](../android/app/src/main/java/com/aldxynnn/flow/core/session/SessionStore.kt), [`TokenAuthenticator.kt`](../android/app/src/main/java/com/aldxynnn/flow/core/network/TokenAuthenticator.kt) |
| **Foreground GPS Service** | Foreground `LocationService` (`FusedLocationProviderClient`) with stale/inaccurate fix filtering (`<= 60s` age, `<= 100m` accuracy), safe delta re-crediting on failure, and Android 13–15 notification/location rationale flow | [`LocationService.kt`](../android/app/src/main/java/com/aldxynnn/flow/core/location/LocationService.kt), [`LocationPermissionHelper.kt`](../android/app/src/main/java/com/aldxynnn/flow/core/permissions/LocationPermissionHelper.kt) |
| **On-Device Safety Telemetry** | `DrivingSafetyMonitor` subscribes to `Sensor.TYPE_LINEAR_ACCELERATION` and feeds accelerometer magnitudes + realistic 5–20s GPS speed deltas into a pure-JVM `DrivingSafetyEngine` (formula aligned 1:1 with backend `DriverSafetyService`) | [`DrivingSafetyMonitor.kt`](../android/app/src/main/java/com/aldxynnn/flow/core/location/DrivingSafetyMonitor.kt) |
| **POD Image Compression** | Hilt-injected `PodImageCompressor` decodes via `ImageDecoder` (API 28+) or `BitmapFactory` + `ExifInterface` orientation correction (API 26–27), caps dimensions at `1280px`, iteratively compresses JPEG output to `<= 1 MB`, and cleans up temporary camera files | [`PodImageCompressor.kt`](../android/app/src/main/java/com/aldxynnn/flow/core/media/PodImageCompressor.kt) |
| **Release Build Hardening** | Gradle `verifyReleaseApiBaseUrl` fails release builds if `FLOW_RELEASE_API_BASE_URL` is non-HTTPS, targets `localhost`/`127.0.0.1`/`10.0.2.2`, or remains at the placeholder; reproducible release signing via gitignored `android/keystore.properties` or `FLOW_RELEASE_*` variables (`FLOW_REQUIRE_RELEASE_SIGNING=true` fails closed); `ACCESS_LOCAL_NETWORK` scoped to `src/debug/AndroidManifest.xml`; `TripMapCard` WebView logs gated by `BuildConfig.DEBUG`; `BuildConfig.DEMO_MODE` defaults to `false` in release; R8 minification, resource shrinking, and `dataExtractionRules` enabled | [`android/app/build.gradle.kts`](../android/app/build.gradle.kts), [`AndroidManifest.xml`](../android/app/src/main/AndroidManifest.xml), [`keystore.properties.example`](../android/keystore.properties.example) |

### 5.2 Backend Capabilities

- **Trip & Dispatch Lifecycle (`TripService`, `VehicleController`):** Create, assign, start, track, complete, or cancel trips with pessimistic row locks (`findForUpdateById`, `findForUpdateByPlateNumber`) so vehicles cannot be double-booked and concurrent transitions stay consistent. WebSocket broadcasts and cache invalidations fire in `afterCommit`.
- **Real JDBC Batched Telemetry (`TelemetryBatchWriter`):** Incoming GPS pings enqueue in `afterCommit` into a bounded `ArrayBlockingQueue` (`10,000` capacity) and flush to PostgreSQL every 3 seconds via **`JdbcTemplate.batchUpdate()`** (batch size 200) with per-row poison-pill isolation. Reads on `/api/trips/{id}/locations`, `/route`, and `/api/public/track/{token}` merge both queued and `inFlight` points with persisted rows so there is no read-your-writes gap.
- **PostGIS Geofencing (`GeofenceService`, `PostGisGeofenceSpatialDao`):** SRID 4326 polygon geofences (`HUB`, `WAREHOUSE`, `COLD_STORAGE`, `RESTRICTED`) evaluated via real PostGIS `ST_Contains` (with GIST spatial index and pure-JVM ray-casting fallback on plain PostgreSQL). Tracks enter/exit transitions, dwell seconds, and automatically clears occupancy on trip completion/cancellation.
- **Honest 2-Layer POD Verification (`PodVerificationService`, `PodVisionAuditService`):** Validates file MIME type/magic bytes and size limits, then runs optional Gemini Vision inspection **outside** `@Transactional` with a documented deterministic local fallback when `GEMINI_API_KEY` is unset. Old photos are deleted only after DB commit.
- **Web Operations Console (`web/`):** Native MapLibre GL GeoJSON fleet map (with automatic OSM raster and WebGL-free 2D SVG fallback, zero `@deck.gl` bloat — main app bundle ~149 kB), geofence polygon manager, non-thrashing trip route playback, POD viewer, driver safety leaderboard, vehicle maintenance logs, formula-safe CSV export aligned with preview filters, RBAC user management, and read-only customer tracking links (`/track/:token`, zero driver PII).

### 5.3 Security Details

- **JWT Access + Refresh Rotation with Reuse Detection:** Short-lived access tokens (`15m`) paired with pessimistically locked (`PESSIMISTIC_WRITE`), rotated refresh tokens (`7d`). Replaying an already-rotated refresh token revokes the entire token family and records an `AUTH_REFRESH_REUSE_DETECTED` audit entry.
- **Role-Based Access Control (`ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, `DRIVER`):** Enforced via `@PreAuthorize` on controllers and driver ownership checks in `TripService`.
- **Single-Use WebSocket Tickets:** Browser sessions exchange their Bearer token for a 30-second single-use ticket (`POST /api/auth/ws-ticket`) before upgrading `/ws/ops`, avoiding long-lived JWTs in URLs or proxy logs.
- **Tamper-Evident SHA-256 Audit Ledger (`V7`):** Audit records execute inside `PROPAGATION_REQUIRES_NEW` with a PostgreSQL transaction advisory lock (`pg_advisory_xact_lock`) so concurrent transactions or rollbacks cannot fork the hash chain. `GET /api/audit/verify-chain` scans via keyset pagination (500 rows/page) and reports `firstBrokenRecordId` on tampering.
- **Rate Limiting & Hardened Headers:** Bounded TTL/LRU `InMemoryRateLimiter` protects auth (`IP + username` keyed login buckets to prevent single-user DoS lockout), public tracking, WS ticket issuance, telemetry ingestion, POD uploads, and audit verification. Swagger/OpenAPI is **disabled by default** (`OPENAPI_ENABLED=false`). Web builds enforce `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: SAMEORIGIN`, and `Referrer-Policy`, and gate demo login buttons behind `VITE_DEMO_MODE=true`.
- **Fail-Fast Production Configuration (`ProductionConfigValidator`):** Under `SPRING_PROFILES_ACTIVE=prod`, boot fails if `DB_*`, `JWT_SECRET` (`>= 32` bytes, non-placeholder), or explicit non-wildcard CORS/WS allowlists are missing, or if static `FLOW_BOOTSTRAP_ADMIN_*` credentials are configured. `spring.jpa.hibernate.ddl-auto=validate` is enforced across `V1`–`V9`.

### 5.4 Architecture Decisions & Trade-offs

1. **Room + WorkManager queue with per-trip FIFO blocking instead of direct Retrofit retries:**
   - *Why:* Mobile drivers lose signal inside basements, toll tunnels, and rural corridors. Dropping requests loses route history or breaks `START -> LOCATION -> COMPLETE` state transitions.
   - *Trade-off:* Adds local schema/migration maintenance (`FlowDatabase`, verified via Robolectric `MIGRATION_1_2` test) and requires idempotency keys on the backend (`V8`) so retries never double-count driving safety events.
2. **Pure-JVM `DrivingSafetyEngine` separated from Android `SensorManager`:**
   - *Why:* Enables deterministic unit testing of harsh-braking, rapid-acceleration, overspeed, and cooldown rules on the JVM without physical hardware.
   - *Trade-off:* Assumes phone mount orientation roughly aligns longitudinal braking/acceleration with the Y axis; free-moving phones in pockets can produce noisy readings.
3. **In-memory `ArrayBlockingQueue` + `JdbcTemplate.batchUpdate()` instead of Kafka/Redis Streams:**
   - *Why:* Keeps deployment runnable on a single Railway container + PostgreSQL database while executing true JDBC batch inserts every 3 seconds.
   - *Trade-off:* Buffered pings not yet flushed (up to 3 seconds) are lost on an unclean JVM crash (`SIGKILL`), though graceful `SIGTERM` triggers `@PreDestroy` flush.
4. **In-memory `RateLimitFilter` and WebSocket broadcaster instead of Redis:**
   - *Why:* Avoids an extra infrastructure dependency for a single-instance deployment.
   - *Trade-off:* Rate-limit buckets and `/ws/ops` broadcasts are instance-local; horizontal scaling beyond 1 backend replica requires moving both to Redis/PubSub.
5. **Additive Flyway migrations (`V1`–`V9`) across releases:**
   - *Why:* Live databases validate Flyway checksums on startup; keeping `V1`–`V8` immutable and adding `V9` (vehicle plate index + orphan-safe foreign keys on driver safety tables) preserves zero-downtime upgrade safety.
