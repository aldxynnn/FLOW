<p align="center">
  <img src="docs/screenshots/web-tour-light.webp" alt="FLOW — Offline-First Fleet Operations Platform with Interactive 3D Truck Tour" width="100%" />
</p>

<h1 align="center">FLOW</h1>

<p align="center">
  <strong>Offline-first fleet management and logistics operations platform uniting a native Android driver app, a real-time web operations console with an interactive 3D product tour, and a Spring Boot 4 / PostGIS backend.</strong>
</p>

<p align="center">
  <a href="https://flow-fleet-operations.vercel.app/demo"><strong>Try Instant Web Demo (No Login)</strong></a>
  &nbsp;&middot;&nbsp;
  <a href="https://flow-fleet-operations.vercel.app/">Live Web &amp; 3D Tour</a>
  &nbsp;&middot;&nbsp;
  <a href="https://github.com/aldxynnn/FLOW/releases/latest/download/FLOW-Android.apk">Download Android APK</a>
  &nbsp;&middot;&nbsp;
  <a href="https://flow-production-6d55181e.up.railway.app/api/health">Backend Health</a>
  &nbsp;&middot;&nbsp;
  <a href="docs/ARCHITECTURE.md">Architecture</a>
</p>

<p align="center">
  <a href="https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml"><img src="https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml/badge.svg" alt="FLOW CI" /></a>
  <a href="https://github.com/aldxynnn/FLOW/releases/latest"><img src="https://img.shields.io/github/v/release/aldxynnn/FLOW?color=FF5618&label=release" alt="Latest Release" /></a>
  <a href="https://flow-fleet-operations.vercel.app/"><img src="https://img.shields.io/badge/web-Vercel-191B1E?logo=vercel&logoColor=white" alt="Vercel Production" /></a>
  <img src="https://img.shields.io/badge/Android-Kotlin_%26_Compose-191B1E?logo=android&logoColor=FF5618" alt="Android Kotlin & Jetpack Compose" />
  <img src="https://img.shields.io/badge/Backend-Spring_Boot_4_%2B_PostGIS-191B1E?logo=springboot&logoColor=white" alt="Spring Boot 4 + PostGIS" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-475569" alt="MIT License" /></a>
</p>

---

FLOW helps logistics teams plan routes, dispatch vehicles, track active deliveries in real time, and verify proof of delivery without losing data in low-connectivity corridors. Field drivers operate a native Kotlin / Jetpack Compose Android app that queues trip transitions and GPS telemetry locally in Room and replays them in strict per-trip FIFO order via WorkManager when signal returns. Dispatchers monitor live positions, PostGIS geofences, driver safety scores, vehicle maintenance, and customer tracking links from a React / TypeScript operations console backed by Spring Boot 4 and PostgreSQL + PostGIS.

## Experience FLOW

