# FLOW — Release Notes

## v2.0.0 — Real-Time 3D Fleet Dispatch & Edge Telematics Platform

**FLOW v2.0.0** elevates the full-stack fleet platform (**Kotlin / Spring Boot 4**, **React 19 + TypeScript**, **Android Jetpack Compose**) into a real-time **3D Spatial Intelligence & Autonomous Operations OS** built around 6 major engineering pillars, zero-downtime additive Flyway migrations (`V4`–`V8`), deterministic free-tier fallbacks, and hardened production security.

### Pillar 1 — 3D Tactical Digital Twin, Chaos Injector & Customer Live Tracking
- **3D Map Engine (`MapLibre GL JS` + `deck.gl`):** Bright commercial OpenFreeMap Positron vector base map with 3D building extrusions (`fill-extrusion`), automatic OSM raster fallback, and GPU-accelerated `deck.gl` overlays (`IconLayer` directional arrows, `PathLayer` active/detour routes, extruded `PolygonLayer` hazard volumes, and geofence zones).
- **Real-Road Fleet Simulator:** Opt-in, in-memory Digital Twin (`FleetSimulatorService` + `OsrmRoutingService`) animating 20–50 `STANDARD` and `COLD_CHAIN` vehicles across Indonesian Trans-Java corridors (Jakarta–Bandung–Semarang–Surabaya) at 1-second `/ws/ops` ticks, with cached 4-second OSRM routing and deterministic interpolation fallback.
- **God-Mode Chaos Injector:** Admin/Dispatcher slide-over drawer (`Simulation & Chaos`) supporting live flood/roadblock hazard injection with automatic detour rerouting (`HAZARD_REROUTE`), engine breakdown simulation with Autonomous Rescue Optimizer handoff dispatch (`RESCUE_DISPATCHED`), and 15-second GPS deadzone buffering with idempotent burst-sync (`DEADZONE_SYNCED`).
- **Public Customer Live Tracking (`/track/:token`):** Zero-login, expiring signed tracking links (`GET /api/public/track/{token}`, `V4` migration) displaying live map position, ETA, progress bar, shipment timeline, and verified POD — strictly excluding driver PII and internal notes.

### Pillar 2 — Instant "Phone-as-a-Truck" QR Bridge (PWA) & 3-Layer Anti-Fraud Vision AI POD
- **QR Bridge Pairing (`POST /api/driver-bridge/pair`):** Generates HMAC-signed 30-minute ephemeral pairing tokens rendered as scannable QR codes (`qrcode.react`) with live connection status (`WAITING` -> `CONNECTED` -> `STREAMING`).
- **Mobile-First Driver Live PWA (`/driver-live/:token`):** Streams real browser GPS (`watchPosition`), heading, and speed over WebSocket (`/ws/driver-bridge`) with REST + `localStorage` offline retry queue fallback, plus camera-only POD capture (`capture="environment"`).
- **3-Layer Anti-Fraud POD Pipeline (`V5__pod_verifications.sql`):**
  1. **Geo-Lock:** Haversine distance verification flagging captures `> 150 m` from destination (`OUT_OF_GEOFENCE`).
  2. **Integrity:** Strict MIME type, file size, and camera metadata validation.
  3. **Vision AI Audit:** Gemini 2.5 Flash Vision assessment returning `VERIFIED` / `NEEDS_REVIEW` / `REJECTED`, confidence score, and extracted waybill, with deterministic local image heuristic fallback when `GEMINI_API_KEY` is unset.

### Pillar 3 — PostGIS Real-Time Geofencing & Cold-Chain / Anti-Theft Anomaly Engine
- **PostGIS Spatial Engine (`V6__geofences_and_cold_chain.sql`):** Conditional `postgis` extension enablement with SRID 4326 polygon geometry + `GIST` spatial index (`ST_Contains`) and automatic pure-JVM ray-casting fallback when running on plain PostgreSQL. Supports CRUD, map polygon drawing, toggle, live `GEOFENCE_ENTER` / `GEOFENCE_EXIT` alerts, and automatic `dwell_seconds` tracking.
- **Cold-Chain IoT & Anti-Theft Alerts:** Evaluates `cargoTempCelsius`, `doorOpen`, and `fuelPercent` in real time. Emits `THERMAL_EXCURSION` alerts outside `2.0°C–8.0°C` with `timeToSpoilageMinutes` + nearest `COLD_STORAGE` recommendation, and critical `CARGO_THEFT_RISK` alerts for unauthorized door openings outside `HUB`/`WAREHOUSE` zones.

