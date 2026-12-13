# FLOW — Offline-First Android Driver & Fleet Dispatch Platform

FLOW is a three-tier fleet operations platform centered on a **native Android Driver App** (`Kotlin`, `Jetpack Compose`, `Hilt`, `Room`, `WorkManager`, `OkHttp`) backed by a **Spring Boot 4 / Kotlin** API (`PostgreSQL` + `PostGIS`) and a **React 19 + MapLibre GL** Web Operations Console.

[![FLOW CI](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml/badge.svg)](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml)
[![Android](https://img.shields.io/badge/Android-Kotlin%20%7C%20Compose%20%7C%20Hilt%20%7C%20Room-3DDC84?logo=android&logoColor=white)](android)
[![Backend](https://img.shields.io/badge/Backend-Kotlin%202.2%20%7C%20Spring%20Boot%204-7F52FF?logo=kotlin&logoColor=white)](backend/flow-backend)
[![Web](https://img.shields.io/badge/Web-React%2019%20%7C%20TypeScript%20%7C%20MapLibre-0284C7?logo=react&logoColor=white)](web)
[![Database](https://img.shields.io/badge/DB-PostgreSQL%2018%20%7C%20PostGIS-336791?logo=postgresql&logoColor=white)](backend/flow-backend/src/main/resources/db/migration)
[![Release](https://img.shields.io/badge/Release-v2.1.0-112F25)](RELEASE-NOTES.md)
[![License](https://img.shields.io/badge/License-MIT-475569)](LICENSE)

- **Live Web Operations Console:** [https://flow-fleet-operations.vercel.app](https://flow-fleet-operations.vercel.app)
- **Live Backend Health Check:** [https://flow-production-6d55181e.up.railway.app/api/health](https://flow-production-6d55181e.up.railway.app/api/health)
- **Android APK (v2.1.0):** Available on [GitHub Releases](https://github.com/aldxynnn/FLOW/releases/tag/v2.1.0) *(demo driver account: `demo_driver` / `FlowDemo!2026`; first request may take ~30s if the free-tier backend is waking from idle)*

---

## Android Driver App (Primary Client)

The Android application in [`android/`](android/) is designed for field drivers operating across intermittent mobile networks. Rather than assuming continuous connectivity, trip state changes and telemetry are persisted locally and synchronized asynchronously with deterministic ordering and retry semantics.

### Core Mobile Architecture

| Concern | Implementation | Key Files |
| :--- | :--- | :--- |
| **UI & State Management** | Jetpack Compose Material 3, MVVM + Unidirectional Data Flow (`StateFlow`), Hilt DI (`@HiltAndroidApp`, `@HiltViewModel`, `@HiltWorker`) | [`FlowViewModel.kt`](android/app/src/main/java/com/aldxynnn/flow/FlowViewModel.kt), [`core/di/`](android/app/src/main/java/com/aldxynnn/flow/core/di) |
| **Offline-First Queue & Sync** | Room (`OfflineActionEntity` / `OfflineActionDao`) + WorkManager (`SyncWorker`). Replays `START`, `LOCATION`, and `COMPLETE` actions with **per-trip FIFO blocking** (`blockedTripIds`) and `Idempotency-Key` headers | [`OfflineSyncProcessor.kt`](android/app/src/main/java/com/aldxynnn/flow/core/work/OfflineSyncProcessor.kt), [`SyncPolicy.kt`](android/app/src/main/java/com/aldxynnn/flow/core/work/SyncPolicy.kt), [`OfflineQueueStore.kt`](android/app/src/main/java/com/aldxynnn/flow/core/local/OfflineQueueStore.kt) |
| **Auth & Token Rotation** | OkHttp `AuthInterceptor` + synchronized `TokenAuthenticator` using double-checked locking (`refreshLock`) so concurrent `401` responses trigger only one refresh call (`MAX_AUTH_ATTEMPTS = 2`) | [`TokenAuthenticator.kt`](android/app/src/main/java/com/aldxynnn/flow/core/network/TokenAuthenticator.kt), [`SessionStore.kt`](android/app/src/main/java/com/aldxynnn/flow/core/session/SessionStore.kt) |
| **Foreground GPS Service** | Foreground `LocationService` (`FusedLocationProviderClient`) with Android 13–15 notification and location permission rationale flow | [`LocationService.kt`](android/app/src/main/java/com/aldxynnn/flow/core/location/LocationService.kt), [`LocationPermissionHelper.kt`](android/app/src/main/java/com/aldxynnn/flow/core/permissions/LocationPermissionHelper.kt) |
| **On-Device Safety Telemetry** | `DrivingSafetyMonitor` subscribes to `Sensor.TYPE_LINEAR_ACCELERATION` and feeds accelerometer magnitudes + GPS speed deltas into a pure-JVM `DrivingSafetyEngine` (harsh braking, rapid acceleration, overspeed with cooldown windows) | [`DrivingSafetyMonitor.kt`](android/app/src/main/java/com/aldxynnn/flow/core/location/DrivingSafetyMonitor.kt) |
| **POD Image Compression** | `PodImageCompressor` decodes via `ImageDecoder` (API 28+) or `BitmapFactory` + `ExifInterface` orientation correction (API 26–27), caps dimensions at `1280px`, and iteratively compresses JPEG output to `<= 1 MB` | [`PodImageCompressor.kt`](android/app/src/main/java/com/aldxynnn/flow/core/media/PodImageCompressor.kt) |
| **Release Build Hardening** | Gradle `verifyReleaseApiBaseUrl` fails release builds if `FLOW_RELEASE_API_BASE_URL` is non-HTTPS or left at the placeholder; R8 minification and resource shrinking enabled | [`android/app/build.gradle.kts`](android/app/build.gradle.kts) |

### Android Offline Sync Flow

```mermaid
sequenceDiagram
    participant Driver as Driver UI / LocationService
    participant Sensor as DrivingSafetyMonitor
    participant Room as Room (offline_actions)
    participant WM as WorkManager (SyncWorker)
    participant Auth as OkHttp TokenAuthenticator
    participant API as Spring Boot API

    Driver->>Sensor: Collect GPS + linear acceleration
    Driver->>Room: Enqueue START / LOCATION / COMPLETE (with UUID Idempotency-Key)
    Room->>WM: Schedule CONNECTED sync work
    WM->>Room: Read queued actions ordered by id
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
        WM->>Room: Mark failed attempt & block subsequent actions for same tripId
    else Permanent 4xx
        WM->>Room: Drop invalid action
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
        Core["TripService · VehicleService · DashboardService"]
        Batch["TelemetryBatchWriter (Bounded ArrayBlockingQueue, 3s Flush)"]
        Geo["GeofenceService (PostGIS ST_Contains + JVM Fallback)"]
        CC["ColdChainAnomalyService & DriverSafetyService"]
        Pod["PodVerificationService (Geo-Lock + MIME/EXIF + Optional Vision)"]
        Audit["AuditService (SHA-256 Hash-Chained Ledger)"]
        WS["WebSocket Broker (/ws/ops)"]
    end

    PG[("PostgreSQL 18 + PostGIS (Flyway V1–V8)")]
    FS[("POD File Storage")]

    Android -->|"HTTPS + Idempotency-Key"| Sec
    Web -->|"HTTPS + WSS (single-use ticket)"| Sec
    Track -->|"GET /api/public/track/{token}"| Sec
    Sec --> Core & Geo & CC & Audit
    Core --> Batch -->|"Batched saveAll (3s)"| PG
    Core --> Pod --> FS
    Core --> WS
    Geo --> PG
    Audit --> PG
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for sequence diagrams, database migration overview, and fallback behavior.

### Core Capabilities

- **Trip & Dispatch Lifecycle:** Create, assign, start, track, complete, or cancel trips with pessimistic vehicle locking (`findForUpdateByPlateNumber`) so one vehicle cannot be double-booked onto concurrent trips.
- **Batched Telemetry Persistence (`TelemetryBatchWriter`):** Incoming GPS pings enter a bounded `ArrayBlockingQueue` (`10,000` capacity) and flush to PostgreSQL in 3-second batches via `saveAll()`. Reads on `/api/trips/{id}/locations` and `/route` merge buffered points with persisted rows to preserve read-your-writes consistency.
- **PostGIS Geofencing & Cold-Chain Monitoring:** SRID 4326 polygon geofences (`HUB`, `WAREHOUSE`, `COLD_STORAGE`, `RESTRICTED`) with conditional `postgis` extension support and pure-JVM ray-casting fallback on plain PostgreSQL. Tracks enter/exit transitions, dwell seconds, and cargo temperature/door anomalies from telemetry payloads.
- **POD Verification Pipeline:** Validates delivery photo geo-lock distance (`<= 150 m`), MIME/size/camera metadata integrity, and optional Gemini Vision audit with a deterministic local image heuristic fallback when `GEMINI_API_KEY` is unset.
- **Web Operations Console (`web/`):** Real-time MapLibre GL fleet map (with automatic OSM raster and WebGL-free 2D SVG fallback), geofence polygon manager, trip route playback, POD viewer, driver safety leaderboard, vehicle maintenance logs, formula-safe CSV export, RBAC user management, and read-only customer tracking links (`/track/:token`, zero driver PII).

### Web Operations Console Screenshots

| Fleet Operations Overview | Live Map & Trip Inspection | Vehicles & Maintenance |
| :---: | :---: | :---: |
| ![Fleet Operations Overview](docs/screenshots/web-dashboard.png) | ![Live MapLibre Tracking & Trips](docs/screenshots/web-live-map.png) | ![Vehicle & Maintenance Management](docs/screenshots/web-vehicles.png) |

---

## Security Summary

- **JWT Access + Refresh Rotation with Reuse Detection:** Short-lived access tokens (`15m`) paired with persisted, rotated refresh tokens (`7d`). Replaying an already-rotated refresh token revokes the entire token family and records an `AUTH_REFRESH_REUSE_DETECTED` audit entry.
- **Role-Based Access Control (`ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, `DRIVER`):** Enforced via `@PreAuthorize` on controllers and driver ownership checks in `TripService` (drivers cannot inspect or mutate other drivers' trips).
- **Single-Use WebSocket Tickets:** Browser sessions exchange their Bearer token for a 30-second single-use ticket (`POST /api/auth/ws-ticket`) before upgrading `/ws/ops`, avoiding long-lived JWTs in URLs or proxy logs.
- **SHA-256 Hash-Chained Audit Ledger (`V7`):** Audit records are serialized via `ReentrantLock` + `TransactionTemplate` and chained from a 64-zero genesis hash. `GET /api/audit/verify-chain` recomputes every digest and reports `firstBrokenRecordId` if any column was tampered with in PostgreSQL.
- **Per-IP & Per-User Rate Limiting:** Token-bucket `RateLimitFilter` registered inside the Spring Security chain (preserving CORS headers and returning `Retry-After` + `X-RateLimit-*` on `429`).
- **Fail-Fast Production Configuration (`ProductionConfigValidator`):** Under `SPRING_PROFILES_ACTIVE=prod`, boot fails if `DB_*`, `JWT_SECRET` (`>= 32` bytes, non-placeholder), or explicit non-wildcard CORS/WS allowlists are missing, or if static `FLOW_BOOTSTRAP_ADMIN_*` credentials are configured. `spring.jpa.hibernate.ddl-auto=validate` is locked and Swagger/OpenAPI is off by default.

---

## Architecture Decisions & Trade-offs

1. **Room + WorkManager queue with per-trip FIFO blocking instead of direct Retrofit retries:**
   - *Why:* Mobile drivers lose signal inside basements, toll tunnels, and rural corridors. Dropping requests on network failure loses route history or breaks `START -> LOCATION -> COMPLETE` state transitions.
   - *Trade-off:* Adds local schema/migration maintenance (`FlowDatabase`) and requires idempotency keys on the backend (`V8`) so retries never double-count driving safety events.
2. **Pure-JVM `DrivingSafetyEngine` separated from Android `SensorManager`:**
   - *Why:* Allows deterministic unit testing of harsh-braking, rapid-acceleration, overspeed, and cooldown rules on the JVM without Robolectric or physical hardware.
   - *Trade-off:* Assumes phone mount orientation roughly aligns longitudinal braking/acceleration with the Y axis; free-moving phones in pockets can produce noisy readings.
3. **In-memory `ArrayBlockingQueue` batch writer (`TelemetryBatchWriter`) instead of Kafka/Redis Streams:**
   - *Why:* Keeps deployment runnable on a single modest Railway container + PostgreSQL database while still reducing DB write amplification via 3-second `saveAll()` batches.
   - *Trade-off:* Buffered pings not yet flushed (up to 3 seconds) are lost on an unclean JVM crash (`SIGKILL`), though graceful `SIGTERM` triggers `@PreDestroy` flush.
4. **In-memory `RateLimitFilter` and WebSocket broadcaster instead of Redis:**
   - *Why:* Avoids an extra infrastructure dependency for a single-instance deployment.
   - *Trade-off:* Rate-limit buckets and `/ws/ops` broadcasts are instance-local; horizontal scaling beyond 1 backend replica requires moving both to Redis/PubSub.
5. **Preserved Flyway migrations `V1`–`V8` during `v2.1.0` refocus:**
   - *Why:* Live databases validate Flyway checksums on startup; keeping additive migrations intact avoids breaking existing deployments while allowing unused demo services to be cleanly removed.

---

## Known Limitations

- **Single-node backend state:** WebSocket fan-out (`/ws/ops`), in-memory rate-limit counters, and the 3-second telemetry buffer assume one backend instance. Multi-instance deployment requires Redis pub/sub and a shared queue/broker.
- **POD file storage on local filesystem:** Uploaded POD photos are stored under `FLOW_STORAGE_DIR` (container volume) rather than S3/Cloudflare R2; ephemeral container filesystems without persistent volumes lose uploaded images on redeploy.
- **Android offline POD uploads:** `START`, `LOCATION`, and `COMPLETE` actions are durably queued in Room, whereas multipart POD photo submission currently requires active connectivity during upload.
- **Accelerometer calibration:** `DrivingSafetyMonitor` uses fixed acceleration thresholds (`4.0 m/s^2` braking, `3.8 m/s^2` acceleration) without per-device orientation auto-calibration.
- **Public tracking token revocation:** Public `/track/:token` links rely on expiration (`FLOW_TRACKING_TOKEN_TTL_HOURS`, default 7 days) and cannot yet be individually revoked early from the UI.

---

## Automated Tests & CI Verification

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs three parallel jobs on every push and pull request to `main`:

| Stack | Scope | Test Count | Command |
| :--- | :--- | :---: | :--- |
| **Android** | JVM unit tests (`FlowViewModel`, `OfflineSyncProcessor`, `SyncPolicy`, `TokenAuthenticator`, `DrivingSafetyEngine`), Android Lint, Debug APK | **24 unit tests** | `cd android && ./gradlew testDebugUnitTest lintDebug assembleDebug` |
| **Backend** | Unit tests (JWT, RBAC, Trip, POD, Geofence, Cold-Chain, Safety, Audit Hash Chain, Rate Limiter, Batch Writer) + PostgreSQL Testcontainers integration tests + `bootJar` | **61 tests** *(57 unit + 4 Testcontainers)* | `cd backend/flow-backend && ./gradlew test bootJar` |
| **Web Console** | ESLint, TypeScript (`tsc --noEmit`), Vitest unit/component tests, Vite production build, Playwright Chromium E2E | **32 tests** *(30 Vitest + 2 E2E)* | `cd web && npm run lint && npm run typecheck && npm run test && npm run build && npm run test:e2e` |

A `k6` load-testing suite targeting `/api/trips/{id}/location` and `/api/dashboard/summary` is included under [`scripts/load-test/`](scripts/load-test/) for local benchmarking.

---

## Quick Start

**Prerequisites:** Docker (for PostgreSQL), Java 21, Node.js 22+, and Android Studio / Android SDK.

### 1. Start PostgreSQL (`:5433`), Backend (`:8080`), and Web Console (`:5173`)

```powershell
# Windows
.\scripts\dev.ps1
```

```bash
# Linux / macOS
chmod +x scripts/dev.sh && ./scripts/dev.sh
```

Open `http://localhost:5173` (local dev bootstrap account: `admin` / `TestPassword-ChangeMe-123!`, or enable `FLOW_DEMO_SEED_ENABLED=true` for demo accounts `demo_admin`, `demo_manager`, `demo_dispatcher`, `demo_driver` with password `FlowDemo!2026`).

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
