# FLOW v2.0 — Real-Time 3D Fleet Dispatch & Edge Telematics Platform

**Enterprise-grade, full-stack logistics command platform** uniting a **60fps 3D Tactical Operations Map** (`MapLibre GL` + `deck.gl`), **Real-Road Digital Twin & Chaos Engine**, **Zero-Install Phone-as-a-Truck QR Bridge**, **3-Layer Anti-Fraud Vision AI POD**, **PostGIS Geofencing & Cold-Chain IoT Alerts**, **Voice-Controlled AI Dispatcher**, **Global Fleet Time-Machine Replay**, **SHA-256 Hash-Chained Audit Ledger**, and an **Offline-First Android Edge Telematics App**.

[![FLOW CI](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml/badge.svg)](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml)
[![Live Demo](https://img.shields.io/badge/Live%20Demo-Vercel-0B7A55?logo=vercel&logoColor=white)](https://flow-fleet-operations.vercel.app)
[![Release](https://img.shields.io/badge/Release-v2.0.0-112F25)](RELEASE-NOTES.md)
[![Backend](https://img.shields.io/badge/Backend-Kotlin%202.2%20%7C%20Spring%20Boot%204-7F52FF?logo=kotlin&logoColor=white)](backend/flow-backend)
[![Web](https://img.shields.io/badge/Web-React%2019%20%7C%20TS%20%7C%20deck.gl-0284C7?logo=react&logoColor=white)](web)
[![Android](https://img.shields.io/badge/Android-Compose%20%7C%20Hilt%20%7C%20Room-3DDC84?logo=android&logoColor=white)](android)
[![Database](https://img.shields.io/badge/DB-PostgreSQL%2018%20%7C%20PostGIS-336791?logo=postgresql&logoColor=white)](backend/flow-backend/src/main/resources/db/migration)
[![License](https://img.shields.io/badge/License-MIT-475569)](LICENSE)

> **Live Web Operations Console:** **[https://flow-fleet-operations.vercel.app](https://flow-fleet-operations.vercel.app)**  
> **Android Driver App (Signed Release APK):** **[Download `FLOW-v2.0.0-release.apk`](https://github.com/aldxynnn/FLOW/releases/download/v2.0.0/FLOW-v2.0.0-release.apk)** *(pre-configured for the live demo backend — sign in as `demo_driver` / `FlowDemo!2026`)*  
> *No signup needed — click **Admin** or **Dispatcher** under Demo Access on the sign-in screen. (First request may take ~30–60s if the free-tier backend is waking from idle.)*

---

## Live Demo Showcase

![FLOW v2.0 Live Demo — 3D Tactical Map, Chaos Reroute & Engineering X-Ray](docs/media/flow-v2-demo.gif)

*Captured live from **[flow-fleet-operations.vercel.app](https://flow-fleet-operations.vercel.app)** (`1440×900`, WebGL 3D MapLibre + `deck.gl`): Demo Admin login → 30-truck Trans-Java Digital Twin → Tol Jakarta–Cikampek Flood detour reroute → Engineering X-Ray 200-vehicle burst flush.*

| Voice AI Dispatcher (`Ctrl+K`) & Execution Trace | Phone-as-a-Truck QR Bridge (`/driver-live/:token`) | SHA-256 Audit Ledger & Engineering X-Ray |
| :---: | :---: | :---: |
| ![Voice AI Dispatcher Execution Trace](docs/media/voice-ai-trace.png) | ![Phone-as-a-Truck QR Bridge Pairing](docs/media/qr-bridge-and-pod.png) | ![SHA-256 Verified Audit Ledger & Engineering X-Ray](docs/media/audit-sha256-xray.png) |
| *Bilingual `id-ID`/`en-US` command executing 3 backend tools with per-tool latency & 3D map highlights* | *30-minute HMAC-signed QR pairing modal for zero-login mobile GPS & camera-only Vision POD* | *Tamper-evident SHA-256 chain verification (`226 records`) alongside live `1Hz` SSE X-Ray pipeline gauges* |

---

## 60-Second Recruiter Tour

Evaluate every FLOW v2.0 pillar live at **[flow-fleet-operations.vercel.app](https://flow-fleet-operations.vercel.app)** in under one minute:

| Time | Action | What You Verify |
| :--- | :--- | :--- |
| **0:00 – 0:08** | Click **Admin** → **Sign in** | Stateless JWT auth with refresh-token rotation, single-use WebSocket ticket (`/ws/ops`), and automatic WebGL-to-2D crash protection. |
| **0:08 – 0:18** | Click **Simulation & Chaos** → **Start Digital Twin** (`30` trucks) | Live 3D MapLibre building extrusions + `deck.gl` 60fps directional fleet arrows streaming along Trans-Java corridors (`STANDARD` emerald, `COLD_CHAIN` cyan). |
| **0:18 – 0:28** | Inject **Tol Jakarta–Cikampek Flood** → **Breakdown Rescue** → **Thermal Spike** | Live OSRM/cached detour calculation (`HAZARD_REROUTE`), Autonomous Rescue Optimizer handoff (`RESCUE_DISPATCHED`), and cold-chain spoilage ETA + nearest `COLD_STORAGE` zone. |
| **0:28 – 0:38** | Press **`Ctrl+K`** (or click **Voice AI**) → click the **Banjir Cikampek** chip | Bilingual (`id-ID` / `en-US`) tool-calling agent executing real backend services with a step-by-step **Live Agent Execution Trace**, 3D map highlights, and PII-redacted customer delay drafts. |
| **0:38 – 0:46** | Click **Pair Your Phone Live** → scan QR code (or click **Open**) | Zero-login mobile PWA (`/driver-live/:token`, 30m HMAC token) streaming phone GPS, compass heading, and camera-only POD through the 3-layer anti-fraud Vision pipeline. |
| **0:46 – 0:52** | Toggle **REPLAY** on the bottom **Time Machine** bar → click **`16x`** / drag slider | Synchronized multi-vehicle historical playback across the 3D map with clickable anomaly ticks. |
| **0:52 – 0:56** | Open **Audit Log** → click **Verify Ledger Integrity** | Full server-side recomputation of the **SHA-256 hash chain** (`GET /api/audit/verify-chain`) with verified `HEAD` digest badge. |
| **0:56 – 1:00** | Press **`Ctrl+Shift+X`** (**X-Ray**) → **Run 200-Vehicle Burst Test**; click **Open Customer View** on any trip | Live 1Hz SSE pipeline observability (`600 pings → 1 DB batch`) + sanitized read-only customer tracking link (`/track/:token`, zero driver PII). |

---

## System Architecture (All 6 v2.0 Pillars)

```mermaid
flowchart TB
    subgraph Clients["Client Surfaces"]
        Web["Web Ops Console (React 19 + TS + MapLibre GL + deck.gl)"]
        PWA["Phone-as-a-Truck PWA (/driver-live/:token)"]
        Track["Customer Tracking (/track/:token, zero login)"]
        Android["Android Driver App (Compose + Hilt + Room + SensorManager)"]
    end

    subgraph Edge["Edge & Proxy Layer"]
        Proxy["Vercel SPA / Nginx Reverse Proxy (HTTPS, WSS upgrade, unbuffered SSE)"]
    end

    subgraph Backend["Spring Boot 4.1.1 Backend (Kotlin 2.2 / Java 21)"]
        Sec["Security Chain (JWT Rotation, RBAC, WS Tickets, RateLimitFilter)"]
        P1["Pillar 1: 3D Digital Twin & Chaos Engine (OSRM + Detour + Rescue + Deadzone)"]
        P2["Pillar 2: QR Driver Bridge & 3-Layer Vision AI POD Audit"]
        P3["Pillar 3: PostGIS Geofencing & Cold-Chain / Anti-Theft Engine"]
        P4["Pillar 4: Voice AI Dispatcher (Function Calling + Execution Trace)"]
        P5["Pillar 5: Fleet Time-Machine Replay & SHA-256 Audit Ledger"]
        P6["Pillar 6: TelemetryBatchWriter (3s Flush) & Engineering X-Ray SSE (1Hz)"]
        WS["WebSocket Broker (/ws/ops & /ws/driver-bridge)"]
    end

    subgraph Data["Persistence & External Integrations"]
        PG[("PostgreSQL 18 + PostGIS (SRID 4326, GIST, Flyway V1-V8)")]
        PodFS[("POD Media Volume (/var/lib/flow/pod)")]
        Gemini["Gemini 2.5 Flash (Vision + Tool Calling + local fallback)"]
        OSRM["OSRM Router (4s timeout + cache + interpolation fallback)"]
        Tiles["OpenFreeMap Positron / OSM Tiles (zero Google billing)"]
    end

    Web -->|"HTTPS / WSS / SSE"| Proxy
    PWA -->|"HMAC Token + WSS/REST"| Proxy
    Track -->|"Signed Token (Read-Only)"| Proxy
    Android -->|"HTTPS + Idempotency-Key"| Proxy
    Web -.->|"Vector & Raster Tiles"| Tiles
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

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for detailed sequence flows, Flyway `V1`–`V8` schema evolution, and event contracts.

---

## v2.0 Feature Showcase

| Pillar | Capabilities | Key Endpoints / Routes | Free-Tier Resilience / Fallback |
| :--- | :--- | :--- | :--- |
| **1. 3D Digital Twin & Chaos** | MapLibre 3D building extrusions + `deck.gl` (`IconLayer`, `PathLayer`, extruded `PolygonLayer`), 20–50 simulated vehicles across Trans-Java corridors, Flood/Roadblock detouring, Autonomous Rescue Optimizer, 15s offline deadzone burst-sync, public `/track/:token` | `POST /api/ops/simulator/start`, `/api/ops/chaos/{hazard,breakdown,deadzone}`, `GET /api/public/track/{token}`, `/track/:token` | 4s OSRM timeout + in-memory cache + polyline interpolation; automatic WebGL `MapFallback2D` & OSM raster fallback |
| **2. Phone-as-a-Truck & Vision POD** | Ephemeral QR code pairing (30m HMAC token), zero-login mobile GPS + compass PWA, camera-only POD (`capture="environment"`), 3-layer anti-fraud audit: Geo-Lock (`≤ 150 m`), MIME/size/EXIF integrity, Multimodal Vision OCR & verdict | `POST /api/driver-bridge/pair`, `/ws/driver-bridge`, `POST /api/driver-bridge/live/{token}/pod`, `/driver-live/:token` | `localStorage` offline GPS retry queue + REST batch flush; deterministic image resolution/brightness/variance heuristic when `GEMINI_API_KEY` is unset |
| **3. PostGIS Geofencing & Cold-Chain** | Interactive map polygon drawing (`HUB`, `WAREHOUSE`, `COLD_STORAGE`, `RESTRICTED`), real-time `ST_Contains` enter/exit + automatic `dwell_seconds`, `2.0°C–8.0°C` thermal excursion alerts + spoilage ETA + nearest cold storage, cargo door anti-theft risk alerts | `/api/geofences`, `/api/geofences/events`, `/api/ops/cold-chain/alerts`, `/api/ops/chaos/{thermal-spike,door-breach}` | Conditional `CREATE EXTENSION postgis` (`V6`); transparent pure-JVM ray-casting fallback on plain PostgreSQL containers |
| **4. Voice AI Dispatcher** | `Ctrl+K` floating command palette with Web Speech API (`id-ID` / `en-US`), 6 strictly validated RBAC backend tools, real-time **Live Agent Execution Trace** (per-tool latency & arguments), 3D map camera focus/highlights, PII-free delay SLA drafts | `POST /api/ops/ai-dispatch/command` | Deterministic bilingual Indonesian/English intent parser running the exact same real backend tools if `GEMINI_API_KEY` is absent/rate-limited; text input + 3 example chips if Speech API unavailable |
| **5. Time Machine & Audit Ledger** | Toggleable `LIVE` / `REPLAY` bottom timeline scrubber (`5m`/`15m`/`1h`, `1x`/`4x`/`16x`, clickable anomaly ticks) moving the entire fleet in lockstep; tamper-evident SHA-256 hash-chained `audit_logs` ledger with one-click verification badge | `GET /api/ops/replay`, `GET /api/audit-logs`, `GET /api/audit/verify-chain` | Capped bucket count (`maxBuckets`) for fast payloads; deterministic SQL `V7` backfill for legacy audit records |
| **6. X-Ray, Batch Writer & Edge Telematics** | Bounded `ArrayBlockingQueue` (`10,000` cap) coalescing GPS pings into 3s PostgreSQL batch flushes, Admin `1Hz` SSE X-Ray overlay (`Ctrl+Shift+X`), bounded 200-vehicle burst test, `k6` stress suite, Android `SensorManager` harsh braking / rapid accel / overspeed scoring | `GET /api/ops/xray/metrics` (SSE), `GET /api/ops/xray/snapshot`, `POST /api/ops/xray/burst-test`, `GET /api/drivers/safety-scores` | Automatic 2s snapshot polling fallback if SSE is interrupted; bounded queue backpressure drop counter; Android Room + WorkManager `Idempotency-Key` sync |

---

## Security & Cryptographic Audit Highlights

- **SHA-256 Hash-Chained Audit Ledger (`V7__audit_log_hash_chain.sql`):**  
  Every persisted audit record is serialized through a transactional lock (`ReentrantLock` + `TransactionTemplate`) and chained to the prior record's digest (starting from a 64-zero `GENESIS_HASH`):
  ```text
  entry_hash = hex(SHA-256(
      prev_hash + "|" + timestampMillis + "|" + actorUsername + "|" + action +
      "|entityType=" + entityType + "|entityId=" + entityId +
      "|details=" + details + "|actorRole=" + actorRole + "|ipAddress=" + ipAddress
  ))
  ```
  Critical domain events (`TRIP_ASSIGNED`, `HAZARD_REROUTE`, `RESCUE_DISPATCHED`, `GEOFENCE_ENTER`, `GEOFENCE_EXIT`, `THERMAL_EXCURSION`, `CARGO_THEFT_RISK`, `POD_AUDITED`) are explicitly badged. `GET /api/audit/verify-chain` replays the entire ledger and immediately reports `firstBrokenRecordId` if a single column or timestamp is modified directly in PostgreSQL.
- **Zero-Trust Auth & RBAC (`ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, `DRIVER`):**  
  Short-lived JWT access tokens (`15m`) paired with rotated, revocable persisted refresh tokens (`7d`, single-device or all-device logout). Every REST endpoint enforces explicit `@PreAuthorize` checks, and drivers are strictly isolated to their own assigned trips.
- **Zero-Leak Real-Time Credentials:**  
  WebSocket handshakes (`/ws/ops`) authenticate via single-use `30s` tickets (`POST /api/auth/ws-ticket`), and the Admin X-Ray SSE stream (`/api/ops/xray/metrics`) authenticates via `Authorization: Bearer` headers over `fetch` (`ReadableStream`) — never placing JWTs in URLs or server access logs.
- **Ephemeral Signed Tokens & Zero-PII Customer Links:**  
  QR Bridge routes (`/api/driver-bridge/live/**`) validate HMAC-signed 30-minute tokens. Public tracking links (`/api/public/track/**`) enforce expiry (`410 Gone` after TTL) and return sanitized shipment progress only — zero driver usernames, account metadata, or internal notes.
- **Per-IP & Per-User Rate Limiting:**  
  In-memory token-bucket `RateLimitFilter` registered inside the Spring Security filter chain (retaining CORS headers + `Retry-After` / `X-RateLimit-*` on `429 Too Many Requests`) across `/api/auth/*`, `/api/public/*`, `/api/driver-bridge/live/*`, and `/api/health`.
- **Fail-Fast Production Profile (`application-prod.properties`):**  
  `ProductionConfigValidator` aborts boot if `DB_*`, `JWT_SECRET` (`≥ 32` bytes, rejecting dev/placeholder substrings), or explicit non-wildcard CORS/WS allowlists are missing, or if static `FLOW_BOOTSTRAP_ADMIN_*` credentials are configured. `JPA_DDL_AUTO=validate` is locked, detailed `/actuator/**` metrics require `ADMIN`, and OpenAPI/Swagger is disabled by default (`OPENAPI_ENABLED=false`).
- **POD Upload & Android Release Hardening:**  
  Strict MIME/size (`5 MB` file / `6 MB` request) and camera-metadata checks on POD ingestion. Android release builds require a non-placeholder `https://` API URL (`verifyReleaseApiBaseUrl` Gradle task) and ship with R8 minification & resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`).

---

## `k6` Load Testing & Ingestion Benchmarks

FLOW ships with a real [`k6`](https://grafana.com/docs/k6/) load-testing suite in [`scripts/load-test/`](scripts/load-test/) simulating **200–500 concurrent virtual drivers** streaming GPS telemetry (`Idempotency-Key` + edge safety deltas) while dispatchers concurrently query `/api/dashboard/summary`, `/api/trips`, and `/api/drivers/safety-scores`.

### Profiles & Configured SLO Thresholds

| Profile | Driver Stream Scenario | Ops Board Scenario | Duration | Target Thresholds |
| :--- | :--- | :--- | :--- | :--- |
| **`smoke`** | `10` constant VUs | `3` constant VUs | `20s` | `http_req_failed < 1%`, `p(95) < 150ms` |
| **`standard`** *(default)* | Ramp `25 → 200 → 300 → 200 → 0` VUs | `15` constant VUs | `95s` | `http_req_failed < 1%`, `p(95) < 150ms` |
| **`stress`** | Ramp `50 → 250 → 500 → 200 → 0` VUs | `20` constant VUs | `135s` | `http_req_failed < 1%`, `p(95) < 150ms` |

### How to Run

**Windows (PowerShell):**
```powershell
$env:ADMIN_USERNAME = "demo_admin"
$env:ADMIN_PASSWORD = "FlowDemo!2026"
$env:DRIVER_USERNAME = "demo_driver"
$env:DRIVER_PASSWORD = "FlowDemo!2026"
.\scripts\load-test\run-load-test.ps1 -BaseUrl "http://localhost:8080" -Profile "standard"
```

**Linux / macOS:**
```bash
chmod +x scripts/load-test/run-load-test.sh
ADMIN_USERNAME=demo_admin ADMIN_PASSWORD='FlowDemo!2026' \
DRIVER_USERNAME=demo_driver DRIVER_PASSWORD='FlowDemo!2026' \
BASE_URL=http://localhost:8080 FLOW_LOAD_PROFILE=standard \
  ./scripts/load-test/run-load-test.sh
```

> **In-App Free-Tier Burst Proof (No `k6` Required):**  
> Open the live Web Console as **Admin**, press **`Ctrl+Shift+X`**, and click **Run 200-Vehicle Burst Test** (`POST /api/ops/xray/burst-test`). It injects **600 synthetic GPS pings** (`200 vehicles × 3 ticks`) into `TelemetryBatchWriter` and flushes them as **1 compressed batch** (`600.0×` DB write compression ratio) while live Micrometer counters (`flow.telemetry.pings.received`, `flow.telemetry.db.batches.written`) update over SSE.

### Verified Live Production Benchmarks (Railway + Neon PostgreSQL)

Measured directly against the live production deployment (`https://flow-production-6d55181e.up.railway.app`, **2026-12-08 UTC**, HTTPS client round-trip + server-side X-Ray counters; full multi-VU `k6` runs can be executed locally using the runners above):

| Workload / Endpoint | Test Condition | Measured Latency / Throughput | Result & Pipeline Telemetry |
| :--- | :--- | :--- | :--- |
| **`POST /api/ops/xray/burst-test`** | `vehicleCount: 200` (`600` synthetic GPS pings) | **`2 ms`** server-side flush (`264 ms` HTTPS RTT) | `600 pings → 1 DB batch`, `0` dropped pings, `bufferDepthAfter: 0`, cumulative **`95.8×`** DB write compression (`19,263` pings / `201` batches) |
| **`GET /api/ops/xray/snapshot`** | `5` sequential HTTPS probes | min `39 ms` · avg `46.0 ms` · **p95 `57 ms`** | `0%` errors, JVM heap **`84.6 / 692.2 MB`** (`12.2%`), server rolling API `p50: 35.9 ms` |
| **`GET /api/audit/verify-chain`** | `5` sequential HTTPS probes (`231` chained rows) | min `59 ms` · avg `64.2 ms` · **p95 `68 ms`** | `valid: true`, `firstBrokenRecordId: null`, full SHA-256 ledger recomputation |
| **`GET /api/dashboard/summary`** | `5` sequential HTTPS probes | min `62 ms` · avg `78.4 ms` · **p95 `133 ms`** | `0%` errors, within `< 150 ms` Ops Board SLO |

---

## Product Screenshots

### Web Operations Console

| Fleet Operations Overview | Live MapLibre Tracking & Trips |
| :---: | :---: |
| ![Fleet Operations Overview](docs/screenshots/web-dashboard.png) | ![Live MapLibre Tracking & Trips](docs/screenshots/web-live-map.png) |
| *Real-time KPI cards, live fleet map, and active execution board* | *Trip inspection drawer with live position & route playback* |

| Vehicle & Maintenance Management | |
| :---: | :---: |
| ![Vehicle & Maintenance Management](docs/screenshots/web-vehicles.png) | |
| *Fleet status filtering (`Available`, `In Use`, `Maintenance`) & scheduling* | |

### Android Driver App

| Driver Trip List | Live Map & GPS Tracking | Proof of Delivery (POD) & Issues |
| :---: | :---: | :---: |
| ![Android Driver Trip List](docs/screenshots/android-driver-trips.png) | ![Android Live Map & GPS Tracking](docs/screenshots/android-active-trip.png) | ![Android Proof of Delivery & Trip Issues](docs/screenshots/android-pod.png) |
| *Assigned, in-progress, and completed driver trips* | *Foreground GPS tracking with MapLibre OSM view* | *Trip completion, POD upload, and issue reporting* |

---

## Modern Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Backend (`backend/flow-backend/`)** | Kotlin 2.2, Java 21, Spring Boot 4.1.1, Spring Security (JWT Access + Refresh Rotation), Spring Data JPA, WebSocket (`/ws/ops`, `/ws/driver-bridge`), SSE (`/api/ops/xray/metrics`), Flyway (`V1`–`V8`), PostgreSQL 18 + PostGIS (`SRID 4326`), `springdoc-openapi` (`/v3/api-docs`), Actuator + Micrometer/Prometheus, Testcontainers |
| **Web Console & PWAs (`web/`)** | React 19, TypeScript 5.8, Vite 7, Tailwind CSS 4, TanStack Query 5, Zustand 5, MapLibre GL JS 5, `deck.gl` 9 (`@deck.gl/{core,layers,mapbox}`), `qrcode.react`, Lucide Icons, ESLint 9, Vitest 3, Playwright |
| **Android App (`android/`)** | Kotlin, Jetpack Compose Material 3, Hilt (DI), Room + WorkManager (offline GPS & idempotent safety queue), Foreground Location Service, `SensorManager` edge telematics (`TYPE_LINEAR_ACCELERATION`), Play Services Location, Retrofit 3 + OkHttp 5, DataStore, MockK + Turbine, R8/ProGuard |
| **Infra, Load & CI/CD** | Multi-stage Docker (`eclipse-temurin:21`, `node:22-alpine`, `nginx:1.27-alpine`), `docker-compose.prod.yml`, Vercel SPA rewrites (`web/vercel.json`), Railway backend support, `k6` stress suite, GitHub Actions 3-stack parallel CI |

---

## Quick Start (3 Steps)

**Prerequisites:** Docker Desktop (or Docker Engine + Compose), Java 21, Node.js 22+, and Android Studio (for the native Android app).

### 1. Launch PostgreSQL (`:5433`), Backend (`:8080`) & Web Console (`:5173`)

**Windows (PowerShell / CMD):**
```powershell
.\scripts\dev.ps1
```
*(or double-click `scripts\dev.bat`)*

**Linux / macOS:**
```bash
chmod +x scripts/dev.sh
./scripts/dev.sh
```

### 2. Sign In to the Web Console

Open **[http://localhost:5173](http://localhost:5173)**:
- **Local dev bootstrap account:** `admin` / `TestPassword-ChangeMe-123!`
- **Opt-in demo showcase accounts** *(when `FLOW_DEMO_SEED_ENABLED=true`)*: `demo_admin`, `demo_manager`, `demo_dispatcher`, `demo_driver` (password: `FlowDemo!2026`).

> [!WARNING]
> Bootstrap credentials are strictly disabled under `SPRING_PROFILES_ACTIVE=prod`. `ProductionConfigValidator` refuses to start the server if static bootstrap credentials are set or if `JWT_SECRET` / database credentials are weak or missing.

### 3. Run or Install the Android Driver App

- **Quick Install (Android Device):** Download the signed release APK directly from GitHub Releases: **[FLOW-v2.0.0-release.apk](https://github.com/aldxynnn/FLOW/releases/download/v2.0.0/FLOW-v2.0.0-release.apk)**.
- **Build from Source (Android Studio):**
  1. Copy `android/gradle.properties.example` to `android/gradle.properties` *(never commit to Git)*.
  2. Open `android/` in **Android Studio** and run the `app` configuration on an emulator (auto-connects to `http://10.0.2.2:8080/api/`).

---

## Role-Based Access Control (RBAC)

| Role | Key Capabilities |
| :--- | :--- |
| **`ADMIN`** | Full user/role lifecycle, Engineering X-Ray (`Ctrl+Shift+X`, 1Hz SSE + burst test), `/actuator/prometheus`, SHA-256 Audit Ledger verification, Voice AI Dispatcher, Simulator & Chaos, PostGIS geofence CRUD, trips, vehicles, reports & CSV export. |
| **`FLEET_MANAGER`** | Trip creation/management, vehicle & maintenance lifecycle, PostGIS geofence CRUD/drawing, POD inspection & 3-layer audit review, reports & CSV export, SHA-256 Audit Ledger verification. |
| **`DISPATCHER`** | Live 3D Operations Map, trip assignment/reassignment, Digital Twin Simulator & Chaos Injector, Voice AI Dispatcher (`Ctrl+K`), Phone-as-a-Truck QR Bridge pairing, Cold-Chain alerts, Time-Machine Replay, Driver Safety Scores, issue triage. |
| **`DRIVER`** | Scoped strictly to own assigned trips in Android app: start/complete trip, Foreground GPS tracking, on-device `DrivingSafetyMonitor`, offline Room + WorkManager sync (`Idempotency-Key`), compressed POD photo upload, and issue reporting. |

---

## Production Deployment (Docker / Railway / Vercel)

### Option A — Self-Hosted Docker Stack (`docker-compose.prod.yml`)

```bash
# Required env vars in uncommitted .env or secret manager:
# POSTGRES_PASSWORD, JWT_SECRET (>= 32 bytes),
# FLOW_CORS_ALLOWED_ORIGINS, FLOW_WEBSOCKET_ALLOWED_ORIGINS
# Optional v2.0 env vars: GEMINI_API_KEY, GEMINI_MODEL, FLOW_DEMO_SEED_ENABLED,
# FLOW_SIMULATOR_AUTO_START, OSRM_BASE_URL, OSRM_ENABLED, OSRM_TIMEOUT_MS

docker compose -f docker-compose.prod.yml config --quiet
docker compose -f docker-compose.prod.yml up -d --build
```

Nginx (`web/nginx.conf`) serves the SPA, proxies `/api/` and `/ws/` (`wss://` behind your TLS terminator), and disables buffering on `/api/ops/xray/metrics` for live 1Hz SSE delivery.

### Option B — Managed Cloud (Railway Backend + Neon PostGIS + Vercel Web)

- **Backend (Railway, root `backend/flow-backend`):** Set `SPRING_PROFILES_ACTIVE=prod`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (`≥ 32` random bytes), `FLOW_CORS_ALLOWED_ORIGINS`, `FLOW_WEBSOCKET_ALLOWED_ORIGINS`, plus optional `GEMINI_API_KEY`, `GEMINI_MODEL=gemini-2.5-flash`, `FLOW_DEMO_SEED_ENABLED=true` (for live recruiter demos), `OSRM_BASE_URL=https://router.project-osrm.org`, `OPENAPI_ENABLED=false`. Ensure `FLOW_BOOTSTRAP_ADMIN_*` variables are **unset**.
- **Web Console (Vercel, root `web`):** Set `VITE_API_BASE_URL=https://<your-railway-domain>/api`. [`web/vercel.json`](web/vercel.json) handles SPA rewrites so QR deep links (`/driver-live/:token`) and customer links (`/track/:token`) load cleanly without 404s.

See [`.env.example`](.env.example) for the complete reference of every supported variable.

---

## Local Verification & CI Quality Gates

`.github/workflows/ci.yml` executes 3 parallel jobs on every push/PR to `main` (**Backend**, **Web**, **Android**):

```bash
# 1. Repository structure & config invariants (PowerShell)
powershell -ExecutionPolicy Bypass -File scripts/validate.ps1

# 2. Backend — unit tests + PostgreSQL Testcontainers + bootJar
cd backend/flow-backend && ./gradlew test bootJar --no-daemon

# 3. Web Console — ESLint, tsc, Vitest, Vite build, Playwright E2E
cd web && npm run lint && npm run typecheck && npm run test && npm run build && npm run test:e2e

# 4. Android — unit tests, Lint, Debug APK (& Release R8 verification)
cd android && ./gradlew testDebugUnitTest lintDebug assembleDebug --no-daemon
cd android && ./gradlew assembleRelease -PFLOW_RELEASE_API_BASE_URL=https://your-api.example.com/api/ --no-daemon
```

---

## Repository Structure

```text
FLOW/
├── .github/workflows/ci.yml      # 3-stack parallel CI (Backend, Web + Playwright, Android)
├── backend/flow-backend/         # Spring Boot 4 + Kotlin + Flyway (V1–V8) + Dockerfile
├── web/                          # React 19 + TS + MapLibre + deck.gl + Playwright + vercel.json + nginx.conf
├── android/                      # Jetpack Compose + Hilt + Room + WorkManager + SensorManager + R8
├── scripts/
│   ├── dev.{ps1,bat,sh}          # One-command cross-platform local dev launcher
│   ├── validate.ps1              # Repo layout, port 5433, secret-hygiene & web checks
│   └── load-test/                # k6 telemetry-stress.js + PowerShell/Bash runners
├── docs/
│   ├── ARCHITECTURE.md           # Full v2.0 system architecture & fallback matrix
│   ├── ROADMAP.md                # Completed v1.0 & v2.0 phase checklist
│   ├── MAPS-NO-BILLING.md        # Zero-billing OpenFreeMap / OSM maps policy
│   ├── AUDIT.md                  # Historical engineering audit log
│   ├── media/                    # Live v2.0 demo GIF & feature showcase captures
│   └── screenshots/              # Verified Web & Android product captures
├── docker-compose.yml            # Local PostgreSQL 18 (host port 5433)
├── docker-compose.prod.yml       # Production stack (postgres + backend + web)
├── .env.example                  # Complete environment variable reference
└── RELEASE-NOTES.md              # v2.0.0 & v1.0.0 release notes
```
