# FLOW — Fleet & Operations Platform

[![FLOW CI](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml/badge.svg)](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml)

**FLOW** adalah platform operasional armada (*fleet & trip operations*) berbasis peran (*role-based*) yang menghubungkan **Android Driver App**, **Web Operations Console**, dan **Spring Boot Backend** dalam satu alur kerja *end-to-end*:

**plan → assign → execute → track → complete**

Dirancang untuk operasional nyata tanpa data demo hardcoded: pelacakan GPS *realtime* melalui WebSocket, antrean *offline-first* di perangkat driver, Proof of Delivery (POD), manajemen kendala trip, pemantauan *maintenance* kendaraan, ekspor laporan CSV, hingga Audit Log.

---

## Tech Stack Modern

| Layer | Teknologi Utama |
| :--- | :--- |
| **Backend** | Kotlin 2.2, Java 21, Spring Boot 4.1.1, Spring Security (JWT Access + Refresh Token Rotation), Spring Data JPA, WebSocket (`/ws/ops`), Flyway, PostgreSQL 18, `springdoc-openapi` (`/v3/api-docs`), Actuator + Micrometer/Prometheus, Testcontainers |
| **Web Console** | React 19, TypeScript, Vite, Tailwind CSS 4, TanStack Query, Zustand, MapLibre GL JS (OpenStreetMap Shortbread, tanpa billing Google Maps), ESLint, Vitest |
| **Android App** | Kotlin, Jetpack Compose Material 3, Hilt (DI), Room + WorkManager (offline GPS & trip queue), Foreground Location Service, Play Services Location, Retrofit + OkHttp, DataStore, MockK + Turbine, R8/ProGuard |
| **Infra & CI/CD** | Multi-stage Docker (`eclipse-temurin:21`, `node:22-alpine`, `nginx:1.27-alpine`), `docker-compose.prod.yml`, GitHub Actions (3 job paralel: Backend, Web, Android) |

---

## Arsitektur Platform

```mermaid
flowchart TB
    Android["Android App (Compose + Hilt + Room + Foreground GPS)"]
    WebBrowser["Web Browser (React 19 + TS + MapLibre GL)"]
    Nginx["Nginx Reverse Proxy (:80)\nSPA + /api/ + /ws/ (WS/WSS Upgrade)"]
    Backend["Spring Boot 4 API & WebSocket (:8080)\nJWT RBAC + Flyway + Actuator"]
    Postgres[("PostgreSQL 18\n(Operational Data & Audit Log)")]
    PodStorage[("POD Storage Volume\n(/var/lib/flow/pod)")]

    Android -->|"HTTPS / REST + Multipart POD"| Nginx
    WebBrowser -->|"HTTPS + WSS"| Nginx
    Nginx -->|"/api/* & /ws/*"| Backend
    Backend -->|"JPA + Flyway"| Postgres
    Backend -->|"POD Images"| PodStorage
```

---

## Quick Start (3 Langkah)

**Prasyarat:** Docker Desktop (atau Docker Engine + Compose), Java 21, Node.js 22+, dan Android Studio (untuk menjalankan aplikasi Android).

### 1. Jalankan Backend, PostgreSQL & Web Console

**Windows (PowerShell / CMD):**
```powershell
.\scripts\dev.ps1
```
*(atau klik dua kali `scripts\dev.bat`)*

**Linux / macOS:**
```bash
chmod +x scripts/dev.sh
./scripts/dev.sh
```

Launcher akan otomatis menyalakan PostgreSQL di port `5433`, menjalankan Spring Boot Backend (`http://localhost:8080`), dan menjalankan Vite Web Console (`http://localhost:5173`).

### 2. Masuk ke Web Console

