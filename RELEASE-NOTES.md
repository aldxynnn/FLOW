# FLOW — Release Notes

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
