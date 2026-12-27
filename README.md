# FLOW — Offline-First Fleet Driver App

**FLOW helps a small logistics team dispatch delivery trips and see where their trucks are, even when drivers lose signal on the road.**

Drivers use a native Android app to start trips, share GPS, and submit proof of delivery. If the phone goes offline in a tunnel or a rural area, every action is saved on the phone and sent in the original order once the connection is back. Dispatchers follow every trip live on a web console.

[![FLOW CI](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml/badge.svg)](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml)
[![Release](https://img.shields.io/badge/Release-v2.2.2-112F25)](RELEASE-NOTES.md)
[![License](https://img.shields.io/badge/License-MIT-475569)](LICENSE)

**Stack:** Android (Kotlin, Jetpack Compose, Hilt, Room, WorkManager) · Backend (Kotlin, Spring Boot 4, PostgreSQL 17 + PostGIS) · Web (React 19, TypeScript, MapLibre GL)

---

## Local design preview

![FLOW tour with a graphite truck and an orange shipping container](docs/screenshots/flow-tour.png)

On Windows, run [Review-FLOW.cmd](Review-FLOW.cmd) with Node.js 22+ installed. Keep its terminal open while reviewing. On other platforms run `cd web && npm ci && npm run dev`. Use the local URL printed by Vite.

| View | How to try it |
| --- | --- |
| Product tour · `/` | Scroll or use the chapters to follow a shipment. Drag the truck or focus it and use the arrow keys. Press Home to reset the angle. Reduced motion and browsers without WebGL2 use a still for each chapter. |
| Dispatcher · `/demo` | Select **Try demo**. Filter stale GPS signals, locate a vehicle, then use **Ctrl+K** or **Cmd+K** to find plate `9204`. Open **Proof of Delivery**. |
| Customer · `/demo/track/4` | Review a completed sample shipment. Real dispatcher links continue to use `/track/:token`. |
| Sign in · `/login` | Use the existing backend and organization credentials. Signed-in users go straight to their workspace. |

The dispatcher demo uses in-memory sample data. It never starts an authenticated API or WebSocket session. Opening a new tab or reloading starts a fresh run. Map tiles require internet access. The Android app and real account login still use the backend described below.

### Android preview on Windows

The default debug build connects to the development server at `10.0.2.2:8080` from the Android emulator. To use the hosted API without running a local backend, build a separate preview with the Android SDK and Java installed. From the repository root in PowerShell, run

```powershell
cd android
.\gradlew.bat assembleDebug "-PFLOW_DEBUG_API_BASE_URL=https://flow-production-6d55181e.up.railway.app/api/"
if ($LASTEXITCODE) { throw "Android build failed" }
New-Item -ItemType Directory -Path ..\web\local-preview -Force | Out-Null
Copy-Item -LiteralPath .\app\build\outputs\apk\debug\app-debug.apk -Destination ..\web\local-preview\FLOW-Online.apk
..\Review-FLOW.cmd
```

Choose **Driver app** then **Get the Android app**. For a public demo installation, set `VITE_DEMO_MODE=true` and optionally `VITE_DEMO_PASSWORD` for autofill. Only use a public demo value because Vite embeds it in the browser bundle. The launcher detects the APK at startup. Restart it after adding the file. This local debug APK uses the hosted backend and the driver account below. The sample web workspace runs independently. Git ignores the APK and production builds link to GitHub Releases.

## Try it in 1 minute

| What | Link | Login |
| :--- | :--- | :--- |
| **Web console** (dispatcher view) | [flow-fleet-operations.vercel.app](https://flow-fleet-operations.vercel.app) | Use **Try demo** in the local preview or sign in with your dispatcher account |
| **Android app** (driver view) | [Download APK from Releases](https://github.com/aldxynnn/FLOW/releases/latest) | `demo_driver` |
| Backend health | [/api/health](https://flow-production-6d55181e.up.railway.app/api/health) | — |

> [!NOTE]
> The backend runs on a free tier. The first request after a quiet period can take ~30 seconds while it wakes up. Demo data is reset automatically every night.

**Suggested walkthrough:** open the web console as dispatcher → watch the live trip on the map → open the trip to see its route and the customer tracking link → install the APK, log in as the driver, and turn on airplane mode while a trip is running to see the offline queue.

### Offline sync in action

<p align="center">
  <img src="docs/screenshots/android-offline-sync.gif" width="320" alt="Android driver app queuing GPS updates in Room while in airplane mode and syncing automatically once back online" />
</p>

---

## Screenshots from the published version

| Driver trip list | Live trip & GPS | Proof of delivery |
| :---: | :---: | :---: |
| ![Android driver trip list](docs/screenshots/android-driver-trips.png) | ![Android live trip with GPS map](docs/screenshots/android-active-trip.png) | ![Android proof of delivery](docs/screenshots/android-pod.png) |

| Web: fleet overview | Web: live map & trips | Web: vehicles |
| :---: | :---: | :---: |
| ![Web fleet overview](docs/screenshots/web-dashboard.png) | ![Web live map](docs/screenshots/web-live-map.png) | ![Web vehicles](docs/screenshots/web-vehicles.png) |

---

## What I built

### Android driver app (main focus)
- **Works offline.** Starting a trip, GPS points, and completing a trip are stored in a local Room queue and sent by WorkManager when the network returns. Actions for the same trip are always sent in order, so the server never gets "complete" before "start".
- **Safe retries.** Each queued request carries an `Idempotency-Key`, so a request retried after a timeout is not counted twice on the server.
- **Background GPS.** A foreground location service keeps tracking while the app is in the background and drops stale or inaccurate fixes.
- **Secure login.** Tokens are encrypted with the Android Keystore. When many requests get `401` at the same time, only one token refresh is made.
- **Proof of delivery.** Photos are resized and compressed to ≤ 1 MB before upload.
- **Role-aware screens.** Built around the driver workflow, while automatically adapting navigation and tools if a dispatcher, fleet manager, or admin signs in.

### Backend
- Trip lifecycle (create → assign → start → track → complete or cancel) with **role-based access**: admin, fleet manager, dispatcher, driver.
- Row locks so two dispatchers can't assign the same truck at the same time.
- GPS points are written to PostgreSQL in batches every 3 seconds instead of one insert per point.
- **Geofences** (hub, warehouse, restricted areas) checked with PostGIS.
- JWT access + refresh tokens with rotation, rate limiting, and a tamper-evident audit log.

### Web console
- Live fleet map over WebSocket, trip route playback, geofence editor, vehicle maintenance, user management, CSV export.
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
| Android | ViewModel, offline queue order, sync retry rules, token refresh under concurrent 401s, Room migration, image compression, safety scoring | 37 |
| Backend | Auth/RBAC, trip lifecycle, geofences, audit chain, batch writer, demo maintenance, plus integration tests against real PostGIS (Testcontainers) | 68 |
| Web | Unit/component tests (Vitest) and end-to-end checks for the tour, demo and live workflows (Playwright) | 40 |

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

Open `http://localhost:5173/login` and log in with `admin` / `TestPassword-ChangeMe-123!`. Set `FLOW_DEMO_SEED_ENABLED=true` to load the demo accounts and sample trips.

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
