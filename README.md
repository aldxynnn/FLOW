# FLOW

Fleet tracking and dispatch — a live web console for dispatchers and an offline-first Android app for drivers.

[![CI](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml/badge.svg)](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-475569)](LICENSE)
![Kotlin](https://img.shields.io/badge/Backend-Kotlin%20%7C%20Spring%20Boot%204-7F52FF?logo=kotlin&logoColor=white)
![React](https://img.shields.io/badge/Web-React%2019%20%7C%20TypeScript-0284C7?logo=react&logoColor=white)
![Android](https://img.shields.io/badge/Android-Jetpack%20Compose-3DDC84?logo=android&logoColor=white)

**Links:** [Live Web Console](https://flow-fleet-operations.vercel.app) · [Android Driver APK](https://github.com/aldxynnn/FLOW/releases/latest) · [Release Notes](RELEASE-NOTES.md)

*(Demo access: click **Admin** or **Dispatcher** on the sign-in screen; no signup required. Android APK demo driver: `demo_driver` / `FlowDemo!2026`.)*

---

**What:** A fleet tracking and dispatch system: a web console where dispatchers see vehicles live and assign jobs, and an Android app for drivers.

**Why:** Dispatchers need to know where every vehicle is right now, and drivers often lose signal on the road.

**Key decisions**
- **WebSocket for live positions** — the map updates without refreshing, authenticated via short-lived single-use tickets (`POST /api/auth/ws-ticket`) so JWTs never appear in WebSocket URLs.
- **GPS sent in batches every ~3 seconds** — an in-memory bounded queue (`TelemetryBatchWriter`) coalesces GPS pings into 3-second PostgreSQL batch flushes, reducing database writes while keeping the map responsive.
- **Offline-first driver app (Room + WorkManager)** — GPS points and trip updates are saved locally on the phone and synced automatically with idempotency keys when the signal returns.
- **Spring Boot (Kotlin)** — chosen to build a strongly typed JVM backend alongside the Kotlin Android client.

**What I learned**
- Real-time systems and offline sync are harder than CRUD apps.
- Load testing with `k6` to check how the server behaves under many concurrent vehicles.

**How I built this:** AI-assisted development. I owned the architecture, data model, and testing.

---

## Screenshots

### Web Operations Console
| Fleet Operations Overview | Live Map Tracking & Trips |
| :---: | :---: |
| ![Fleet Operations Overview](docs/screenshots/web-dashboard.png) | ![Live Map Tracking and Trips](docs/screenshots/web-live-map.png) |

### Android Driver App
| Driver Trip List | Live Map & GPS Tracking | Proof of Delivery (POD) |
| :---: | :---: | :---: |
| ![Android Driver Trip List](docs/screenshots/android-driver-trips.png) | ![Android Live Map](docs/screenshots/android-active-trip.png) | ![Android POD](docs/screenshots/android-pod.png) |

<details>
<summary>More screenshots & demo GIF</summary>

![FLOW Live Demo](docs/media/flow-v2-demo.gif)
![Vehicle Management](docs/screenshots/web-vehicles.png)

</details>

---

## Core Features

- **Live vehicle map:** Real-time fleet positions over WebSocket (`/ws/ops`) with MapLibre GL and automatic 2D fallback.
- **Job assignment & dispatch:** Create trips, assign vehicles/drivers, manage vehicle maintenance status, and share read-only customer tracking links (`/track/:token`).
- **Offline-first Android driver app:** Foreground GPS tracking, Room local queue, and WorkManager background sync with `Idempotency-Key` headers.
- **Proof of delivery (POD):** Drivers upload delivery photos and report trip issues directly from the Android app.
- **Role-based access control:** Separate permissions for `ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, and `DRIVER`, with JWT access tokens and rotating refresh tokens.
- **PostGIS geofencing:** Define warehouse/hub zones and record vehicle entry, exit, and dwell time.

---

## Architecture

```mermaid
flowchart TB
    subgraph Clients["Clients"]
        Web["Web Console (React 19 + TypeScript + MapLibre)"]
        Android["Android Driver App (Kotlin + Compose + Room + WorkManager)"]
        Track["Public Customer Tracking (/track/:token)"]
    end

    subgraph Backend["Spring Boot 4 Backend (Kotlin / Java 21)"]
        Sec["JWT Rotation · RBAC · Single-Use WS Tickets · Rate Limiting"]
        Core["Trips, Vehicles, Geofencing, POD & Vehicle Tracking APIs"]
        Batch["TelemetryBatchWriter (3s PostgreSQL Batch Flush)"]
        WS["WebSocket Broker (/ws/ops)"]
    end

    subgraph Data["Persistence"]
        PG[("PostgreSQL 18 + PostGIS (Flyway V1–V8)")]
        PodFS[("POD Media Storage")]
    end

    Web -->|"HTTPS / WSS"| Sec
    Track -->|"Signed Token"| Sec
    Android -->|"HTTPS + Idempotency-Key"| Sec
    Sec --> Core
    Core --> Batch --> PG
    Core --> WS
    Core --> PodFS
```

Detailed sequence flows and Flyway `V1`–`V8` schema notes are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Tech Stack

- **Backend:** Kotlin, Java 21, Spring Boot 4, Spring Security, Spring Data JPA, WebSocket, Flyway, PostgreSQL 18 + PostGIS, Testcontainers
- **Web Console:** React 19, TypeScript, Vite, Tailwind CSS, TanStack Query, Zustand, MapLibre GL
- **Android App:** Kotlin, Jetpack Compose, Hilt, Room, WorkManager, Retrofit, DataStore
- **Testing & CI:** JUnit, Testcontainers, Vitest, Playwright, `k6`, GitHub Actions, Docker

---

## Getting Started

Prerequisites: Docker Desktop, Java 21, Node.js 22+, Android Studio (for the Android app).

```bash
# Windows (PowerShell)
.\scripts\dev.ps1

# Linux / macOS
chmod +x scripts/dev.sh && ./scripts/dev.sh
```

Open `http://localhost:5173` and sign in with the local dev account (`admin` / `TestPassword-ChangeMe-123!`).

For Android, copy `android/gradle.properties.example` to `android/gradle.properties` and run `android/` in Android Studio (emulator connects to `http://10.0.2.2:8080/api/`).

---

## Testing

```bash
# Backend unit + Testcontainers tests
cd backend/flow-backend && ./gradlew test bootJar --no-daemon

# Web lint, typecheck, unit & E2E tests
cd web && npm run lint && npm run typecheck && npm run test && npm run build && npm run test:e2e

# Android unit tests, lint & debug APK
cd android && ./gradlew testDebugUnitTest lintDebug assembleDebug --no-daemon
```

### `k6` Load Tests

The `scripts/load-test/` directory includes `k6` profiles (`smoke`, `standard`, `stress`) simulating concurrent drivers sending GPS updates while dispatchers query the operations board:

```powershell
$env:ADMIN_USERNAME="demo_admin"; $env:ADMIN_PASSWORD="FlowDemo!2026"
$env:DRIVER_USERNAME="demo_driver"; $env:DRIVER_PASSWORD="FlowDemo!2026"
.\scripts\load-test\run-load-test.ps1 -BaseUrl "http://localhost:8080" -Profile "standard"
```

---

## Extras / Experimental

- **3D map view (`deck.gl`) & fleet simulator:** Extruded 3D map layer with simulated vehicles and chaos scenarios (detours, breakdowns, deadzone sync).
- **Hash-chained audit log:** SHA-256 chained `audit_logs` table with an integrity check endpoint (`GET /api/audit/verify-chain`).
- **Vision POD check & QR phone bridge:** Optional Gemini Vision verification on delivery photos and a browser-based `/driver-live/:token` QR bridge.
- **Voice AI dispatcher (`Ctrl+K`) & cold-chain alerts:** Command palette with speech input and simulated temperature/door alerts.
- **Fleet timeline replay & X-Ray overlay (`Ctrl+Shift+X`):** Historical playback scrubber and live 1Hz SSE batch-writer metrics.
- **On-device driving safety scoring:** Android `SensorManager` checks for harsh braking and rapid acceleration.

---

## License

MIT — see [LICENSE](LICENSE).
