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
- [ ] Rilis tag & APK release di GitHub Releases