### Pillar 4 — Voice-Controlled AI Operations Dispatcher
- **Agentic Tool-Calling Backend (`POST /api/ops/ai-dispatch/command`):** Gemini Function Calling executing 6 strictly validated, RBAC-checked tools (`create_hazard_zone`, `reroute_affected_trips`, `prioritize_cold_chain_fleet`, `find_rescue_vehicle`, `draft_delay_notifications`, `query_fleet_summary`) with step-by-step `executionTrace` timing and 3D map mutation directives.
- **Deterministic Bilingual Fallback:** Parses operational commands in both Indonesian (`id-ID`) and English (`en-US`) locally when `GEMINI_API_KEY` is absent or rate-limited.
- **Floating Command Palette (`Ctrl+K`):** Web Speech API voice input, text input, 3 one-click demo command chips, live execution trace cards, and PII-free customer delay notification drafts with copy actions.

### Pillar 5 — Global Fleet Time Machine & SHA-256 Tamper-Proof Audit Ledger
- **Cryptographic Audit Chain (`V7__audit_log_hash_chain.sql`):** Every `audit_logs` entry computes and chains `SHA-256(prev_hash|timestampMillis|actor|action|canonicalPayload)` transactionally (with deterministic backfill for existing rows). `GET /api/audit/verify-chain` verifies the full chain and pinpoints `firstBrokenRecordId` on any tampering.
- **Global Fleet Time-Machine Replay (`GET /api/ops/replay`):** Toggleable `LIVE` / `REPLAY` bottom scrubber with `5m` / `15m` / `1h` windows, `Play/Pause`, `1x / 4x / 16x` speed controls, synchronized multi-vehicle 3D replay, and clickable anomaly timeline ticks.

### Pillar 6 — Buffered Telemetry, Engineering X-Ray, `k6` Load Suite & Android Edge Telematics
- **Buffered Batch Persistence (`TelemetryBatchWriter`):** Bounded `ArrayBlockingQueue` (`10,000` capacity) coalescing high-frequency GPS pings into 3-second PostgreSQL batch flushes with read-your-writes merging and Micrometer/Prometheus telemetry (`flow.telemetry.pings.received`, `flow.telemetry.db.batches.written`, `flow.telemetry.buffer.size`, `flow.ws.sessions.active`, `flow.api.latency.p95`).
- **Engineering X-Ray Overlay (`Ctrl+Shift+X`, Admin only):** Live 1Hz SSE stream (`GET /api/ops/xray/metrics`, Bearer header authenticated, auto-polling fallback), 5-stage architecture pipeline readout (`Drivers -> WS Broker -> Batch Buffer -> PostGIS -> 3D Canvas`), JVM heap/buffer gauges, and bounded **200-Vehicle Burst Test** (`600 pings -> 1 DB batch`).
- **`k6` Load Testing Suite (`scripts/load-test/`):** `telemetry-stress.js` plus PowerShell (`run-load-test.ps1`) and Bash (`run-load-test.sh`) runners supporting `smoke` (10 VUs), `standard` (200–300 VUs), and `stress` (500 VUs) with SLO thresholds `http_req_failed < 1%` and `p(95) < 150ms`.
- **Android Edge Telematics (`V8__driver_safety_telematics.sql`):** On-device `DrivingSafetyMonitor` (`SensorManager` linear acceleration + GPS speed delta) detecting harsh braking, rapid acceleration, and overspeeding, synced offline via Room + WorkManager with `Idempotency-Key` deduplication. Surfaced in Android's Driver Dashboard and the Web Console's **Driver Safety Score** panel.

### Hardening, UI/UX Polish & Deployment Readiness (`v2.0.0` Final Pass)
- **WebGL & Error Resilience:** Automatic WebGL capability detection + `ErrorBoundary` wrapping the console shell and 2D fallback map (`MapFallback2D`).
- **Security Hardening:** In-memory token-bucket `RateLimitFilter` protecting auth, public tracking, health, and `/api/driver-bridge/live/**` surfaces; `/actuator/health` public while detailed metrics require `ADMIN`; strict fail-fast `ProductionConfigValidator`.
- **UI/UX Cohesion Pass:** Zero-overlap map controls (`right-14` legend clearance vs MapLibre `NavigationControl`), wrapping map toolbar at `1280px`, mutually exclusive drawers with backdrop click & `Escape` dismissal, unified `tabular-nums` telemetry typography across Web and Android, semantic POD audit icons, fixed `DriverLivePage` WebSocket reconnect loop during offline queue flush, and `z-[60]` toast stacking.
- **Deployment Configs:** Added `web/vercel.json` SPA deep-link rewrites for `/track/:token` and `/driver-live/:token`, disabled Nginx SSE buffering for `/api/ops/xray/metrics`, forwarded all v2.0 env vars in `docker-compose.prod.yml` and `application-prod.properties`, expanded Playwright E2E coverage across the full v2.0 flow, and synchronized package versions to `2.0.0`.

