# FLOW — Peta Jalan Menuju Versi Final (Modern Production Stack)

Dokumen ini menjadi jembatan konteks antar-sesi chat Antigravity. Setiap kali satu fase selesai dan lulus verifikasi, tandai `[x]` lalu commit sebelum membuka chat baru untuk fase berikutnya.

## Fase 0 — Setup Aturan & Kebersihan Repo
- [x] Tambahkan `GEMINI.md` (modern stack rules) di root repository
- [x] Tambahkan `docs/ROADMAP.md` dan `docs/ANTIGRAVITY_PROMPTS.md`
- [x] Rapikan `.gitignore` root (`.env`, `android/gradle.properties`, `node_modules/`, `dist/`)
- [x] Tambahkan template PR & Issue di `.github/`

## Fase 1 — Audit Menyeluruh & Perbaikan Bug Kritis / Konfigurasi
- [x] Audit seluruh `backend/flow-backend`, `web/`, `android/`, `docker-compose.yml`, dan `scripts/` ke `docs/AUDIT.md`
- [x] Samakan default port PostgreSQL (`5433`) di semua konfigurasi & `.env.example`
- [x] Selaraskan `JPA_DDL_AUTO` dengan Flyway (`validate` untuk staging/prod)
- [x] Keluarkan `android/gradle.properties` dari Git tracking (`git rm --cached android/gradle.properties`)
- [x] Perbaiki seluruh temuan `Critical` dan `High` dari `docs/AUDIT.md`

