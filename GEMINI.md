# FLOW — Aturan Proyek & Standar Tech Stack Modern (Antigravity Rules)

File ini adalah panduan permanen untuk setiap sesi Antigravity pada repositori **FLOW — Fleet & Operations Platform** (`https://github.com/aldxynnn/FLOW`). Ikuti seluruh arsitektur, target tech stack, invarian, dan aturan verifikasi di bawah ini sebelum mengubah kode.

## 1. Arsitektur & Target Tech Stack Modern (Production-Grade)
1. **Backend (`backend/flow-backend/`):**
   - **Core:** Kotlin 2.2, Java 21, Spring Boot 4.1.1, Spring Security (JWT Access + Refresh Token), Spring Data JPA, WebSocket, PostgreSQL 18, Flyway.
   - **Enterprise Additions:** `springdoc-openapi` (OpenAPI 3 / Swagger UI), Spring Boot Actuator + Micrometer (observability & health checks), **Testcontainers (PostgreSQL)** untuk integration test nyata, dan opsional **Redis** untuk caching lokasi terakhir / token revocation / WebSocket pub-sub.
2. **Web Console (`web/`):**
   - **Target Modern Stack:** Migrasi bertahap dari Vanilla HTML/CSS/JS ke **React + TypeScript + Vite + Tailwind CSS**, menggunakan **TanStack Query** (server state), **Zustand** (WebSocket/UI state), **MapLibre GL JS** (peta), serta **ESLint + Vitest** untuk kualitas & pengujian di CI.
3. **Android App (`android/`):**
   - **Core:** Kotlin, Jetpack Compose Material 3, Navigation Compose, Retrofit + OkHttp, DataStore, WorkManager, Play Services Location.
   - **Enterprise Additions:** **Hilt** (Dependency Injection), **Room** (offline-first GPS & trip queue), pola **MVVM + UDF (`StateFlow`/`SharedFlow`)**, serta **MockK + Turbine** untuk unit testing.
4. **Peran Resmi (RBAC):** `ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, `DRIVER`.

## 2. Invarian Teknis Wajib (Jangan Dilanggar)
1. **Database & Migrasi Flyway:**
   - Semua perubahan skema WAJIB lewat file migrasi baru `backend/flow-backend/src/main/resources/db/migration/V<nomor>__<deskripsi>.sql`.
   - Jangan pernah mengubah file migrasi lama yang sudah ada.
   - `JPA_DDL_AUTO` harus `validate` pada profil staging/produksi.
2. **Konsistensi Port & Lingkungan Lokal:**
   - Default host port PostgreSQL adalah `5433` di `docker-compose.yml`, `.env.example`, `application.properties`, dan seluruh skrip di `scripts/`.
3. **Keamanan & Secret Hygiene:**
   - Dilarang keras men-commit secret, kredensial produksi, `.env`, keystore, atau `android/gradle.properties`.
   - Profil `prod` (`application-prod.properties`) wajib *fail-fast* (gagal start) jika `JWT_SECRET` atau kredensial database belum diinjeksi lewat environment variable, serta menonaktifkan kredensial bootstrap admin statis.
   - Setiap endpoint REST dan topik WebSocket wajib memeriksa otorisasi role secara eksplisit (driver hanya boleh mengakses & memperbarui trip miliknya sendiri).
4. **Type-Safe API Contract:**
   - Backend mengekspor spesifikasi OpenAPI 3 (`/v3/api-docs`). Setiap perubahan DTO/endpoint wajib langsung disinkronkan ke tipe TypeScript di `web/` dan model Retrofit di `android/`.
5. **Keandalan Lapangan:**
   - Pelacakan GPS Android wajib menggunakan Foreground Service selama trip aktif dan menyimpan antrean lokal (Room + WorkManager) saat perangkat offline.
   - Koneksi WebSocket di Web Console wajib memiliki *auto-reconnect* (exponential backoff) dan indikator status koneksi.

## 3. Standar Kerapian GitHub & Kode
- **Conventional Commits:** `feat(scope): ...`, `fix(scope): ...`, `refactor(scope): ...`, `test(scope): ...`, `docs(scope): ...`, `chore(scope): ...`.
- **Branching:** Gunakan branch terpisah per fase (`fix/...`, `feat/...`, `chore/...`), jangan bekerja langsung di `main`.
- **Kebersihan Repo:** Jangan tinggalkan file scratch, `node_modules/`, build output, kode mati, atau file konfigurasi lokal developer di dalam commit.

## 4. Verifikasi Wajib Sebelum Menyelesaikan Tugas
- **Backend:** `cd backend/flow-backend && ./gradlew test --no-daemon`
- **Web (setelah migrasi Vite/TS):** `cd web && npm run lint && npm run typecheck && npm run test && npm run build`
- **Android:** `cd android && ./gradlew testDebugUnitTest assembleDebug --no-daemon`
- Perbarui status checklist pada `docs/ROADMAP.md` setelah setiap fase lulus verifikasi.