---

## v1.0.0 — Production-Grade Full-Stack Release

Rilis final **FLOW — Fleet & Operations Platform** mencakup modernisasi menyeluruh pada **Backend**, **Android Driver App**, **Web Operations Console**, serta kesiapan **Docker & CI/CD 3-Stack**.

### Backend (`backend/flow-backend`)
- **Keamanan & Autentikasi:** JWT Access + Refresh Token dengan rotasi dan pencabutan (*revocation*) saat logout, serta penegakan RBAC eksplisit (`ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, `DRIVER`) di seluruh endpoint REST dan topik WebSocket (`/ws/ops`).
- **Fail-Fast Production Profile:** `application-prod.properties` mewajibkan injeksi `JWT_SECRET` dan kredensial PostgreSQL via environment variable, menonaktifkan admin bootstrap statis, serta menegakkan `JPA_DDL_AUTO=validate` bersama migrasi **Flyway**.
- **Observability & OpenAPI:** Dokumentasi API OpenAPI 3 (`/v3/api-docs` & Swagger UI), Spring Boot Actuator health probes (`/actuator/health`), metrik Prometheus (`/actuator/prometheus`), serta respons error terstandar via `@RestControllerAdvice`.
- **Fitur Operasional:** Dukungan Proof of Delivery (POD upload & retrieval), pelaporan kendala trip, manajemen status *maintenance* kendaraan, serta pencatatan Audit Log.
- **Integration Testing:** Pengujian terintegrasi berbasis **Testcontainers (PostgreSQL)** untuk alur autentikasi, RBAC, dan transisi status trip.

### Android App (`android/`)
- **Arsitektur Modern:** Integrasi **Hilt** (Dependency Injection) dengan pola **MVVM + UDF (`StateFlow`/`SharedFlow`)**.
- **Keandalan Lapangan (Offline-First):** Pelacakan GPS menggunakan **Foreground Location Service** (termasuk alur izin lokasi & notifikasi Android 13–15+), serta antrean lokal **Room + WorkManager** untuk sinkronisasi titik GPS dan aksi trip saat perangkat kembali online.
- **Proof of Delivery & Kendala Trip:** Driver dapat mengunggah foto POD terkompresi beserta catatan dan timestamp, serta melaporkan kendala selama trip berjalan.
- **Build & Pengujian:** Unit test berbasis **MockK + Turbine**, pemisahan build variant `debug` vs `release` (wajib `https://`), dan optimasi **R8/ProGuard** pada build rilis.

### Web Operations Console (`web/`)
- **Modern Stack:** Migrasi penuh ke **React 19 + TypeScript + Vite + Tailwind CSS 4**, menggunakan **TanStack Query**, **Zustand**, dan **MapLibre GL JS** (OpenStreetMap Shortbread tanpa billing Google Maps).
- **Realtime & Keandalan Sesi:** Auto-refresh JWT transparan, *auto-reconnect* WebSocket dengan *exponential backoff*, serta indikator sinyal GPS basi (`> 2 menit`).
- **Fitur Operasional Baru:**
  - **Trip Route Playback** (polyline riwayat GPS & detail POD untuk trip selesai).
  - **Manajemen Maintenance Kendaraan** (`AVAILABLE`, `IN_USE`, `MAINTENANCE`).
  - **Laporan & Ekspor CSV** dengan filter operasional.
  - **Halaman Audit Log** untuk `ADMIN` & `FLEET_MANAGER`.
- **Quality Gates:** ESLint, `tsc --noEmit`, dan unit/component test dengan **Vitest**.

### Docker, CI/CD & Kebersihan Repositori
- **Containerization:** Multi-stage `Dockerfile` untuk Backend (`eclipse-temurin:21-jre-alpine`, non-root) dan Web Console (`nginx:1.27-alpine` dengan reverse proxy `/api/` dan `/ws/` + dukungan `wss://`), disatukan dalam `docker-compose.prod.yml` dengan *healthcheck* berantai.
- **Cross-Platform Dev & Hygiene:** Penambahan `scripts/dev.sh` untuk Linux/macOS mendampingi `scripts/dev.ps1`, serta `.gitattributes` untuk konsistensi line ending LF/CRLF.
- **CI 3-Stack Paralel:** `.github/workflows/ci.yml` menjalankan 3 job paralel: **Backend** (Gradle + Testcontainers), **Web** (`npm ci` + `lint` + `typecheck` + `test` + `build`), dan **Android** (`testDebugUnitTest` + `lintDebug` + `assembleDebug`).
