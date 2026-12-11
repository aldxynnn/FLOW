# FLOW

Real-time fleet tracking and dispatch platform uniting a live web operations console with an offline-first Android driver app.

[![CI](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml/badge.svg)](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-475569)](LICENSE)
![Kotlin](https://img.shields.io/badge/Backend-Kotlin%20%7C%20Spring%20Boot%204-7F52FF?logo=kotlin&logoColor=white)
![React](https://img.shields.io/badge/Web-React%2019%20%7C%20TypeScript-0284C7?logo=react&logoColor=white)
![Android](https://img.shields.io/badge/Android-Jetpack%20Compose-3DDC84?logo=android&logoColor=white)

**Live Web Console:** [flow-fleet-operations.vercel.app](https://flow-fleet-operations.vercel.app) · **Android Driver APK:** [GitHub Releases](https://github.com/aldxynnn/FLOW/releases/latest) · **Release Notes:** [RELEASE-NOTES.md](RELEASE-NOTES.md)

*(Demo access: click **Admin** or **Dispatcher** on the sign-in screen — no signup required. Android APK demo driver: `demo_driver` / `FlowDemo!2026`.)*

---

## Overview & Key Engineering Decisions

Logistics dispatchers need live visibility over active vehicles and trip progress, while drivers frequently lose cellular connectivity on intercity routes. FLOW solves both sides with a Spring Boot (Kotlin) backend, a React operations console, and a native Android driver app:

- **Single-use WebSocket ticket authentication:** Live positions stream over `/ws/ops`, authenticated using short-lived `30s` single-use tickets (`POST /api/auth/ws-ticket`) so JWTs are never leaked in WebSocket URLs or proxy logs.
- **Batched GPS ingestion (`TelemetryBatchWriter`):** Incoming GPS pings enter a bounded `ArrayBlockingQueue` (`10,000` cap) and flush to PostgreSQL in 3-second batches, reducing database write pressure while keeping the map responsive.
- **Offline-first Android driver app (`Room` + `WorkManager`):** GPS points and trip updates queue locally on the device during dead zones and sync automatically with `Idempotency-Key` headers once connectivity returns.
- **Shared Kotlin ecosystem:** Using Kotlin across both Spring Boot 4 (Java 21) and Jetpack Compose keeps domain contracts and strict null safety consistent across backend and mobile.

---

## Product Screenshots

### Web Operations Console
| Fleet Operations Overview | Live Map Tracking & Trips |
| :---: | :---: |
| ![Fleet Operations Overview](docs/screenshots/web-dashboard.png) | ![Live Map Tracking and Trips](docs/screenshots/web-live-map.png) |

### Android Driver App
| Driver Trip List | Live Map & GPS Tracking | Proof of Delivery (POD) |
| :---: | :---: | :---: |
| ![Android Driver Trip List](docs/screenshots/android-driver-trips.png) | ![Android Live Map](docs/screenshots/android-active-trip.png) | ![Android POD](docs/screenshots/android-pod.png) |

<details>
<summary>Additional screenshots & live demo GIF</summary>

![FLOW Live Demo](docs/media/flow-v2-demo.gif)
![Vehicle Management](docs/screenshots/web-vehicles.png)

</details>

---

## Core Capabilities

- **Live fleet map & dispatch board:** Real-time vehicle positions over WebSocket on MapLibre GL (with automatic 2D/OSM fallback), trip assignment/reassignment, and vehicle maintenance tracking.
- **Offline-first Android driver app:** Foreground location service, assigned trip management, Room + WorkManager offline sync, compressed Proof of Delivery (POD) photo upload, and trip issue reporting.
- **PostGIS geofencing:** Define `HUB`, `WAREHOUSE`, `COLD_STORAGE`, and `RESTRICTED` zones with real-time `ST_Contains` entry/exit tracking and automatic dwell-time recording (plus pure-JVM fallback on plain PostgreSQL).
- **Read-only customer tracking links:** Expiring signed tracking links (`/track/:token`) showing shipment progress without exposing driver PII.
- **Security & RBAC (`ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, `DRIVER`):** Rotating refresh tokens, per-IP/per-user rate limiting, fail-fast production config validation (`ProductionConfigValidator`), and R8-hardened Android release builds.

---

## System Architecture

```mermaid
flowchart TB
    subgraph Clients["Clients"]
        Web["Web Console (React 19 + TypeScript + MapLibre)"]
        Android["Android Driver App (Kotlin + Compose + Room + WorkManager)"]
        Track["Public Customer Tracking (/track/:token)"]
    end

    subgraph Backend["Spring Boot 4 Backend (Kotlin 2.2 / Java 21)"]
        Sec["JWT Rotation · RBAC · Single-Use WS Tickets · RateLimitFilter"]
        Core["Trips, Vehicles, Geofencing, POD & Vehicle Tracking APIs"]
        Batch["TelemetryBatchWriter (3s PostgreSQL Batch Flush)"]
        WS["WebSocket Broker (/ws/ops)"]
    end

    subgraph Data["Persistence & Routing"]
        PG[("PostgreSQL 18 + PostGIS (Flyway V1–V8)")]
        PodFS[("POD Media Storage")]
        OSRM["OSRM Router (with Cache & Fallback)"]
    end

    Web -->|"HTTPS / WSS"| Sec
    Track -->|"Signed Token"| Sec
    Android -->|"HTTPS + Idempotency-Key"| Sec
    Sec --> Core
    Core --> Batch --> PG
    Core --> WS
    Core --> PodFS
    Core --> OSRM
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for sequence diagrams, Flyway `V1`–`V8` schema evolution, and event contracts.

---

## Repository Structure

```text
FLOW/
├── .github/workflows/ci.yml      # 3-stack parallel CI (Backend, Web + Playwright, Android)
├── backend/flow-backend/         # Spring Boot 4 + Kotlin + Flyway (V1–V8) + Dockerfile
├── web/                          # React 19 + TypeScript + MapLibre + Playwright + nginx.conf
├── android/                      # Jetpack Compose + Hilt + Room + WorkManager + R8
├── scripts/
│   ├── dev.{ps1,bat,sh}          # Local dev stack launcher
│   ├── validate.ps1              # Repo layout & config verification
│   └── load-test/                # k6 telemetry stress suite (smoke, standard, stress)
├── docs/                         # ARCHITECTURE.md, screenshots/, media/
├── docker-compose.prod.yml       # Self-hosted production Docker stack
└── .env.example                  # Environment variable reference
```

---

## Tech Stack

- **Backend:** Kotlin 2.2, Java 21, Spring Boot 4, Spring Security, Spring Data JPA, WebSocket, SSE, Flyway, PostgreSQL 18 + PostGIS, Micrometer, Testcontainers
- **Web Console:** React 19, TypeScript, Vite, Tailwind CSS, TanStack Query, Zustand, MapLibre GL JS
- **Android App:** Kotlin, Jetpack Compose, Material 3, Hilt, Room, WorkManager, Retrofit, DataStore, MockK
- **Testing & Delivery:** JUnit, Testcontainers, Vitest, Playwright, `k6`, Docker, GitHub Actions, Vercel, Railway

---

## Quick Start

Prerequisites: Docker Desktop, Java 21, Node.js 22+, and Android Studio (for the Android app).

```bash
# Windows (PowerShell)
.\scripts\dev.ps1

# Linux / macOS
chmod +x scripts/dev.sh && ./scripts/dev.sh
```

Open `http://localhost:5173` and sign in with the local dev bootstrap account (`admin` / `TestPassword-ChangeMe-123!`). *(Bootstrap credentials are automatically rejected under `SPRING_PROFILES_ACTIVE=prod`.)*

For Android, install the release APK from [GitHub Releases](https://github.com/aldxynnn/FLOW/releases/latest) or copy `android/gradle.properties.example` to `android/gradle.properties` and run `android/` in Android Studio (emulator connects to `http://10.0.2.2:8080/api/`).

---

## Verification & `k6` Load Testing

```bash
# Backend — unit tests, PostgreSQL Testcontainers & bootJar
cd backend/flow-backend && ./gradlew test bootJar --no-daemon

# Web Console — ESLint, tsc, Vitest, build & Playwright E2E
cd web && npm run lint && npm run typecheck && npm run test && npm run build && npm run test:e2e

# Android — unit tests, Lint & Debug APK
cd android && ./gradlew testDebugUnitTest lintDebug assembleDebug --no-daemon
```

### `k6` Ingestion Load Suite

[`scripts/load-test/`](scripts/load-test/) includes `smoke`, `standard` (up to 300 VUs), and `stress` (up to 500 VUs) profiles testing concurrent GPS streaming alongside dispatcher board queries (`http_req_failed < 1%`, `p(95) < 150ms`):

```powershell
$env:ADMIN_USERNAME="demo_admin"; $env:ADMIN_PASSWORD="FlowDemo!2026"
$env:DRIVER_USERNAME="demo_driver"; $env:DRIVER_PASSWORD="FlowDemo!2026"
.\scripts\load-test\run-load-test.ps1 -BaseUrl "http://localhost:8080" -Profile "standard"
```

---

## Additional / Experimental Features

Beyond core tracking and dispatch, the repo also includes several exploratory features:

- **3D map view (`deck.gl`) & fleet simulator:** Extruded 3D map layer with simulated Trans-Java fleet traffic and scenario injection (flood detours, breakdowns, offline dead zones).
- **SHA-256 hash-chained audit ledger:** Append-only `audit_logs` table with integrity verification (`GET /api/audit/verify-chain`).
- **Vision POD check & QR phone bridge (`/driver-live/:token`):** Optional Gemini Vision delivery photo audit and a 30-minute HMAC-signed mobile browser bridge.
- **Voice AI dispatcher (`Ctrl+K`) & cold-chain alerts:** Bilingual (`id-ID`/`en-US`) tool-calling command palette and simulated thermal/cargo-door alerts.
- **Fleet timeline replay & X-Ray overlay (`Ctrl+Shift+X`):** Historical playback scrubber and `1Hz` SSE batch-writer metrics with a 200-vehicle burst test.
- **On-device driving safety scoring:** Android `SensorManager` detection for harsh braking and rapid acceleration.

## License

MIT — see [LICENSE](LICENSE).
