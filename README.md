# FLOW — Offline-First Android Driver & Fleet Dispatch Platform

FLOW is a three-tier fleet operations platform centered on a **native Android Driver App** (`Kotlin`, `Jetpack Compose`, `Hilt`, `Room`, `WorkManager`, `OkHttp`) backed by a **Spring Boot 4 / Kotlin** API (`PostgreSQL 17` + `PostGIS 3.5`) and a **React 19 + MapLibre GL** Web Operations Console.

[![FLOW CI](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml/badge.svg)](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml)
[![Android](https://img.shields.io/badge/Android-Kotlin%20%7C%20Compose%20%7C%20Hilt%20%7C%20Room-3DDC84?logo=android&logoColor=white)](android)
[![Backend](https://img.shields.io/badge/Backend-Kotlin%202.2%20%7C%20Spring%20Boot%204-7F52FF?logo=kotlin&logoColor=white)](backend/flow-backend)
[![Web](https://img.shields.io/badge/Web-React%2019%20%7C%20TypeScript%20%7C%20MapLibre-0284C7?logo=react&logoColor=white)](web)
[![Database](https://img.shields.io/badge/DB-PostgreSQL%2017%20%7C%20PostGIS%203.5-336791?logo=postgresql&logoColor=white)](backend/flow-backend/src/main/resources/db/migration)
[![Release](https://img.shields.io/badge/Release-v2.2.0-112F25)](RELEASE-NOTES.md)
[![License](https://img.shields.io/badge/License-MIT-475569)](LICENSE)

- **Live Web Operations Console:** [https://flow-fleet-operations.vercel.app](https://flow-fleet-operations.vercel.app)
- **Live Backend Health Check:** [https://flow-production-6d55181e.up.railway.app/api/health](https://flow-production-6d55181e.up.railway.app/api/health)
- **Android APK (`v2.2.0`):** Available on [GitHub Releases](https://github.com/aldxynnn/FLOW/releases/tag/v2.2.0) *(demo driver account: `demo_driver` / `FlowDemo!2026`; first request may take ~30s if the free-tier backend is waking from idle)*

---

## Android Driver App (Primary Client)

The Android application in [`android/`](android/) is designed for field drivers operating across intermittent mobile networks. Rather than assuming continuous connectivity, trip state changes and telemetry are persisted locally and synchronized asynchronously with strict per-trip FIFO ordering and idempotent retries.

### Core Mobile Architecture

| Concern | Implementation | Key Files |
| :--- | :--- | :--- |
| **UI & State Management** | Jetpack Compose Material 3 with centralized design tokens (`ui/Theme.kt`), modular screen components, MVVM + Unidirectional Data Flow (`StateFlow`), Hilt DI (`@HiltAndroidApp`, `@HiltViewModel`, `@HiltWorker`) | [`FlowViewModel.kt`](android/app/src/main/java/com/aldxynnn/flow/FlowViewModel.kt), [`ui/Theme.kt`](android/app/src/main/java/com/aldxynnn/flow/ui/Theme.kt), [`core/di/`](android/app/src/main/java/com/aldxynnn/flow/core/di) |
| **Offline-First Queue & Sync** | Room (`OfflineActionEntity` / `OfflineActionDao`, tested `MIGRATION_1_2`) + WorkManager (`SyncWorker`). Checks pending queue per-`tripId` before direct API calls, replays `START`, `LOCATION` (with `recordedAt` & `Idempotency-Key`), and `COMPLETE` under a `Mutex` with per-trip FIFO blocking and a retry circuit breaker (`MAX_RETRY_ATTEMPTS = 10`) | [`TripRepository.kt`](android/app/src/main/java/com/aldxynnn/flow/core/data/TripRepository.kt), [`OfflineSyncProcessor.kt`](android/app/src/main/java/com/aldxynnn/flow/core/work/OfflineSyncProcessor.kt), [`OfflineQueueStore.kt`](android/app/src/main/java/com/aldxynnn/flow/core/local/OfflineQueueStore.kt) |
| **Auth, Keystore & Token Rotation** | Android Keystore AES-256-GCM encrypted token storage (`TokenCrypto` + `SessionStore`), isolated trip cache cleared on logout/account switch, and OkHttp `TokenAuthenticator` with double-checked locking (`refreshLock`) so concurrent `401` responses trigger only one refresh call | [`TokenCrypto.kt`](android/app/src/main/java/com/aldxynnn/flow/core/session/TokenCrypto.kt), [`SessionStore.kt`](android/app/src/main/java/com/aldxynnn/flow/core/session/SessionStore.kt), [`TokenAuthenticator.kt`](android/app/src/main/java/com/aldxynnn/flow/core/network/TokenAuthenticator.kt) |
| **Foreground GPS Service** | Foreground `LocationService` (`FusedLocationProviderClient`) with stale/inaccurate fix filtering (`<= 60s` age, `<= 100m` accuracy), safe delta re-crediting on failure, and Android 13–15 notification/location rationale flow | [`LocationService.kt`](android/app/src/main/java/com/aldxynnn/flow/core/location/LocationService.kt), [`LocationPermissionHelper.kt`](android/app/src/main/java/com/aldxynnn/flow/core/permissions/LocationPermissionHelper.kt) |
| **On-Device Safety Telemetry** | `DrivingSafetyMonitor` subscribes to `Sensor.TYPE_LINEAR_ACCELERATION` and feeds accelerometer magnitudes + realistic 5–20s GPS speed deltas into a pure-JVM `DrivingSafetyEngine` (formula aligned 1:1 with backend `DriverSafetyService`) | [`DrivingSafetyMonitor.kt`](android/app/src/main/java/com/aldxynnn/flow/core/location/DrivingSafetyMonitor.kt) |
| **POD Image Compression** | Hilt-injected `PodImageCompressor` decodes via `ImageDecoder` (API 28+) or `BitmapFactory` + `ExifInterface` orientation correction (API 26–27), caps dimensions at `1280px`, iteratively compresses JPEG output to `<= 1 MB`, and cleans up temporary camera files | [`PodImageCompressor.kt`](android/app/src/main/java/com/aldxynnn/flow/core/media/PodImageCompressor.kt) |
| **Release Build Hardening** | Gradle `verifyReleaseApiBaseUrl` fails release builds if `FLOW_RELEASE_API_BASE_URL` is non-HTTPS or left at the placeholder; `BuildConfig.DEMO_MODE` defaults to `false` in release; R8 minification, resource shrinking, and `dataExtractionRules` enabled | [`android/app/build.gradle.kts`](android/app/build.gradle.kts), [`AndroidManifest.xml`](android/app/src/main/AndroidManifest.xml) |

### Android Offline Sync Flow

```mermaid
sequenceDiagram
    participant Driver as Driver UI / LocationService
    participant Sensor as DrivingSafetyMonitor
    participant Repo as TripRepository
    participant Room as Room (offline_actions)
    participant WM as WorkManager (SyncWorker)
    participant Auth as OkHttp TokenAuthenticator
    participant API as Spring Boot API

    Driver->>Sensor: Collect GPS + linear acceleration
    Driver->>Repo: Start / Location / Complete
    alt Pending queue exists for tripId OR offline/5xx/429
        Repo->>Room: Append action with recordedAt + UUID Idempotency-Key
        Room->>WM: Schedule CONNECTED sync work (ExistingWorkPolicy.KEEP)
    else Online & queue clear
        Repo->>API: Direct authenticated request
    end
    WM->>Room: Read queued actions ordered by id under Mutex
    WM->>API: POST /api/trips/{id}/location (Bearer JWT + Idempotency-Key)
    alt Access token expired (401)
        API-->>Auth: 401 Unauthorized
        Auth->>API: Single synchronized POST /api/auth/refresh
        API-->>Auth: Rotated access + refresh tokens
        Auth->>API: Retry original request with new Bearer token
    end
    alt 200 OK
        API-->>WM: Updated trip state
        WM->>Room: Update cached trip & delete completed action
    else IOException / 5xx / 429
        WM->>Room: Increment attempts & block subsequent actions for same tripId
    else Permanent 4xx or attempts >= 10
        WM->>Room: Drop invalid/poison action
    end
```

### Android Driver App Screenshots

| Driver Trip List | Live Map & Foreground GPS | Proof of Delivery & Issue Reporting |
| :---: | :---: | :---: |
| ![Android Driver Trip List](docs/screenshots/android-driver-trips.png) | ![Android Live Map & GPS Tracking](docs/screenshots/android-active-trip.png) | ![Android Proof of Delivery & Trip Issues](docs/screenshots/android-pod.png) |
| *Assigned, in-progress, and completed driver trips* | *Foreground GPS tracking with MapLibre OSM view* | *Compressed POD photo upload and field issue reporting* |

---

## System Architecture (Backend & Web Console)

```mermaid
flowchart TB
    Android["Android Driver App (Kotlin, Compose, Hilt, Room, WorkManager)"]
    Web["Web Operations Console (React 19, TypeScript, MapLibre GL)"]
    Track["Customer Tracking Link (/track/:token, zero login)"]

    subgraph Backend["Spring Boot 4 Backend (Kotlin 2.2 / Java 21)"]
        Sec["Spring Security (JWT Rotation, RBAC, RateLimitFilter, WS Tickets)"]
        Core["TripService · VehicleController · DashboardController · DriverController"]
        Batch["TelemetryBatchWriter (Bounded Queue + JdbcTemplate.batchUpdate)"]
        Geo["GeofenceService (PostGIS ST_Contains + JVM Fallback)"]
        Safety["DriverSafetyService (Idempotent Safety Scoring + Scheduled Pruning)"]
        Pod["PodVerificationService (MIME/Size Integrity + Optional Gemini Vision)"]
        Audit["AuditService (REQUIRES_NEW + Advisory Lock SHA-256 Ledger)"]
        WS["OpsEventBroadcaster (/ws/ops)"]
    end

    PG[("PostgreSQL 17 + PostGIS 3.5 (Flyway V1–V9)")]
    FS[("POD File Storage")]

    Android -->|"HTTPS + Idempotency-Key"| Sec
    Web -->|"HTTPS + WSS (single-use ticket)"| Sec
    Track -->|"GET /api/public/track/{token}"| Sec
    Sec --> Core & Geo & Safety & Audit
    Core --> Batch -->|"JDBC batchUpdate (3s)"| PG
    Core --> Pod --> FS
    Core -->|"afterCommit"| WS
    Geo --> PG
    Audit --> PG
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for sequence diagrams, database migration overview, and fallback behavior.

### Core Capabilities

- **Trip & Dispatch Lifecycle (`TripService`, `VehicleController`):** Create, assign, start, track, complete, or cancel trips with pessimistic row locks (`findForUpdateById`, `findForUpdateByPlateNumber`) so vehicles cannot be double-booked and concurrent transitions stay consistent. WebSocket broadcasts and cache invalidations fire in `afterCommit`.
- **Real JDBC Batched Telemetry (`TelemetryBatchWriter`):** Incoming GPS pings enqueue in `afterCommit` into a bounded `ArrayBlockingQueue` (`10,000` capacity) and flush to PostgreSQL every 3 seconds via **`JdbcTemplate.batchUpdate()`** (batch size 200) with per-row poison-pill isolation. Reads on `/api/trips/{id}/locations`, `/route`, and `/api/public/track/{token}` merge both queued and `inFlight` points with persisted rows so there is no read-your-writes gap.
- **PostGIS Geofencing (`GeofenceService`, `PostGisGeofenceSpatialDao`):** SRID 4326 polygon geofences (`HUB`, `WAREHOUSE`, `COLD_STORAGE`, `RESTRICTED`) evaluated via real PostGIS `ST_Contains` (with GIST spatial index and pure-JVM ray-casting fallback on plain PostgreSQL). Tracks enter/exit transitions, dwell seconds, and automatically clears occupancy on trip completion/cancellation.
- **Honest 2-Layer POD Verification (`PodVerificationService`, `PodVisionAuditService`):** Validates file MIME type/magic bytes and size limits, then runs optional Gemini Vision inspection **outside** `@Transactional` with a documented deterministic local fallback when `GEMINI_API_KEY` is unset. Old photos are deleted only after DB commit.
- **Web Operations Console (`web/`):** Native MapLibre GL GeoJSON fleet map (with automatic OSM raster and WebGL-free 2D SVG fallback, zero `@deck.gl` bloat — main app bundle ~149 kB), geofence polygon manager, non-thrashing trip route playback, POD viewer, driver safety leaderboard, vehicle maintenance logs, formula-safe CSV export aligned with preview filters, RBAC user management, and read-only customer tracking links (`/track/:token`, zero driver PII).

### Web Operations Console Screenshots

| Fleet Operations Overview | Live Map & Trip Inspection | Vehicles & Maintenance |
| :---: | :---: | :---: |
| ![Fleet Operations Overview](docs/screenshots/web-dashboard.png) | ![Live MapLibre Tracking & Trips](docs/screenshots/web-live-map.png) | ![Vehicle & Maintenance Management](docs/screenshots/web-vehicles.png) |

---

## Security Summary

- **JWT Access + Refresh Rotation with Reuse Detection:** Short-lived access tokens (`15m`) paired with pessimistically locked (`PESSIMISTIC_WRITE`), rotated refresh tokens (`7d`). Replaying an already-rotated refresh token revokes the entire token family and records an `AUTH_REFRESH_REUSE_DETECTED` audit entry.
- **Role-Based Access Control (`ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, `DRIVER`):** Enforced via `@PreAuthorize` on controllers and driver ownership checks in `TripService`.
- **Single-Use WebSocket Tickets:** Browser sessions exchange their Bearer token for a 30-second single-use ticket (`POST /api/auth/ws-ticket`) before upgrading `/ws/ops`, avoiding long-lived JWTs in URLs or proxy logs.
- **Tamper-Evident SHA-256 Audit Ledger (`V7`):** Audit records execute inside `PROPAGATION_REQUIRES_NEW` with a PostgreSQL transaction advisory lock (`pg_advisory_xact_lock`) so concurrent transactions or rollbacks cannot fork the hash chain. `GET /api/audit/verify-chain` scans via keyset pagination (500 rows/page) and reports `firstBrokenRecordId` on tampering.
- **Rate Limiting & Hardened Headers:** Bounded TTL/LRU `InMemoryRateLimiter` protects auth (`IP + username` keyed login buckets to prevent single-user DoS lockout), public tracking, WS ticket issuance, telemetry ingestion, POD uploads, and audit verification. Swagger/OpenAPI is **disabled by default** (`OPENAPI_ENABLED=false`). Web builds enforce `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: SAMEORIGIN`, and `Referrer-Policy`, and gate demo login buttons behind `VITE_DEMO_MODE=true`.
- **Fail-Fast Production Configuration (`ProductionConfigValidator`):** Under `SPRING_PROFILES_ACTIVE=prod`, boot fails if `DB_*`, `JWT_SECRET` (`>= 32` bytes, non-placeholder), or explicit non-wildcard CORS/WS allowlists are missing, or if static `FLOW_BOOTSTRAP_ADMIN_*` credentials are configured. `spring.jpa.hibernate.ddl-auto=validate` is enforced across `V1`–`V9`.

---

## Architecture Decisions & Trade-offs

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

---

## Known Limitations

- **Single-node backend state:** WebSocket fan-out (`/ws/ops`), in-memory rate-limit counters, and the 3-second telemetry buffer assume one backend instance. Multi-instance deployment requires Redis pub/sub and a shared queue/broker.
- **POD file storage on local filesystem:** Uploaded POD photos are stored under `FLOW_STORAGE_DIR` (container volume) rather than S3/Cloudflare R2; ephemeral container filesystems without persistent volumes lose uploaded images on redeploy (the demo seeder restores the sample demo POD photo automatically on startup).
- **Android offline POD uploads:** `START`, `LOCATION`, and `COMPLETE` actions are durably queued in Room, whereas multipart POD photo submission currently requires active connectivity during upload.
- **Accelerometer calibration:** `DrivingSafetyMonitor` uses fixed acceleration thresholds (`4.0 m/s^2` braking, `3.8 m/s^2` acceleration) without per-device orientation auto-calibration.
- **Public tracking token revocation:** Public `/track/:token` links rely on expiration (`FLOW_TRACKING_TOKEN_TTL_HOURS`, default 7 days) and auto-renew when expired or within 24h of expiry; early manual revocation from the UI is not yet exposed.

---

## Automated Tests & CI Verification

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs three parallel jobs on every push and pull request to `main`:

| Stack | Scope | Test Count | Command |
| :--- | :--- | :---: | :--- |
| **Android** | JVM & Robolectric unit tests (`FlowViewModel`, `TripRepositoryFifo`, `OfflineSyncProcessor`, `SyncPolicy`, `TokenAuthenticator` concurrent 401, `DrivingSafetyEngine`, `PodImageCompressor`, `RoomOfflineQueueStore` + `MIGRATION_1_2` + `SessionStore`), Android Lint, Debug APK | **41 unit tests** | `cd android && ./gradlew testDebugUnitTest lintDebug assembleDebug` |
| **Backend** | Unit tests (JWT, RBAC, Trip, POD, Geofence, Safety, Audit Hash Chain, Rate Limiter, Batch Writer, Demo Seeder) + **PostGIS 17-3.5 Testcontainers** integration tests (`V1–V9`, `ST_Contains`, concurrent audit chain, rollback-safe idempotency, JDBC batch flush, token auto-renew) + `bootJar` | **63 tests** *(55 unit + 8 PostGIS integration)* | `cd backend/flow-backend && ./gradlew test bootJar` |
| **Web Console** | ESLint, TypeScript (`tsc --noEmit`), Vitest unit/component tests (including single-flight refresh & single WebSocket stability), Vite production build, Playwright Chromium E2E | **34 tests** *(32 Vitest + 2 E2E)* | `cd web && npm run lint && npm run typecheck && npm run test && npm run build && npm run test:e2e` |

A `k6` load-testing suite targeting `/api/trips/{id}/location` and `/api/dashboard/summary` (failing fast if authentication fails) is included under [`scripts/load-test/`](scripts/load-test/).

---

## Quick Start

**Prerequisites:** Docker (for PostgreSQL + PostGIS), Java 21, Node.js 22+, and Android Studio / Android SDK.

### 1. Start PostgreSQL + PostGIS (`:5433`), Backend (`:8080`), and Web Console (`:5173`)

```powershell
# Windows
.\scripts\dev.ps1
```

```bash
# Linux / macOS
chmod +x scripts/dev.sh && ./scripts/dev.sh
```

Open `http://localhost:5173` (local dev bootstrap account: `admin` / `TestPassword-ChangeMe-123!`, or enable `FLOW_DEMO_SEED_ENABLED=true` for demo accounts `demo_admin`, `demo_manager`, `demo_dispatcher`, `demo_driver` with password `FlowDemo!2026`). Set `VITE_DEMO_MODE=true` to show one-click demo buttons on the web login screen.

### 2. Build & Run the Android Driver App

```bash
cd android
cp gradle.properties.example gradle.properties
./gradlew testDebugUnitTest assembleDebug
```

Open `android/` in Android Studio to run on an emulator (defaults to `http://10.0.2.2:8080/api/`). For release builds, pass an HTTPS endpoint:

```bash
./gradlew assembleRelease -PFLOW_RELEASE_API_BASE_URL=https://your-api.example.com/api/
```

See [`.env.example`](.env.example) for all backend and web environment variables, and [`docker-compose.prod.yml`](docker-compose.prod.yml) for containerized self-hosting.
