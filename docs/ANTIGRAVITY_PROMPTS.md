# Kumpulan Prompt Antigravity — FLOW (Modern Production Stack)

**Aturan Main Sebelum Menjalankan Setiap Prompt:**
1. Selalu buka **Chat Baru** untuk setiap fase.
2. Buat **branch Git baru** sebelum mulai mengedit kode.
3. Di **Planning Mode**, baca dan review *Implementation Plan* sebelum klik Approve.
4. Setelah fase lulus test, commit ke Git dan perbarui checklist di `docs/ROADMAP.md`.

---

## Fase 1 — Audit Menyeluruh & Perbaikan Bug Kritis / Config
- **Chat:** Chat Baru (#1 setelah Fase 0)
- **Mode:** Planning Mode
- **Model:** `Gemini 4 Neon` (High / Extra) atau `Claude Opus 5.5 (Thinking)`
- **Branch:** `git checkout -b fix/audit-and-config`

```text
Baca seluruh codebase FLOW (`backend/flow-backend`, `web/`, `android/`, `docker-compose.yml`, `.env.example`, dan `scripts/`).
Langkah 1 (Audit): Tulis laporan lengkap ke `docs/AUDIT.md` berisi temuan bug logika, race condition, ketidaksesuaian kontrak API/DTO antara backend-web-android, dan celah konfigurasi, diurutkan dari Critical, High, hingga Medium lengkap dengan path file.
Langkah 2 (Perbaikan): Buat Implementation Plan untuk memperbaiki semua temuan Critical & High, termasuk:
1. Menyamakan default port PostgreSQL ke 5433 di `docker-compose.yml`, `.env.example`, `application.properties`, dan `scripts/`.
2. Mengubah `JPA_DDL_AUTO` agar selaras dengan Flyway (`validate` untuk staging/prod) dan memastikan migrasi Flyway berjalan bersih dari database kosong.
3. Memastikan `android/gradle.properties` tidak lagi di-track Git (gunakan `android/gradle.properties.example` sebagai template).
Tunggu persetujuan saya pada Implementation Plan sebelum mengedit kode, lalu verifikasi dengan `./gradlew test` dan `scripts/validate.ps1`.
```

---

## Fase 2 — Backend Production-Grade (Security, OpenAPI, Actuator & Testcontainers)
- **Chat:** Chat Baru (#2)
- **Mode:** Planning Mode
- **Model:** `Gemini 4 Neon` (High) atau `Orchestrator`
- **Branch:** `git checkout -b feat/backend-production-grade`

```text
Tinjau `@docs/AUDIT.md` serta paket `auth`, `websocket`, `trip`, `vehicle`, dan `common` di `backend/flow-backend`.
Buat Implementation Plan untuk meningkatkan backend ke standar produksi perusahaan:
1. Implementasikan JWT Access Token + Refresh Token (rotasi & revocation saat logout) serta kunci otorisasi RBAC (`ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, `DRIVER`) di setiap endpoint REST dan topik WebSocket.
2. Pastikan `application-prod.properties` fail-fast jika `JWT_SECRET` atau password DB belum diset dari environment dan nonaktifkan kredensial bootstrap admin statis di profil prod.
3. Tambahkan `springdoc-openapi` (Swagger UI & `/v3/api-docs`), Spring Boot Actuator + Micrometer health/metrics endpoint, dan `@RestControllerAdvice` untuk format JSON error terstandar.
4. Siapkan endpoint pendukung untuk fase berikutnya: upload/metadata Proof of Delivery, lapor kendala trip, status maintenance kendaraan, riwayat polyline GPS trip, ekspor CSV, dan Audit Log.
5. Tambahkan integration test menggunakan Testcontainers (PostgreSQL) untuk memverifikasi migrasi Flyway, RBAC, dan transisi status trip.
```

---

## Fase 3 — Android Modern Architecture (Hilt, Room Offline GPS, POD & Release)
- **Chat:** Chat Baru (#3)
- **Mode:** Planning Mode
- **Model:** `Orchestrator` atau `Claude Sonnet 5.5 (Thinking)`
- **Branch:** `git checkout -b feat/android-modern-field-ready`

```text
Fokus pada modul `android/`.
Buat Implementation Plan untuk meningkatkan aplikasi driver ke standar industri Android modern dan siap pakai di lapangan:
1. Integrasikan Hilt untuk Dependency Injection dan rapikan arsitektur MVVM + UDF (`StateFlow`/`SharedFlow`) serta OkHttp Authenticator untuk auto-refresh JWT.
2. Perbaiki GPS tracking saat trip aktif menggunakan Android Foreground Service dengan notifikasi persisten serta alur izin lokasi & notifikasi yang patuh Android 13–15+.
3. Tambahkan Room Database + WorkManager sebagai offline queue untuk titik GPS dan update status trip saat sinyal hilang, lalu sinkronkan berurutan saat koneksi pulih.
4. Tambahkan fitur Proof of Delivery (foto terkompresi + catatan + timestamp) dan lapor kendala trip di `TripDetailScreen.kt`.
5. Tambahkan unit test untuk ViewModel & Repository menggunakan MockK + Turbine.
6. Rapikan `android/app/build.gradle.kts`: pisahkan build variant `debug` (lokal) vs `release` (HTTPS URL via property/env) dan aktifkan `isMinifyEnabled = true` + `isShrinkResources = true` dengan aturan R8/ProGuard lengkap.
Verifikasi dengan `./gradlew testDebugUnitTest assembleDebug`.
```

---

## Fase 4 — Migrasi Web Console ke React + TypeScript + Vite + Tailwind & Fitur Ops
- **Chat:** Chat Baru (#4)
- **Mode:** Planning Mode
- **Model:** `Orchestrator` atau `Gemini 4 Neon` (Medium)
- **Branch:** `git checkout -b feat/web-react-ts-ops`

```text
Fokus pada folder `web/` (referensikan kontrak API dari OpenAPI backend).
Buat Implementation Plan untuk memigrasikan Web Console ke stack frontend modern dan melengkapi fitur operasional armada:
1. Bangun ulang `web/` dengan React + TypeScript + Vite + Tailwind CSS, TanStack Query (server state & auto-refresh JWT), Zustand (WebSocket/UI state), dan MapLibre GL JS dengan struktur folder modular.
2. Implementasikan auto-reconnect WebSocket (exponential backoff), indikator status koneksi, deteksi sinyal GPS basi (>2 menit), dan alert kendala driver secara real-time.
3. Implementasikan fitur operasional lengkap: Trip Route Playback (polyline riwayat GPS + detail Proof of Delivery), manajemen status & maintenance kendaraan (`AVAILABLE`, `IN_USE`, `MAINTENANCE`), filter laporan + ekspor CSV, serta halaman Audit Log (`ADMIN` & `FLEET_MANAGER`).
4. Konfigurasikan ESLint, TypeScript strict (`tsc --noEmit`), dan Vitest untuk test komponen/utilitas inti.
Pastikan `npm run lint`, `npm run typecheck`, `npm run test`, dan `npm run build` lulus semua.
```

---

## Fase 5 — Full Docker, CI/CD 3-Stack & Polish Repositori GitHub
- **Chat:** Chat Baru (#5)
- **Mode:** Planning Mode (Docker/CI) lalu Fast Mode (polish README/docs)
- **Model:** `Gemini 4 Neon` (Medium) lalu `Gemini 3.8 Flash`
- **Branch:** `git checkout -b chore/release-and-github-polish`

```text
Fokus pada kesiapan deployment, CI/CD 3 stack, dan kerapian repositori GitHub FLOW:
1. Buat multi-stage `Dockerfile` untuk `backend/flow-backend` dan `web/` (build Vite -> serve via Nginx/Caddy dengan reverse proxy `/api` dan WebSocket `wss://`), lalu satukan dalam `docker-compose.prod.yml` lengkap dengan healthcheck.
2. Tambahkan skrip `scripts/dev.sh` untuk Linux/macOS selain `scripts/dev.ps1`.
3. Perluas `.github/workflows/ci.yml` menjadi 3 job paralel yang bersih: Backend (Gradle + Testcontainers), Web (npm ci + lint + typecheck + vitest + build), dan Android (unit test + lint + assembleDebug).
4. Audit kebersihan repositori GitHub: hapus file lama/duplikat yang tidak terpakai, rapikan `README.md` (badge CI, tech stack modern, diagram arsitektur Mermaid, panduan Quick Start 3 langkah, fitur per role, panduan deploy Docker), dan perbarui `RELEASE-NOTES.md` untuk rilis final.
```