| Entry Point | Link | Notes |
| :--- | :--- | :--- |
| **Instant Web Demo (No Login)** | [flow-fleet-operations.vercel.app/demo](https://flow-fleet-operations.vercel.app/demo) | Isolated in-memory dispatcher workspace; zero API or WebSocket traffic, resets on reload |
| **Live Web & 3D Product Tour** | [flow-fleet-operations.vercel.app](https://flow-fleet-operations.vercel.app/) | Five-chapter interactive Three.js WebGL2 truck tour with cab view, 30s guided film, and persistent dark/light theme |
| **Sample Customer Tracking** | [flow-fleet-operations.vercel.app/demo/track/4](https://flow-fleet-operations.vercel.app/demo/track/4) | Sanitized delivery status page showing timeline, route, and proof of delivery without driver PII |
| **Live Operations Sign-In** | [flow-fleet-operations.vercel.app/login](https://flow-fleet-operations.vercel.app/login) | Connects directly to the hosted Railway Spring Boot + PostGIS API (`https://flow-production-6d55181e.up.railway.app/api/`) |
| **Android Driver App (APK)** | [Direct Download (`FLOW-Android.apk`)](https://github.com/aldxynnn/FLOW/releases/latest/download/FLOW-Android.apk) | Signed release APK ([GitHub Releases & SHA-256](https://github.com/aldxynnn/FLOW/releases/latest)); connects to the shared Railway demo backend (`demo_driver`) |
| **Backend Health Probe** | [`/api/health`](https://flow-production-6d55181e.up.railway.app/api/health) | Live Spring Boot 4 health endpoint on Railway |
| **Full Visual Gallery** | [docs/SCREENSHOTS.md](docs/SCREENSHOTS.md) | All 21 desktop (`1440×900`), mobile (`390×844`), and Android captures |

### Demo Isolation vs. Shared Railway Environment

FLOW clearly separates its two demo paths so reviewers can evaluate both frontend ergonomics and live multi-client synchronization safely:

- **Isolated Web Demo (`/demo` and `/demo/track/4`):** Executes entirely inside the browser tab against an in-memory fixture (`web/src/demo/`). It never initiates authenticated REST calls, never opens a WebSocket session, and never mutates the hosted database. Reloading starts a clean session.
- **Live Shared Railway Backend (Android APK & `/login`):** Both the signed Android demo APK and the authenticated web console at `flow-fleet-operations.vercel.app` talk to the same Railway backend (`https://flow-production-6d55181e.up.railway.app/api/` and `wss://flow-production-6d55181e.up.railway.app/ws/ops`). The public `demo_driver` account is restricted strictly to `ROLE_DRIVER` (assigned trips only; admin, user management, vehicle, geofence, dashboard summary, and audit endpoints return `403 Forbidden`). A nightly `DemoShowcaseMaintenance` job closes abandoned demo trips and ensures a clean active showcase route.

---

## Product Preview

### Interactive 3D Truck Tour & Cab Inspection

| Interactive Cab Interior View | Optional Dark Studio Mode |
| :---: | :---: |
| ![FLOW 3D Cab Interior View](docs/screenshots/web-tour-cab.webp) | ![FLOW 3D Truck Tour in Dark Mode](docs/screenshots/web-tour-dark.webp) |

### Web Operations Console (Light & Dark Modes)

| Operations Overview (Light Mode) | Operations Overview (Dark Mode) |
| :---: | :---: |
| ![FLOW Web Operations Overview Light](docs/screenshots/web-overview-light.webp) | ![FLOW Web Operations Overview Dark](docs/screenshots/web-overview-dark.webp) |

| Proof of Delivery & Waybill Drawer | Sanitized Customer Tracking (`/track/:token`) |
| :---: | :---: |
| ![FLOW Proof of Delivery Drawer](docs/screenshots/web-pod-drawer.webp) | ![FLOW Customer Tracking View](docs/screenshots/web-customer-tracking.webp) |

### Native Android Driver App (Kotlin & Jetpack Compose)

| Sign In | Driver Home Waybill | Active Trip & Live Map | Proof of Delivery |
| :---: | :---: | :---: | :---: |
| ![Android Sign In](docs/screenshots/android-login.webp) | ![Android Driver Home](docs/screenshots/android-home.webp) | ![Android Active Trip Map](docs/screenshots/android-active-trip.webp) | ![Android Proof of Delivery](docs/screenshots/android-pod.webp) |

### Responsive Mobile Web (`390×844`)

| Mobile 3D Tour | Mobile Overview | Mobile Trips | Mobile Customer Tracking |
| :---: | :---: | :---: | :---: |
| ![Mobile 3D Tour](docs/screenshots/mobile-tour.webp) | ![Mobile Operations Overview](docs/screenshots/mobile-overview.webp) | ![Mobile Trips Manifest](docs/screenshots/mobile-trips.webp) | ![Mobile Customer Tracking](docs/screenshots/mobile-tracking.webp) |

See [docs/SCREENSHOTS.md](docs/SCREENSHOTS.md) for all 21 screenshots, including the unified Sign-In screen, Trips manifest, Vehicles maintenance view, Reports & CSV summary, Android Trips manifest, and Android Account view.

---

## Key Capabilities

### Android Driver Experience
- **Offline-First Trip & Telemetry Queue:** Start trips, record GPS fixes, and complete deliveries without cellular reception. `Room` persists ordered actions and `WorkManager` (`HiltWorker`) replays them with per-trip FIFO blocking and UUID `Idempotency-Key` headers upon reconnection.
- **Foreground GPS & Edge Telematics:** `LocationService` collects location updates via `FusedLocationProviderClient`, filters stale (`> 60s`) or low-accuracy (`> 100m`) fixes, and feeds `DrivingSafetyMonitor` (linear accelerometer + 5–20s GPS speed deltas) using a safety formula aligned 1:1 with the backend.
- **Native MapLibre Route View:** Embedded `MapLibre GL` WebView with OpenFreeMap Positron vector tiles (zero Google Maps API keys or billing required) and automatic route/position updates.
- **Proof of Delivery Compression:** Camera and gallery captures are EXIF-normalized, resized to at most `1280px`, and compressed to `<= 1 MB` JPEG before multipart upload.
- **Encrypted Session & Role Adaptation:** Access and refresh tokens are encrypted via Android Keystore AES-256-GCM (`TokenCrypto`). Concurrent `401` responses coordinate through a single synchronized refresh call (`TokenAuthenticator`), and account switches clear cached trips and queued actions.

### Web Operations Console & 3D Tour
- **Interactive 3D Product Tour (`/`):** Five-chapter scroll-driven Three.js WebGL2 freight tour featuring rotatable tractor/container materials, interactive cab interior view, 30-second guided playback, synchronized day/night studio lighting, and instant static-image fallback for reduced motion or browsers without WebGL2.
- **Real-Time Fleet Map & Dispatch:** Native MapLibre GL GeoJSON fleet map over a single authenticated WebSocket connection (`/ws/ops` via 30-second single-use tickets), stale-GPS filters, `Ctrl+K` / `Cmd+K` quick trip finder, printable consignment waybills, and automatic OSM raster + 2D SVG WebGL fallbacks.
- **Geofencing, Vehicles, Safety & Reports:** Draw and manage PostGIS polygon geofences (`HUB`, `WAREHOUSE`, `COLD_STORAGE`, `RESTRICTED`), track vehicle maintenance schedules, inspect driver safety leaderboards, review SHA-256 audit chains, and export formula-safe CSV reports aligned with active filters.
- **Persistent Dark & Light Themes:** Theme preference persists across the 3D tour, sign-in, workspace views, customer tracking links, reloads, and tabs while keeping printed waybills on white paper.

### Backend Platform (Spring Boot 4 + PostGIS)
- **Strict Trip & Fleet Consistency:** Pessimistic row locks (`PESSIMISTIC_WRITE`) prevent vehicle double-booking and concurrent transition races across `ASSIGNED -> IN_PROGRESS -> COMPLETED / CANCELLED`.
- **Batched Telemetry Ingestion:** `TelemetryBatchWriter` buffers GPS points in a bounded queue (`10,000` capacity) and flushes to PostgreSQL every 3 seconds via `JdbcTemplate.batchUpdate()` with `inFlight` read-your-writes merging and impossible GPS jump filtering (`> 200 km/h`).
- **2-Layer POD Verification & Public Tracking:** Validates image MIME types, magic bytes, and 5 MB limits plus optional Gemini Vision inspection outside database transactions. Customer tracking links (`/api/public/track/{token}`) expire automatically and exclude driver usernames, internal IDs, vehicle plates, and internal notes.

---

## Role-Based Access

| Role | Primary Surface | Verified Permissions |
| :--- | :--- | :--- |
| **`ADMIN`** | Web Console / Android | Full fleet operations, user management (`/api/users`), audit logs & SHA-256 chain verification (`/api/audit-logs`, `/api/audit/verify-chain`), actuator metrics |
| **`FLEET_MANAGER`** | Web Console / Android | Trip creation, vehicle & maintenance management, geofence administration, reports & CSV export, audit log inspection, in-progress trip cancellation |
| **`DISPATCHER`** | Web Console / Android | Live fleet overview, trip assignment, assigned-trip cancellation, tracking link issuance, issue resolution, reports & CSV export |
| **`DRIVER`** | Native Android / Web | Strictly scoped to own assigned trips: start/complete trips, submit GPS telemetry, upload proof of delivery, report trip issues |

---

## System Architecture

```mermaid
flowchart LR
    subgraph Clients["Clients"]
        AND["Android Driver App<br/>Kotlin · Compose · Room · WorkManager"]
        WEB["Web Operations Console & 3D Tour<br/>React 19 · TypeScript · Three.js · MapLibre"]
        CUST["Customer Tracking Link<br/>/track/:token (Read-Only, Zero PII)"]
    end

    subgraph API["Spring Boot 4 Backend (Railway)"]
        SEC["Spring Security<br/>JWT Rotation · RBAC · Rate Limits · WS Tickets"]
        CORE["Trips · Vehicles · Geofences · POD · Safety · Audit"]
        BATCH["TelemetryBatchWriter<br/>JdbcTemplate.batchUpdate (3s)"]
        WS["OpsEventBroadcaster<br/>/ws/ops (afterCommit)"]
    end

    subgraph Storage["Persistence"]
        PG[("PostgreSQL 17 + PostGIS 3.5<br/>Flyway V1–V9")]
        PODFS[("POD Media Storage")]
    end

    AND -->|"HTTPS + Bearer JWT + Idempotency-Key"| SEC
    WEB -->|"HTTPS + WSS (Single-Use Ticket)"| SEC
    CUST -->|"GET /api/public/track/{token}"| SEC
    SEC --> CORE
    CORE --> BATCH --> PG
    CORE --> PG
    CORE --> PODFS
    CORE --> WS -.->|"Live Fleet Events"| WEB
```

Full component diagrams, offline queue state rules, concurrency locking, and architectural trade-offs are documented in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Offline-First Synchronization

1. **Per-Trip Ordering Guard:** Before issuing a direct online call, `TripRepository` checks `offlineQueue.hasPendingForTrip(tripId)` so fresh GPS fixes or trip completions cannot overtake queued earlier transitions.
2. **Durable Local Persistence:** Failed `START`, `LOCATION` (carrying `recordedAtIso`, safety deltas, and a UUID `idempotencyKey`), and `COMPLETE` actions are written to Room (`offline_actions`) and scheduled via network-constrained WorkManager `SyncWorker`.
3. **Deterministic Replay & Idempotency:** `OfflineSyncProcessor` executes under a `Mutex` with per-trip FIFO blocking (`blockedTripIds`) and a retry cap (`MAX_RETRY_ATTEMPTS = 10`). On the backend, `idempotency_keys` ensures timed-out retries are never double-counted in driver safety scores or duplicated in route history.
4. **Session Hygiene:** `401` responses pause sync and preserve queued work until re-authentication, whereas explicit sign-out or switching to another driver account cancels pending work and wipes both cached trips and the Room queue.

---

## Technology Stack

| Layer | Technologies & Verified Versions |
| :--- | :--- |
| **Android Driver App** | Kotlin, Jetpack Compose (BOM `2026.02.01`, Material 3), Hilt `2.60.1`, Room `2.8.5`, WorkManager `2.11.2`, Retrofit `3.0.0`, OkHttp `5.5.1`, DataStore `1.2.1`, Play Services Location `21.4.0`, MapLibre GL `5.20.0`, `minSdk 26`, `targetSdk 37` |
| **Web Operations Console** | React `19.1.0`, TypeScript `5.8.3`, Vite `6.3.5`, Tailwind CSS `4.1.6`, TanStack Query `5.76.1`, Zustand `5.0.5`, MapLibre GL `5.5.0`, Three.js `0.188.0` |
| **Backend & Spatial DB** | Kotlin `2.2.10`, Java `21`, Spring Boot `4.1.1`, Spring Security (JJWT `0.12.7`), Spring WebSocket, Actuator + Prometheus, Flyway (`V1`–`V9`), PostgreSQL `17` + PostGIS `3.5` |
| **Testing & QA** | JUnit 5 + Testcontainers (`postgis/postgis:17-3.5`), Robolectric `4.14.1` + MockK `1.14.13` + Turbine `1.2.1`, Vitest `5.1.2` + Testing Library, Playwright `1.65.2`, k6 load test suite |
| **Deployment & CI/CD** | Vercel (Web), Railway (Backend + PostGIS), GitHub Actions ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)), GitHub Releases (`FLOW-Android.apk` + `.sha256`) |

---

## Security Highlights

- **Token & Session Hardening:** Short-lived JWT access tokens (`15m`) paired with pessimistically locked rotated refresh tokens (`7d`) with token-family reuse detection (`AUTH_REFRESH_REUSE_DETECTED`). Android stores tokens encrypted with Android Keystore AES-256-GCM and excludes DataStore/Room/shared preferences from cloud backup and device transfer (`backup_rules.xml`, `data_extraction_rules.xml`).
- **WebSocket & API Protection:** Browsers exchange Bearer JWTs for single-use 30-second tickets (`POST /api/auth/ws-ticket`) before upgrading `/ws/ops` so JWTs never appear in query strings or proxy logs. In-memory TTL/LRU rate limits protect auth (`IP + username`), telemetry, POD upload, audit verification, WS ticket issuance, and public tracking.
- **Tamper-Evident Audit Chain:** Security and operational mutations write to a SHA-256 hash-chained `audit_logs` table serialized under `PROPAGATION_REQUIRES_NEW` and PostgreSQL `pg_advisory_xact_lock`, verifiable via `GET /api/audit/verify-chain`.
- **Production Guardrails:** `ProductionConfigValidator` fails startup in `prod` if weak DB/JWT secrets, wildcard CORS/WS origins, or static bootstrap admin credentials are present. OpenAPI/Swagger is disabled by default (`OPENAPI_ENABLED=false`), Actuator detail endpoints require `ADMIN`, CSV exports neutralize spreadsheet formulas, and web hosting enforces strict `Content-Security-Policy`, `X-Content-Type-Options`, `X-Frame-Options`, and `Referrer-Policy` headers.
- **Android Release Hardening:** Release builds enforce HTTPS-only endpoints (`cleartextTrafficPermitted="false"`), reject `localhost`/`127.0.0.1`/`10.0.2.2` and placeholder URLs at build time, enable R8 minification and resource shrinking, scope `ACCESS_LOCAL_NETWORK` to debug manifests only, gate WebView console logs on `BuildConfig.DEBUG`, and read release signing credentials exclusively from gitignored `android/keystore.properties` or environment variables.

---

## Local Development

**Prerequisites:** Docker, Java 21, Node.js 22+, and Android Studio / Android SDK (for Android builds).

### Quick Start (Full Local Stack)

```powershell
# Windows: starts PostgreSQL + PostGIS (:5433), Spring Boot (:8080), Vite web console (:5173)
.\scripts\dev.ps1
```

```bash
# Linux / macOS
chmod +x scripts/dev.sh && ./scripts/dev.sh
```

Sign in at `http://localhost:5173/login` with the local bootstrap admin (`admin` / `TestPassword-ChangeMe-123!`, or set `FLOW_DEMO_SEED_ENABLED=true` to seed demo accounts and trips). To preview only the web tour and isolated `/demo` workspace on Windows without Docker, run [`Review-FLOW.cmd`](Review-FLOW.cmd) (or `cd web && npm ci && npm run dev` on any OS).

### Environment Configuration

All backend and web environment variables are documented with safe placeholders in [`.env.example`](.env.example). Never commit `.env`, `android/gradle.properties`, `android/local.properties`, `android/keystore.properties`, or keystore binaries (`*.jks`, `*.keystore`, `*.p12`, `*.pfx`).

### Android Build & Release Signing

Copy the local templates before building:

```bash
cd android
cp gradle.properties.example gradle.properties
```

- **Debug build (defaults to Railway; pass `-PFLOW_DEBUG_API_BASE_URL=http://10.0.2.2:8080/api/` for local emulator backend):**
  ```bash
  ./gradlew testDebugUnitTest lintDebug assembleDebug
  ```
- **Signed release build:** Copy [`android/keystore.properties.example`](android/keystore.properties.example) to `android/keystore.properties` (gitignored) or supply `FLOW_RELEASE_STORE_FILE`, `FLOW_RELEASE_STORE_PASSWORD`, `FLOW_RELEASE_KEY_ALIAS`, and `FLOW_RELEASE_KEY_PASSWORD` via environment variables, then run:
  ```bash
  ./gradlew assembleRelease \
    -PFLOW_RELEASE_API_BASE_URL=https://flow-production-6d55181e.up.railway.app/api/ \
    -PFLOW_REQUIRE_RELEASE_SIGNING=true
  ```
  For public demo builds only, pass `-PFLOW_DEMO_MODE=true` alongside the public demo password (`FLOW_DEMO_PASSWORD`). Production customer builds should leave `FLOW_DEMO_MODE=false`.

---

## Testing & Quality

[GitHub Actions](.github/workflows/ci.yml) runs all three validation suites on every pull request and push to `main`:

| Suite | Scope | Verified Tests |
| :--- | :--- | :---: |
| **Backend (`backend/flow-backend`)** | Auth/JWT/RBAC, trip lifecycle, concurrency locks, PostGIS geofences (`Testcontainers`), POD verification pipeline, SHA-256 audit hash chain, JDBC telemetry batch writer, rate limiter, production config validator, demo maintenance | **68 passing** |
| **Android (`android`)** | `FlowViewModel`, `TripRepository` offline queuing & logout hygiene, `OfflineSyncProcessor` FIFO ordering, `SyncPolicy`, concurrent `401` `TokenAuthenticator`, Room `MIGRATION_1_2` (Robolectric), `PodImageCompressor`, `DrivingSafetyEngine` + `lintDebug` (0 non-dependency warnings) | **45 passing** |
| **Web Unit & Component (`web`)** | API client & refresh flight deduplication, WebSocket client & single-connection hook, RBAC guards, GPS staleness, geofences, driver safety, POD audit, SHA-256 ledger, public tracking, WebGL fallback, report summaries, 3D tour timeline | **39 passing** |
| **Web Browser E2E (`web/e2e`)** | Playwright Chromium suites across desktop (`1280px` / `1440px`) and mobile (`320px` / `360px` / `390px`) covering 3D tour navigation, reduced motion, no-WebGL fallback, persistent dark/light theme, isolated `/demo`, printable waybill, dispatch lifecycle, account switch isolation, and public tracking | **12 passing** |
| **Total** | Full-stack automated verification | **164 passing** |

Run the repository invariant validator on Windows with `.\scripts\validate.ps1`.

---

## Deployment & Releases

- **Web Production (Vercel):** Auto-deployed from `main` using [`web/vercel.json`](web/vercel.json) (`https://flow-fleet-operations.vercel.app/`), defaulting production API traffic to `https://flow-production-6d55181e.up.railway.app/api`.
- **Backend Production (Railway):** Containerized Spring Boot 4 application ([`backend/flow-backend/Dockerfile`](backend/flow-backend/Dockerfile)) backed by managed PostgreSQL + PostGIS with Flyway migrations `V1`–`V9`.
- **Android Releases (GitHub Releases):** Published on [GitHub Releases](https://github.com/aldxynnn/FLOW/releases/latest) with stable direct-download asset `FLOW-Android.apk` and companion `FLOW-Android.apk.sha256` checksum. See [`RELEASE-NOTES.md`](RELEASE-NOTES.md) for full version history.

---

## Known Limitations

- **Single-instance in-memory state:** WebSocket sessions, rate-limit buckets, and the 3-second GPS batch buffer reside in JVM memory. Horizontal scaling beyond one backend replica requires externalizing those components to Redis or a message broker.
- **Local disk POD media storage:** Uploaded proof-of-delivery photos are stored on the backend container volume rather than S3/R2 object storage.
- **Online POD photo uploads:** Trip starts, GPS telemetry, and completions queue offline, while multipart POD photo upload currently requires an active network connection.
- **Fixed telematics thresholds:** On-device harsh-braking and rapid-acceleration thresholds assume a dashboard/mount orientation and do not auto-calibrate for loose pockets.

---

## Documentation

| Document | Contents |
| :--- | :--- |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | System topology, offline-first queue guarantees, backend concurrency, 3D tour architecture, and engineering trade-offs |
| [docs/SCREENSHOTS.md](docs/SCREENSHOTS.md) | Complete 21-image visual gallery across desktop web, mobile web, and native Android |
| [DESIGN.md](DESIGN.md) | Brand identity, color/typography tokens, waybill conventions, and UX rules |
| [docs/MAPS-NO-BILLING.md](docs/MAPS-NO-BILLING.md) | No-billing MapLibre GL + OpenStreetMap tile setup and live GPS auto-follow rules |
| [RELEASE-NOTES.md](RELEASE-NOTES.md) | Full semantic release history (`v3.0.0` back to `v1.0.0`) |
| [.env.example](.env.example) | Complete backend and web environment variable reference |

---

## License

Licensed under the [MIT License](LICENSE). Built by [Aldiyanto](https://github.com/aldxynnn).
