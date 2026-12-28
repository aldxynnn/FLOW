# FLOW — Offline-First Fleet Driver App

**FLOW helps logistics teams assign trips, follow trucks and confirm deliveries.**

Drivers use a native Android app to start trips, share GPS, and submit proof of delivery. If the phone goes offline, it queues trip starts, GPS points and trip completions in order until the connection returns. Dispatchers follow every trip live on a web console.

[![FLOW CI](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml/badge.svg)](https://github.com/aldxynnn/FLOW/actions/workflows/ci.yml)
[![Release](https://img.shields.io/badge/Release-v2.2.2-DB4810)](RELEASE-NOTES.md)
[![License](https://img.shields.io/badge/License-MIT-475569)](LICENSE)

**Stack:** Android (Kotlin, Jetpack Compose, Hilt, Room, WorkManager) · Backend (Kotlin, Spring Boot 4, PostgreSQL 17 + PostGIS) · Web (React 19, TypeScript, MapLibre GL)

---

## Product tour and demo

![FLOW tour with a graphite truck and an orange shipping container](docs/screenshots/flow-tour.png)

On Windows, run [Review-FLOW.cmd](Review-FLOW.cmd) with Node.js 22+ installed. Keep its terminal open while reviewing. On other platforms run `cd web && npm ci && npm run dev`. Use the local URL printed by Vite.

| View | How to try it |
| --- | --- |
| Product tour · `/` | Scroll or use the chapters to follow a shipment. Drag the truck or focus it and use the arrow keys. Press Home to reset the angle. Select **Cab view** to inspect the cab or **Play tour** to watch the 30-second delivery sequence. Scroll or drag to take control. Reduced motion and browsers without WebGL2 use a still for each chapter. |
| Dispatcher · `/demo` | Select **Try demo**. Filter stale GPS signals, locate a vehicle, then use **Ctrl+K** or **Cmd+K** to find plate `9204`. Open **Proof of Delivery**. |
| Customer · `/demo/track/4` | Review a completed sample shipment. Real dispatcher links continue to use `/track/:token`. |
| Sign in · `/login` | Use the existing backend and organization credentials. Signed-in users go straight to their workspace. |

Use the sun or moon button to change the web theme. Flow remembers the choice on this browser across the tour, sign-in, workspace, and tracking pages. Printed waybills stay light. On smaller screens, administrators can open **More** for Audit Log, People, and Profile.

The dispatcher demo uses in-memory sample data. It never starts an authenticated API or WebSocket session. Opening a new tab or reloading starts a fresh run. Map tiles require internet access. The Android app and real account login still use the backend described below.

For a separate API host, set `VITE_API_BASE_URL` to its API root (including `/api`) before building. Local development defaults to `http://localhost:8080/api`. The production site at `flow-fleet-operations.vercel.app` defaults to the hosted Railway API. Other builds use same-origin `/api` and `/ws` endpoints unless configured explicitly. Allow the web origin on the API server and include the target API and WebSocket origins in the hosting policy.

### Android preview on Windows

Debug builds connect to the hosted Railway API by default. For the **Sign in as demo driver** shortcut, set `FLOW_DEMO_PASSWORD` to the public seed password in your ignored `android/gradle.properties` or build environment. The shortcut stays hidden if the value is empty. Install the Android SDK and Java 21, then run the following in PowerShell from the repository root.

```powershell
cd android
.\gradlew.bat assembleDebug "-PFLOW_DEBUG_API_BASE_URL=https://flow-production-6d55181e.up.railway.app/api/"
if ($LASTEXITCODE) { throw "Android build failed" }
New-Item -ItemType Directory -Path ..\web\local-preview -Force | Out-Null
Copy-Item -LiteralPath .\app\build\outputs\apk\debug\app-debug.apk -Destination ..\web\local-preview\FLOW-Online.apk
..\Review-FLOW.cmd
```

Choose **Driver app**, then **Get the Android app**. Restart the launcher after adding the APK. Git ignores the local APK. Production builds link to GitHub Releases.

On a dedicated public demo deployment, set both `VITE_DEMO_MODE=true` and `VITE_DEMO_PASSWORD` to enable sample account shortcuts. Any value included in a web bundle or APK is public. Never use private credentials for these shortcuts or mix the demo dataset with real fleet data. The isolated web demo needs neither setting.

## Try it in 1 minute

| What | Link | Login |
| :--- | :--- | :--- |
| **Web console** (dispatcher view) | [flow-fleet-operations.vercel.app](https://flow-fleet-operations.vercel.app) | Use **Try demo** for sample trips or sign in for live dispatch |
| **Android app** (driver view) | [Download APK from Releases](https://github.com/aldxynnn/FLOW/releases/latest) | `demo_driver` |
| Backend health | [/api/health](https://flow-production-6d55181e.up.railway.app/api/health) | — |

> [!NOTE]
> The hosted API may take a moment to wake up. Only authenticated sessions use the live fleet. Trips shown under `/demo` stay in that browser tab.

**Suggested walkthrough:** open the web console as dispatcher → watch the live trip on the map → open the trip to see its route and the customer tracking link → install the APK, log in as the driver, and turn on airplane mode while a trip is running to see the offline queue.

### Dispatcher workspace

![Sample fleet with live and stale GPS indicators in dark mode](docs/screenshots/flow-workspace.png)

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

[GitHub Actions](.github/workflows/ci.yml) checks all three apps on pull requests and pushes to `main` or `master`.

| App | What is tested | Tests |
| :--- | :--- | :---: |
| Android | ViewModel, offline queue order, sync retry rules, token refresh under concurrent 401s, Room migration, image compression, safety scoring | 38 |
| Backend | Auth/RBAC, trip lifecycle, geofences, audit chain, batch writer, demo maintenance, plus integration tests against real PostGIS (Testcontainers) | 68 |
| Web | 39 unit and component tests (Vitest) and 12 browser scenarios for the tour, demo, dispatch and driver workflows (Playwright) | 51 |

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

Debug builds use Railway. To run your own backend on the emulator host, pass `-PFLOW_DEBUG_API_BASE_URL=http://10.0.2.2:8080/api/`. Release builds require an explicit HTTPS URL:
`./gradlew assembleRelease -PFLOW_RELEASE_API_BASE_URL=https://flow-production-6d55181e.up.railway.app/api/`

For a dedicated demo release, provide the public sample `FLOW_DEMO_PASSWORD` and append `-PFLOW_DEMO_MODE=true`. Customer builds should keep demo mode off and use the project’s release key. Check the installed app version under **Account**. The build variant remains available in Android package metadata.

All environment variables are listed in [`.env.example`](.env.example).

---

Built by [Aldiyanto](https://github.com/aldxynnn) · MIT License
