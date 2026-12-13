# FLOW — System Architecture (`v2.1.0`)

FLOW is a full-stack fleet dispatch and driver telemetry platform centered on an **offline-first native Android Driver App** (`Kotlin` + `Jetpack Compose`), backed by a **Spring Boot 4 / Kotlin** API (`PostgreSQL` + `PostGIS`) and a **React 19 + MapLibre GL** Web Operations Console.

## 1. High-Level Topology

```mermaid
flowchart TB
    subgraph Mobile["Android Driver App (Primary Field Client)"]
        UI["Jetpack Compose Material 3 + Hilt DI"]
        GPS["Foreground LocationService (FusedLocationProvider)"]
        Safe["DrivingSafetyMonitor (SensorManager + GPS Speed Delta)"]
        Queue["Room Offline Queue (OfflineActionEntity) + WorkManager SyncWorker"]
        Net["Retrofit 3 + OkHttp 5 (AuthInterceptor + Synchronized TokenAuthenticator)"]
        POD["PodImageCompressor (ImageDecoder/EXIF -> <= 1 MB JPEG)"]
    end

    subgraph Web["Web Operations Console & Customer Link"]
        Console["React 19 + TS + TanStack Query + Zustand + MapLibre GL"]
        Track["Public Tracking Page (/track/:token, zero login, zero driver PII)"]
    end

    subgraph Backend["Spring Boot 4 Backend (Kotlin 2.2 / Java 21)"]
        Sec["Spring Security (JWT Rotation, RBAC, RateLimitFilter, WS Tickets)"]
        Trips["TripService & VehicleService (Lifecycle, POD, Issues, Maintenance, CSV)"]
        Batch["TelemetryBatchWriter (Bounded ArrayBlockingQueue, 3s Batch Flush)"]
        Geo["GeofenceService (PostGIS ST_Contains + JVM Ray-Casting Fallback)"]
        CC["ColdChainAnomalyService (2-8°C Excursion & Unauthorized Door Alerts)"]
        Safety["DriverSafetyService (Idempotent Safety Scoring)"]
        PodAudit["PodVerificationService (Geo-Lock + MIME/EXIF + Optional Vision Audit)"]
        Audit["AuditService (SHA-256 Hash-Chained Ledger)"]
        WS["OpsEventBroadcaster (/ws/ops)"]
    end

    subgraph Data["Storage"]
        PG[("PostgreSQL 18 + PostGIS (Flyway V1-V8)")]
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
    Sec --> CC
    Sec --> Safety
    Sec --> Audit
    Trips --> Batch -->|"saveAll() every 3s"| PG
    Trips --> PodAudit --> FS
    Trips --> Geo --> PG
    Trips --> CC --> WS
    Trips --> Safety --> PG
    Trips --> Audit --> PG
    Trips --> WS
```

## 2. Android Driver App Offline-First Flow

1. **Foreground Location & Edge Telematics:**
   - `LocationService` runs as a foreground service (`location` type) collecting GPS fixes via `FusedLocationProviderClient`.
   - `DrivingSafetyMonitor` subscribes to `Sensor.TYPE_LINEAR_ACCELERATION` and feeds accelerometer samples and GPS speed deltas into the pure-JVM `DrivingSafetyEngine` (cooldown-guarded harsh braking, rapid acceleration, and overspeed classification).
2. **Durable Local Queue (`Room` + `WorkManager`):**
   - Trip transitions (`START`, `COMPLETE`) and GPS telemetry pings (`LOCATION` with safety deltas) are persisted to `offline_actions` (`OfflineActionEntity`) with a generated UUID `idempotencyKey`.
   - `OfflineSyncScheduler` enqueues a network-constrained `SyncWorker` (`HiltWorker`).
   - `OfflineSyncProcessor` replays actions in strict creation order with **per-trip FIFO blocking** (`blockedTripIds`): if an earlier `START` or `LOCATION` fails transiently (`IOException` or `5xx`/`429`), later actions for that same trip wait rather than executing out of order.
   - `SyncPolicy` maps HTTP statuses deterministically: `401` clears auth and retains queued actions until re-login; `5xx`/`429` retries with backoff; permanent `4xx` drops the invalid action.
3. **Concurrency-Safe Token Rotation (`TokenAuthenticator`):**
   - When multiple in-flight requests receive `401 Unauthorized`, `TokenAuthenticator` coordinates via `synchronized(refreshLock)` and checks whether another thread already rotated the access token (`latestAccessToken != failedToken`). Only one `/api/auth/refresh` call executes, preventing refresh-token family revocation false positives.
4. **POD Compression (`PodImageCompressor`):**
   - Camera/gallery URIs are copied to an app-private cache file, decoded with `ImageDecoder` (API 28+) or `BitmapFactory` + `ExifInterface` orientation correction (API 26–27), capped at `1280px`, and iteratively JPEG-compressed to `<= 1 MB` before multipart upload.

## 3. Backend Core Subsystems

- **Schema Management:** Flyway migrations `V1` through `V8` govern users, refresh tokens, vehicles, maintenance logs, trips, location history, PODs, issues, audit logs (`prev_hash`/`entry_hash`), geofences (conditional PostGIS `SRID 4326`), and driver safety telemetry (`idempotency_keys`). `application-prod.properties` locks `spring.jpa.hibernate.ddl-auto=validate`.
- **Telemetry Ingestion (`TelemetryBatchWriter`):** Incoming `/api/trips/{id}/location` pings are offered to a bounded `ArrayBlockingQueue` (default `10,000` capacity) and flushed in batches every 3 seconds via `saveAll()`. Immediate reads (`GET /api/trips/{id}/locations` and `/route`) merge persisted rows with in-buffer pending points for read-your-writes consistency.
- **Security Controls:**
  - Stateless JWT access tokens (`15m`) + rotated revocable refresh tokens (`7d`) with reuse detection (revoking the entire token family if a rotated token is replayed).
  - Single-use `30s` WebSocket tickets (`POST /api/auth/ws-ticket`) so browser WebSocket URLs never contain long-lived JWTs.
  - Per-IP and per-user token-bucket `RateLimitFilter` inside Spring Security (preserving CORS headers on `429`).
  - Fail-fast `ProductionConfigValidator` under `SPRING_PROFILES_ACTIVE=prod` rejecting weak secrets, wildcard CORS/WS origins, or static bootstrap credentials.
  - SHA-256 hash-chained `audit_logs` serialized via `ReentrantLock` + `TransactionTemplate`, verifiable on demand through `GET /api/audit/verify-chain`.
  - Formula-injection neutralization (`=`, `+`, `-`, `@`) on trip CSV exports.

## 4. Web Operations Console

- Built with React 19, TypeScript, Vite, Tailwind CSS 4, TanStack Query, Zustand, and MapLibre GL JS (OpenFreeMap Positron vector tiles with automatic OSM raster fallback and a WebGL-free 2D SVG fallback via `MapFallback2D`).
- Covers real-time fleet map monitoring, PostGIS geofence polygon drawing and enter/exit dwell logs, trip lifecycle management, route playback, POD inspection, driver safety leaderboard, cold-chain alert acknowledgment, vehicle maintenance scheduling, CSV reports, RBAC user management, and SHA-256 audit verification.
- Public customer tracking (`/track/:token`) uses expiring tokens and exposes only sanitized shipment progress without driver PII.
