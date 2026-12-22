# FLOW — Offline-First Fleet Driver App

**FLOW helps a small logistics team dispatch delivery trips and see where their trucks are, even when drivers lose signal on the road.**

Drivers use a native Android app to start trips, share GPS, and submit proof of delivery. If the phone goes offline in a tunnel or a rural area, every action is saved on the phone and sent in the original order once the connection is back. Dispatchers follow every trip live on a web console.

[![FLOW CI](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml/badge.svg)](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml)
[![Release](https://img.shields.io/badge/Release-v2.3.0-112F25)](RELEASE-NOTES.md)
[![License](https://img.shields.io/badge/License-MIT-475569)](LICENSE)

**Stack:** Android (Kotlin, Jetpack Compose, Hilt, Room, WorkManager) · Backend (Kotlin, Spring Boot 4, PostgreSQL 17 + PostGIS) · Web (React 19, TypeScript, MapLibre GL)

---

## Try it in 1 minute

| What | Link | Login |
| :--- | :--- | :--- |
| **Web console** (dispatcher view) | [flow-fleet-operations.vercel.app](https://flow-fleet-operations.vercel.app) | Click a **Demo access** button, or `demo_dispatcher` / `FlowDemo!2026` |
| **Android app** (driver view) | [Download APK from Releases](https://github.com/aldxynnn/FLOW/releases/latest) | `demo_driver` / `FlowDemo!2026` |
| Backend health | [/api/health](https://flow-production-6d55181e.up.railway.app/api/health) | — |

> [!NOTE]
> The backend runs on a free tier. The first request after a quiet period can take ~30 seconds while it wakes up. Demo data is reset automatically every night.

**Suggested walkthrough:** open the web console as dispatcher → watch the live trip on the map → open the trip to see its route and the customer tracking link → install the APK, log in as the driver, and turn on airplane mode while a trip is running to see the offline queue.

### Offline sync in action

<p align="center">
  <img src="docs/screenshots/android-offline-sync.gif" width="320" alt="Android driver app queuing GPS updates in Room while in airplane mode and syncing automatically once back online" />
</p>

---

## Screenshots

| Driver trip list | Live trip & GPS | Proof of delivery |
| :---: | :---: | :---: |
| ![Android driver trip list](docs/screenshots/android-driver-trips.png) | ![Android live trip with GPS map](docs/screenshots/android-active-trip.png) | ![Android proof of delivery](docs/screenshots/android-pod.png) |

| Web: fleet overview | Web: live map & trips | Web: vehicles |
| :---: | :---: | :---: |
| ![Web fleet overview](docs/screenshots/web-dashboard.png) | ![Web live map](docs/screenshots/web-live-map.png) | ![Web vehicles](docs/screenshots/web-vehicles.png) |

---

## What I built

### Android driver app (main focus)
- **Lightweight native UI.** Built in pure Jetpack Compose with zero WebView overhead on the driver home screen, one-tap handoff to Google Maps for turn-by-turn navigation, an optional on-demand 2D route preview in trip detail, and automatic day/night appearance.
- **Works offline.** Starting a trip, GPS points, and completing a trip are stored in a local Room queue and sent by WorkManager when the network returns. Actions for the same trip are always sent in order, so the server never gets "complete" before "start".
- **Safe retries.** Each queued request carries an `Idempotency-Key`, so a request retried after a timeout is not counted twice on the server.
- **Background GPS.** A foreground location service keeps tracking while the app is in the background and drops stale or inaccurate fixes.
- **Secure login.** Tokens are encrypted with the Android Keystore. When many requests get `401` at the same time, only one token refresh is made.
- **Proof of delivery.** Photos are resized and compressed to ≤ 1 MB before upload.
- **Role-aware screens.** Built around the driver workflow, while adapting navigation and tools if a dispatcher, fleet manager, or admin signs in.

### Backend
- Trip lifecycle (create → assign → start → track → complete or cancel) with optional pinned **origin & destination coordinates** (`V10`) and **role-based access**: admin, fleet manager, dispatcher, driver.
- Row locks so two dispatchers can't assign the same truck at the same time.
- GPS points are written to PostgreSQL in batches every 3 seconds instead of one insert per point.
- **Geofences** (hub, warehouse, cold storage, restricted areas) checked with PostGIS.
- JWT access + refresh tokens with rotation, rate limiting, and a tamper-evident SHA-256 audit log.

### Web console
- Crisp 2D live fleet map over WebSocket showing real origin/destination pins, live vehicle positions, recorded GPS trails, and PostGIS geofences (always accessible from the top bar).
- Dispatch modal with OpenStreetMap Nominatim place search and 1-click saved-geofence hub selection so trip endpoints map to real coordinates.
- Trip route playback with harsh-brake markers, vehicle & maintenance management, user management, CSV export, and SHA-256 audit chain verification.
- Public **customer tracking link** (`/track/:token`) that shows delivery progress without login and without the driver's personal data.

```mermaid
flowchart LR
    A["Android driver app<br/>Room + WorkManager queue"] -->|"HTTPS + Idempotency-Key"| B["Spring Boot API"]
    W["Web console<br/>React + MapLibre"] -->|"HTTPS + WebSocket"| B
    T["Customer tracking link"] -->|"read-only"| B
    B --> P[("PostgreSQL + PostGIS")]
```

Full diagrams, file-level details, and design trade-offs are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Problems I ran into

- **Out-of-order sync.** Early versions retried each failed request on its own. After a long offline period, a "complete trip" request could reach the server before the GPS points. I fixed this with a per-trip queue: if a trip has anything pending, new actions for that trip wait behind it.
- **Double-counted retries.** A GPS ping that timed out on the phone but actually reached the server was counted twice in the driver safety score. Adding idempotency keys (stored on the server) fixed it.
- **A 28,000 km trip.** On the live demo, a 150 km Jakarta–Bandung trip showed 28,000 km. GPS points from different test devices were jumping between cities, and every jump was added to the distance. The backend now ignores jumps that would need a speed above 200 km/h, and a nightly job closes trips abandoned by demo visitors.

---

## Known limitations

- **Single server instance.** WebSocket updates, rate limits, and the GPS write buffer live in memory. Running more than one backend instance would need Redis or a message broker.
- **Local photo storage.** Delivery photos are stored on the server disk, not S3/R2.
- **Photo upload needs a connection.** Trip actions work offline, but uploading a delivery photo does not yet.
- **Fixed sensor thresholds.** Harsh-braking detection does not calibrate to how the phone is mounted.

---

## Tests & CI

GitHub Actions runs every push on all three apps: [`ci.yml`](.github/workflows/ci.yml).

| App | What is tested | Tests |
| :--- | :--- | :---: |
| Android | ViewModel, offline queue order, sync retry rules, token refresh under concurrent 401s, Room migration, image compression, safety scoring | 41 |
| Backend | Auth/RBAC, trip lifecycle, geofences, audit chain, batch writer, demo maintenance, plus integration tests against real PostGIS (Testcontainers) | 68 |
| Web | Unit/component tests (Vitest) and end-to-end smoke tests (Playwright) | 35 + 2 E2E |

---

## Run locally

**Requirements:** Docker, Java 21, Node.js 22+, Android Studio.

```powershell
# Windows: starts PostgreSQL + PostGIS (:5433), backend (:8080), web console (:5173)
.\scripts\dev.ps1
```

```bash
# Linux / macOS
chmod +x scripts/dev.sh && ./scripts/dev.sh
```

Open `http://localhost:5173` and log in with `admin` / `TestPassword-ChangeMe-123!`. Set `FLOW_DEMO_SEED_ENABLED=true` to load the demo accounts and sample trips.

**Android:**

```bash
cd android
cp gradle.properties.example gradle.properties
./gradlew testDebugUnitTest assembleDebug
```

The emulator build talks to `http://10.0.2.2:8080/api/`. Release builds require an HTTPS URL:
`./gradlew assembleRelease -PFLOW_RELEASE_API_BASE_URL=https://your-api.example.com/api/`

All environment variables are listed in [`.env.example`](.env.example).

---

Built by [Aldiyanto](https://github.com/aldxynnn) · MIT License