## Fase 2 — Backend Production-Grade (Security, OpenAPI, Observability & Testcontainers)
- [x] Implementasikan JWT Access + Refresh Token (rotasi & revocation saat logout)
- [x] Kunci RBAC (`ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, `DRIVER`) di semua endpoint REST & WebSocket
- [x] Pastikan `application-prod.properties` fail-fast tanpa secret hardcoded & tanpa admin bootstrap statis
- [x] Tambahkan `springdoc-openapi` (Swagger UI + `/v3/api-docs`), Spring Boot Actuator + Micrometer, dan `@RestControllerAdvice` terstandar
- [x] Tambahkan integration test berbasis **Testcontainers (PostgreSQL)** untuk RBAC & transisi status trip

## Fase 3 — Android Modern Architecture & Keandalan Lapangan
- [x] Integrasikan **Hilt** (DI) dan rapikan arsitektur MVVM + UDF (`StateFlow`/`SharedFlow`)
- [x] Terapkan Foreground Service GPS tracking + alur izin lokasi & notifikasi Android 13–15+
- [x] Implementasikan **Room + WorkManager** untuk antrean offline titik GPS & update status trip
- [x] Tambahkan fitur Proof of Delivery (foto terkompresi + catatan + timestamp) & lapor kendala trip
- [x] Tambahkan unit test ViewModel/Repository dengan **MockK + Turbine**
- [x] Pisahkan build variant `debug` vs `release` (HTTPS URL) dan aktifkan R8/ProGuard (`isMinifyEnabled = true`)

## Fase 4 — Migrasi Web Console ke React + TypeScript + Vite + Tailwind & Fitur Ops
- [x] Migrasi `web/` ke **React + TypeScript + Vite + Tailwind CSS + TanStack Query + Zustand + MapLibre GL JS**
- [x] Implementasikan auto-refresh JWT, auto-reconnect WebSocket, dan indikator sinyal GPS basi (>2 menit)
- [x] Tambah **Trip Route Playback** (polyline riwayat GPS + detail POD) untuk trip selesai
- [x] Tambah manajemen status & jadwal maintenance kendaraan (`AVAILABLE`, `IN_USE`, `MAINTENANCE`)
- [x] Tambah filter laporan + ekspor CSV trip + halaman Audit Log (`ADMIN` & `FLEET_MANAGER`)
- [x] Tambah ESLint, TypeScript check (`tsc --noEmit`), dan Vitest

## Fase 5 — Full Docker, CI/CD 3-Stack & Polish Repositori GitHub
- [x] Buat multi-stage `Dockerfile` untuk backend + web (Nginx/Caddy reverse proxy `/api` & `wss://`) dalam `docker-compose.prod.yml` dengan healthcheck
- [x] Tambah `scripts/dev.sh` untuk dukungan Linux/macOS
- [x] Lengkapi `.github/workflows/ci.yml` untuk 3 stack: Backend (Testcontainers), Web (lint + typecheck + vitest + build), Android (unit test + lint + assemble)
- [x] Rapikan `README.md` (badge CI, tech stack, diagram arsitektur Mermaid, quickstart 3 langkah, fitur per role, panduan deploy) & `RELEASE-NOTES.md`
- [x] Rilis baseline `v1.0.0` di `main`

---

## FLOW v2.0 — Autonomous 3D Fleet & Spatial Intelligence OS

### Phase 0 — Security Hardening, WebGL Fallback & E2E Baseline
- [x] `ErrorBoundary` + deteksi kapabilitas WebGL & `MapFallback2D` (zero blank-screen crash)
- [x] Audit Spring Security, pembatasan `/actuator/**` ke `ADMIN`, dan `RateLimitFilter` per-IP / per-user
- [x] Baseline Playwright E2E smoke test di `web/e2e/smoke.spec.ts` & dokumentasi `.env.example`

### Phase 1 — 3D Tactical Map, Digital Twin Simulator, Chaos Injector & Public Tracking
- [x] Upgrade peta ke **MapLibre GL 3D extrusions + deck.gl (`MapboxOverlay`)**
- [x] `OsrmRoutingService` (cache + timeout 4s + fallback interpolasi) & `FleetSimulatorService` (20–50 truk koridor Jawa)
- [x] Chaos Injector (`hazard` detour reroute, `breakdown` autonomous rescue handoff, `deadzone` 15s offline burst-sync)
- [x] Migrasi `V4` + halaman publik zero-login `/track/:token` (sanitized, tanpa PII driver)

### Phase 2 — Phone-as-a-Truck QR Bridge (PWA) & 3-Layer Vision AI POD
- [x] Pairing QR code (`POST /api/driver-bridge/pair`, token HMAC 30 menit) & PWA mobile `/driver-live/:token`
- [x] Migrasi `V5` + pipeline POD 3-lapis (Geo-Lock `<= 150m`, integritas MIME/EXIF, Gemini Vision + fallback heuristik)

### Phase 3 — PostGIS Geofencing & Cold-Chain / Anti-Theft Telemetry
- [x] Migrasi `V6` (`postgis` kondisional + SRID 4326 + GIST + fallback ray-casting) & drawing poligon di Web Console
- [x] `ColdChainAnomalyService`: `THERMAL_EXCURSION` (`2.0°C–8.0°C` + ETA spoilage + rekomendasi `COLD_STORAGE`) & `CARGO_THEFT_RISK`

### Phase 4 — Voice-Controlled AI Dispatcher
- [x] `AiDispatcherService` (Gemini Function Calling + 6 RBAC-checked tools + fallback deterministik ID/EN)
- [x] Floating Command Palette (`Ctrl+K`) dengan Web Speech API (`id-ID`/`en-US`), 3 example chips & Live Agent Execution Trace

### Phase 5 — Global Fleet Time Machine & SHA-256 Audit Ledger
- [x] Migrasi `V7` + rantai hash kriptografis SHA-256 pada `audit_logs` & endpoint `GET /api/audit/verify-chain`
- [x] `GET /api/ops/replay` + bottom `TimeMachineScrubber` (`LIVE`/`REPLAY`, `1x`/`4x`/`16x`, anomaly ticks)

### Phase 6 — Engineering X-Ray, Buffered Telemetry, `k6` Load Test & Android Edge Telematics
- [x] `TelemetryBatchWriter` (bounded queue 10k, flush 3s) + Micrometer/Prometheus metrics
- [x] Admin 1Hz SSE `/api/ops/xray/metrics`, `EngineeringXrayDrawer` (`Ctrl+Shift+X`), & bounded 200-Vehicle Burst Test
- [x] `scripts/load-test/telemetry-stress.js` (`k6`, 200–500 VUs, `run-load-test.ps1` / `.sh`)
- [x] Migrasi `V8` + Android `DrivingSafetyMonitor` (`SensorManager` + GPS delta) & idempotent sync

### Phase 7 — Final UI/UX Polish, Full Verification & `v2.0.0` Release Readiness
- [x] Audit & polish UI/UX Web (1280px–1920px & mobile PWA 390px) + Android `DashboardScreen`
- [x] Tambah `web/vercel.json` SPA rewrites & unbuffered SSE di `web/nginx.conf`, sinkron versi `2.0.0`
- [x] Verifikasi penuh Backend (Gradle + Testcontainers), Web (lint, typecheck, Vitest, build, Playwright v2.0 E2E), Android (`testDebugUnitTest`, `lintDebug`, `assembleDebug`, R8 `assembleRelease`), & Docker build
- [x] Rewrite flagship `README.md`, `docs/ARCHITECTURE.md`, & `RELEASE-NOTES.md` untuk `v2.0.0`
- [ ] Merge `feat/flow-v2` ke `main` & push tag `v2.0.0` (+ GitHub Release)
