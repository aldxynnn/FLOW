# FLOW — Fleet & Operations Platform

[![FLOW CI](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml/badge.svg)](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml)

**FLOW** is a role-based fleet and trip operations platform connecting an **Android Driver App**, **Web Operations Console**, and **Spring Boot Backend** in a single end-to-end workflow:

**plan → assign → execute → track → complete**

Built for real-world operations without hardcoded demo data: real-time GPS tracking over WebSocket, an offline-first queue on driver devices, Proof of Delivery (POD), trip issue management, vehicle maintenance tracking, CSV report exports, and full Audit Logs.

**Live Web Console:** [https://flow-fleet-operations.vercel.app](https://flow-fleet-operations.vercel.app)

---

## Product Screenshots

### Web Operations Console

| Fleet Operations Overview | Live MapLibre Tracking & Trips |
| :---: | :---: |
| ![Fleet Operations Overview](docs/screenshots/web-dashboard.png) | ![Live MapLibre Tracking & Trips](docs/screenshots/web-live-map.png) |
| *Real-time KPI cards, Live Fleet Map, and active execution board* | *Trip inspection drawer with MapLibre live position & route history* |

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

| Layer | Core Technologies |
| :--- | :--- |
| **Backend** | Kotlin 2.2, Java 21, Spring Boot 4.1.1, Spring Security (JWT Access + Refresh Token Rotation), Spring Data JPA, WebSocket (`/ws/ops`), Flyway, PostgreSQL 18, `springdoc-openapi` (`/v3/api-docs`), Actuator + Micrometer/Prometheus, Testcontainers |
| **Web Console** | React 19, TypeScript, Vite, Tailwind CSS 4, TanStack Query, Zustand, MapLibre GL JS (OpenStreetMap Shortbread, zero Google Maps billing), ESLint, Vitest |
| **Android App** | Kotlin, Jetpack Compose Material 3, Hilt (DI), Room + WorkManager (offline GPS & trip queue), Foreground Location Service, Play Services Location, Retrofit + OkHttp, DataStore, MockK + Turbine, R8/ProGuard |
| **Infra & CI/CD** | Multi-stage Docker (`eclipse-temurin:21`, `node:22-alpine`, `nginx:1.27-alpine`), `docker-compose.prod.yml`, GitHub Actions (3 parallel jobs: Backend, Web, Android) |

---

## Platform Architecture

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

## Quick Start (3 Steps)

**Prerequisites:** Docker Desktop (or Docker Engine + Compose), Java 21, Node.js 22+, and Android Studio (to run the Android app).

### 1. Start Backend, PostgreSQL & Web Console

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

The launcher automatically starts PostgreSQL on port `5433`, runs the Spring Boot Backend (`http://localhost:8080`), and starts the Vite Web Console (`http://localhost:5173`).

### 2. Sign In to the Web Console

Open **[http://localhost:5173](http://localhost:5173)** and sign in with the local bootstrap account:

```text
Username : admin
Password : TestPassword-ChangeMe-123!
```

> [!WARNING]
> The credentials above are for local development only. Under the production profile (`SPRING_PROFILES_ACTIVE=prod`), admin bootstrapping is disabled and both `JWT_SECRET` and database credentials must be injected via environment variables.

### 3. Run the Android App

1. Copy `android/gradle.properties.example` to `android/gradle.properties` (do not commit to Git).
2. Open the `android/` folder in **Android Studio** and run the `app` configuration on an Android emulator.
3. The emulator connects automatically to the local backend at `http://10.0.2.2:8080/api/`.

---

## Role-Based Features (RBAC)

| Role | Key Capabilities |
| :--- | :--- |
| **`ADMIN`** | User and role management, account activation/deactivation, fleet and trip management, full Audit Log access, reports & CSV export, and Actuator/Prometheus metrics. |
| **`FLEET_MANAGER`** | Create and manage trips, manage vehicles and maintenance statuses (`AVAILABLE`, `IN_USE`, `MAINTENANCE`), review PODs, reports & CSV export, and Audit Logs. |
| **`DISPATCHER`** | Monitor the *Live Operations Board*, assign or reassign drivers to trips, monitor real-time GPS signals (including stale-signal detection `> 2 minutes`), and track trip issues. |
| **`DRIVER`** | View assigned trips in the Android app, start/complete trips, stream GPS location via Foreground Service, continue operating offline (Room + WorkManager sync), upload Proof of Delivery (compressed photo + notes), and report trip issues. |

---

## Production Deployment Guide (Docker)

`docker-compose.prod.yml` builds multi-stage production images for the **Backend** (`eclipse-temurin:21-jre-alpine`, non-root) and **Web Console** (`nginx:1.27-alpine` with `/api/` and `/ws/` reverse proxy), connected to **PostgreSQL 18** over an internal network with chained healthchecks.

1. Configure required environment variables (e.g., in an uncommitted `.env` file or secret manager):
   ```bash
   POSTGRES_DB=flow
   POSTGRES_USER=postgres
   POSTGRES_PASSWORD=<strong-db-password>
   JWT_SECRET=<random-secret-at-least-32-bytes>
   FLOW_CORS_ALLOWED_ORIGINS=https://ops.example.com
   FLOW_WEBSOCKET_ALLOWED_ORIGINS=https://ops.example.com
   FLOW_WEB_PORT=80
   ```
2. Validate and launch the production stack:
   ```bash
   docker compose -f docker-compose.prod.yml config --quiet
   docker compose -f docker-compose.prod.yml up -d --build
   ```
3. Place behind a **TLS Terminator / Reverse Proxy** (Caddy, Traefik, Nginx, or Cloud Load Balancer) forwarding `X-Forwarded-Proto: https` so Web Console clients connect over `https://` and WebSocket connections automatically upgrade to `wss://`.
4. Verify service health:
   - Web & Proxy healthcheck: `GET /healthz`
   - Backend healthcheck: `GET /api/health` and `/actuator/health`

---

## Repository Structure

```text
FLOW/
├── .github/workflows/ci.yml      # Parallel 3-stack CI (Backend, Web, Android)
├── backend/flow-backend/         # Spring Boot 4 + Kotlin + Flyway + Dockerfile
├── web/                          # React 19 + TypeScript + Vite + Nginx Dockerfile
├── android/                      # Jetpack Compose + Hilt + Room + WorkManager
├── scripts/                      # dev.ps1, dev.bat, dev.sh, validate.ps1
├── docs/                         # ARCHITECTURE.md, AUDIT.md, ROADMAP.md, MAPS-NO-BILLING.md
├── docker-compose.yml            # Local PostgreSQL (port 5433)
├── docker-compose.prod.yml       # Production stack (postgres + backend + web)
├── .env.example                  # Environment variable template
├── .gitattributes                # Cross-OS LF/CRLF line-ending consistency
└── RELEASE-NOTES.md              # Final release notes
```

Additional documentation:
- [System Architecture](docs/ARCHITECTURE.md)
- [Zero-Billing Maps Policy (OpenStreetMap + MapLibre)](docs/MAPS-NO-BILLING.md)
- [Development Roadmap](docs/ROADMAP.md)

---

## Local Verification (3 Stacks)

```bash
# 1. Validate repository structure & invariants (Windows PowerShell)
powershell -ExecutionPolicy Bypass -File scripts/validate.ps1

# 2. Backend (Unit + PostgreSQL Testcontainers)
cd backend/flow-backend && ./gradlew test --no-daemon

# 3. Web Console (Lint, Typecheck, Vitest, Production Build)
cd web && npm run lint && npm run typecheck && npm run test && npm run build

# 4. Android (Unit Test, Lint, Debug APK)
cd android && ./gradlew testDebugUnitTest lintDebug assembleDebug --no-daemon
```