Buka **[http://localhost:5173](http://localhost:5173)** dan login dengan akun bootstrap lokal:

```text
Username : admin
Password : TestPassword-ChangeMe-123!
```

> [!WARNING]
> Kredensial di atas hanya untuk pengembangan lokal. Pada profil produksi (`SPRING_PROFILES_ACTIVE=prod`), bootstrap admin dinonaktifkan dan `JWT_SECRET` serta kredensial database wajib disuntikkan melalui environment variable.

### 3. Jalankan Aplikasi Android

1. Salin `android/gradle.properties.example` menjadi `android/gradle.properties` (jangan di-commit ke Git).
2. Buka folder `android/` di **Android Studio** dan jalankan konfigurasi `app` pada emulator Android.
3. Emulator otomatis terhubung ke backend melalui `http://10.0.2.2:8080/api/`.

---

## Fitur per Role (RBAC)

| Role | Kemampuan Utama |
| :--- | :--- |
| **`ADMIN`** | Manajemen pengguna & role, aktivasi/nonaktivasi akun, manajemen armada & trip, akses penuh Audit Log, laporan & ekspor CSV, serta metrik Actuator/Prometheus. |
| **`FLEET_MANAGER`** | Membuat & mengelola trip, mengelola armada dan status *maintenance* kendaraan (`AVAILABLE`, `IN_USE`, `MAINTENANCE`), meninjau POD, laporan & ekspor CSV, serta Audit Log. |
| **`DISPATCHER`** | Memantau *Live Operations Board*, menugaskan atau mengalihkan driver ke trip, memantau sinyal GPS realtime (termasuk deteksi sinyal basi `> 2 menit`), serta memantau kendala trip. |
| **`DRIVER`** | Melihat trip yang ditugaskan di aplikasi Android, memulai/menyelesaikan trip, mengirim lokasi GPS via Foreground Service, tetap beroperasi saat offline (Room + WorkManager sync), mengunggah Proof of Delivery (foto terkompresi + catatan), dan melaporkan kendala trip. |

---

## Panduan Deploy Production (Docker)

File `docker-compose.prod.yml` membangun image produksi multi-stage untuk **Backend** (`eclipse-temurin:21-jre-alpine`, non-root) dan **Web Console** (`nginx:1.27-alpine` dengan reverse proxy `/api/` dan `/ws/`), terhubung ke **PostgreSQL 18** melalui jaringan internal dengan *healthcheck* berantai.

1. Siapkan environment variable wajib (mis. di file `.env` yang tidak di-commit atau secret manager):
   ```bash
   POSTGRES_DB=flow
   POSTGRES_USER=postgres
   POSTGRES_PASSWORD=<strong-db-password>
   JWT_SECRET=<random-secret-at-least-32-bytes>
   FLOW_CORS_ALLOWED_ORIGINS=https://ops.example.com
   FLOW_WEBSOCKET_ALLOWED_ORIGINS=https://ops.example.com
   FLOW_WEB_PORT=80
   ```
2. Validasi dan jalankan stack produksi:
   ```bash
   docker compose -f docker-compose.prod.yml config --quiet
   docker compose -f docker-compose.prod.yml up -d --build
   ```
3. Tempatkan di balik **TLS Terminator / Reverse Proxy** (Caddy, Traefik, Nginx, atau Cloud Load Balancer) yang meneruskan `X-Forwarded-Proto: https` sehingga klien Web Console mengakses melalui `https://` dan koneksi WebSocket otomatis meningkat ke `wss://`.
4. Cek status layanan:
   - Web & Proxy healthcheck: `GET /healthz`
   - Backend healthcheck: `GET /api/health` dan `/actuator/health`

---

## Struktur Repositori

```text
FLOW/
├── .github/workflows/ci.yml      # CI 3-stack paralel (Backend, Web, Android)
├── backend/flow-backend/         # Spring Boot 4 + Kotlin + Flyway + Dockerfile
├── web/                          # React 19 + TypeScript + Vite + Nginx Dockerfile
├── android/                      # Jetpack Compose + Hilt + Room + WorkManager
├── scripts/                      # dev.ps1, dev.bat, dev.sh, validate.ps1
├── docs/                         # ARCHITECTURE.md, AUDIT.md, ROADMAP.md, MAPS-NO-BILLING.md
├── docker-compose.yml            # PostgreSQL lokal (port 5433)
├── docker-compose.prod.yml       # Stack produksi (postgres + backend + web)
├── .env.example                  # Template environment variable
├── .gitattributes                # Konsistensi line-ending LF/CRLF lintas OS
└── RELEASE-NOTES.md              # Catatan rilis versi final
```

Dokumentasi tambahan:
- [Arsitektur Sistem](docs/ARCHITECTURE.md)
- [Kebijakan Peta Tanpa Billing (OpenStreetMap + MapLibre)](docs/MAPS-NO-BILLING.md)
- [Peta Jalan Pengembangan](docs/ROADMAP.md)

---

## Verifikasi Lokal (3 Stack)

```bash
# 1. Validasi struktur & invarian repositori (Windows PowerShell)
powershell -ExecutionPolicy Bypass -File scripts/validate.ps1

# 2. Backend (Unit + Testcontainers PostgreSQL)
cd backend/flow-backend && ./gradlew test --no-daemon

# 3. Web Console (Lint, Typecheck, Vitest, Production Build)
cd web && npm run lint && npm run typecheck && npm run test && npm run build

# 4. Android (Unit Test, Lint, Debug APK)
cd android && ./gradlew testDebugUnitTest lintDebug assembleDebug --no-daemon
```
