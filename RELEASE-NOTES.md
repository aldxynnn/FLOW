# FLOW — Release Notes

## v3.0.0 — Unified Graphite & Orange Redesign, Interactive 3D Truck Tour & Hardened Release Pipeline

`v3.0.0` unifies FLOW's visual identity across Web and Android, introduces the interactive Three.js WebGL2 freight product tour and isolated `/demo` sandbox, hardens the Android release and signing pipeline, and refreshes all visual documentation.

### Highlights
- **Interactive 3D Truck Product Tour (`/`):** Added a five-chapter scroll-driven Three.js `0.188.0` WebGL2 tour showcasing vehicle `B 9204 FLW` with interactive rotation, cab interior inspection, 30-second guided playback, synchronized day/night studio lighting, and instant static fallback for reduced motion or non-WebGL2 browsers.
- **Unified Graphite, Orange & White Visual Identity:** Aligned Web and Android around container orange (`#FF5618`), graphite (`#191B1E`), and clean paper surfaces (`#F5F5F3` / `#F4F4F1`), introducing waybill-inspired trip cards, `Ctrl+K` / `Cmd+K` quick trip search, printable consignment waybills, and persistent dark/light theme synchronization across all web surfaces and tabs.
- **Isolated Web Demo (`/demo` and `/demo/track/4`):** Added a self-contained in-memory dispatcher and customer tracking demo that makes zero backend API or WebSocket requests and resets cleanly on reload, while authenticated web sessions and the Android app continue to share the live Railway Spring Boot + PostGIS backend.
- **Role-Scoped Web Dashboard & Cache Isolation:** Scoped dashboard requests and TanStack Query trip caches strictly to the signed-in account so switching from admin to driver never triggers forbidden requests or displays stale trips.
- **Android Release Hardening (`versionCode = 7`, `versionName = 3.0.0`):**
  - Updated launcher icon and splash screen to the folded-parcel FLOW mark on a clean light background, aligned Home/Trips/Detail/Account screens with the waybill design contract, and verified zero crashes on Android emulator.
  - Added reproducible release signing configuration in `android/app/build.gradle.kts` (`android/keystore.properties` template + `FLOW_RELEASE_*` environment variables, v2/v3 APK signature schemes, fail-closed `FLOW_REQUIRE_RELEASE_SIGNING=true` guard, and compile-time rejection of `localhost`/`127.0.0.1`/`10.0.2.2` in release URLs).
  - Enabled verified R8 minification + resource shrinking for release APK distribution (`DEBUG=false`, no `-debug` suffix), scoped `ACCESS_LOCAL_NETWORK` to `src/debug/AndroidManifest.xml`, and gated WebView console/error logging in `TripMapCard` behind `BuildConfig.DEBUG`.
- **Direct Website APK Download & Documentation Overhaul:** Wired the landing tour's **Get the Android app** action to the stable GitHub Releases direct download URL (`FLOW-Android.apk`), fixed `.gitignore`'s unanchored `data/` pattern (recovering `TripRepositoryTest` into active CI coverage), replaced all pre-redesign screenshots with 21 optimized WebP captures, and expanded automated verification to **164 passing tests** (`68` backend, `45` Android, `39` web unit/component, `12` Playwright E2E).

### Compatibility & Installation Notes
- **Package ID:** `com.aldxynnn.flow` (`versionName = 3.0.0`, `versionCode = 7`, `minSdk = 26`, `targetSdk = 37`, `DEBUG = false`, R8 minified + resource shrunk, `2.73 MB`).
- **Signing & Upgrade Note:** Signed with FLOW's PKCS12 4096-bit RSA release keystore (APK Signature Scheme v2 & v3, certificate SHA-256 `b6ef08bd7d960e2eaaa7b598f11199cd1bdcbf6c802dc4ee371103ad96e5cca6`). Earlier `v2.1.0`–`v2.2.2` preview builds were debug-signed (`2.2.2-debug`) and superseded `v2.0.0` used a retired JKS key; devices with any prior FLOW installation must uninstall the previous build once before installing `v3.0.0`. Future `v3.x+` releases signed with this release key will upgrade in place seamlessly.
- **Artifact & Verification:** Attached on GitHub Releases as `FLOW-Android.apk` with companion `FLOW-Android.apk.sha256` (`71ceaf74b15a5d3e8d0d1beb57194091fa5743462c6ccc83d4a68fb0ac8c7ac1`).
- **Backend compatibility:** Fully compatible with the existing Railway backend (`2.2.0`, Flyway `V1`–`V9`) at `https://flow-production-6d55181e.up.railway.app/api/`.

---

## v2.2.2 — Android live map fix, driver UX polish & fresh visuals

- **Fixed Android live map rendering (`flow_map.html`):** Fixed a top-level `return` syntax error inside the `<script type="module">` block that stopped MapLibre from initializing on Android WebView, switched to `maplibre-gl@5.20.0` (matching the web console) with OpenFreeMap Positron vector tiles and compact attribution, and unified all fallback messages to English.
- **Driver-focused Android copy (`versionCode = 6`, `versionName = 2.2.2`):** Driver trips screen now shows *"Assigned trips"* with driver-specific copy instead of dispatcher *"Trip planning"*, hides redundant driver-name columns on driver screens, displays *"Delivered"* / *"Cancelled"* instead of *"0 min"* on finished trips, and removes internal library jargon from the offline sync card.
- **Richer live demo seed data:** Added `TRP-DEMO-003` (`ASSIGNED`) so recruiters can immediately test starting a trip on Android, added baseline driver safety profiles (`demo_driver` 96 / `demo_driver2` 88) so the safety leaderboard looks realistic out of the box, and kept the showcase live trip timestamp fresh on startup.
- **Refreshed screenshots & offline-sync GIF:** Replaced all 6 Android & Web screenshots (eliminating the old 28,012 km and mixed-language screenshots) and added an offline-sync demo GIF captured on Pixel 9 emulator.
- Added [`DESIGN.md`](DESIGN.md) documenting FLOW's design tokens and UX rules.

## v2.2.1 — Live demo cleanup & shorter README

- **Fixed inflated trip distance.** Route distance now skips GPS jumps longer than 2 km that would need a speed above 200 km/h. On the live demo, mixed test devices had turned a 150 km Jakarta–Bandung trip into 28,000 km.
- **Self-cleaning demo.** New `DemoShowcaseMaintenance` job (demo deployments only) runs on startup and every night at 03:00 WIB: it cancels in-progress trips with no driver activity for 20 hours through the normal cancel flow, and starts one fresh demo trip if the map would otherwise be empty.
- **README rewritten for first-time readers.** Added a "Try it in 1 minute" table and a "Problems I ran into" section. Detailed tables moved to [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#5-implementation-reference).
- Android app is unchanged from v2.2.0.

## v2.2.0 — Production Hardening, Native MapLibre & Full-Stack Audit Remediation

`v2.2.0` resolves every P0 blocker, P1 architecture/concurrency/test gap, and P2 polish item identified in our full 10-pillar engineering audit across Android, Backend, Web, Database, and CI/CD.

### Highlights
- **Removed Remaining Over-Engineering & Demo Theater:**
  - Removed the orphaned `coldchain` backend/web module (`ColdChainAnomalyService`, `/api/ops/cold-chain/*`, `ColdChainAlertsPanel`).
  - Removed `@deck.gl/*` from `web/` and migrated `LiveTrackingMap` to **native MapLibre GeoJSON sources & layers**, slashing the main application JS chunk from `2.33 MB` down to `~149 kB` (`35 kB` gzip) and reaching `0` `npm audit` vulnerabilities.
  - Replaced fake 10-city POD geo-lock and synthetic camera metadata strings with honest 2-layer verification (MIME/magic-byte & size validation + optional Gemini Vision outside `@Transactional`).
  - Trimmed `SplashScreen.kt` from 1,309 lines and removed the artificial 3.6-second startup delay for instant cold start.
- **Backend Concurrency, Real JDBC Batching, Flyway `V9` & Security:**
  - Switched `TelemetryBatchWriter` from JPA `saveAll()` to real **`JdbcTemplate.batchUpdate()`** with `inFlight` read-your-writes consistency and per-row poison-pill isolation.
  - Hardened `AuditService` with `PROPAGATION_REQUIRES_NEW` + PostgreSQL `pg_advisory_xact_lock` and keyset-paginated `verifyChain()`.
  - Added pessimistic locking on `RefreshToken`, `Trip`, `Vehicle`, and `DriverSafetyProfile`; moved WebSocket broadcasts, cache invalidations, and telemetry enqueues to `afterCommit`; aligned safety score formula 1:1 with Android; added scheduled idempotency key pruning and `GeofenceService.clearSubject()`.
  - Added additive Flyway **`V9__indexes_and_safety_foreign_keys.sql`** (`idx_trips_vehicle_plate` + orphan-safe foreign keys on driver safety tables).
  - Disabled Swagger/OpenAPI by default (`OPENAPI_ENABLED=false`), replaced bulk rate-limiter clears with TTL/LRU eviction, keyed login rate limits by `IP + username`, added rate limits on POD upload, telemetry, and audit verification, hid raw Jackson parser errors, and added startup POD file restoration & automatic tracking token renewal in `DemoDataSeeder`.
- **Android Hardening, Modularization & Test Expansion (`versionCode = 5`, `versionName = 2.2.0`):**
  - Encrypted `SessionStore` tokens with Android Keystore AES-256-GCM (`TokenCrypto`), isolated cached trips into a separate DataStore, and cleared cached trips + Room offline queue on logout or account switch.
  - Enforced strict per-trip FIFO checks in `TripRepository` before direct API calls, preserved earliest `START`/`COMPLETE` rows, sent `recordedAtIso`, queued `5xx`/`429`, guarded `OfflineSyncProcessor` with a `Mutex` and `MAX_RETRY_ATTEMPTS = 10`, and fixed a real Room `MIGRATION_1_2` `defaultValue` mismatch caught by our new Robolectric migration test.
  - Hardened `FlowApp` cold-start lifecycle, `LocationService` (`@Volatile` fields + stale/low-accuracy fix filter + safe delta re-crediting), `DrivingSafetyMonitor` (reachable 5–20s GPS delta window + per-trip reset), `TripMapCard` (`JSONObject` encoding + async map handshake), and `PodImageCompressor` (Hilt-injected + temp file cleanup).
  - Modularized all large Compose screens, consolidated all colors into `ui/Theme.kt`, unified UI copy in English, gated demo credentials behind `BuildConfig.DEMO_MODE`, added adaptive + monochrome launcher icons (`0` non-dependency Android Lint findings, `0` Kotlin compiler warnings), and expanded Android tests to **41 tests**.
- **Web Runtime, CSP Security & UX Polish:**
  - Eliminated double WebSocket connections (`wsCount === 1`), fixed `RoutePlaybackMap` WebGL context thrashing on live pings, added `Content-Security-Policy` headers in `vercel.json` & `nginx.conf`, preserved Nginx security headers on `/assets/`, added auto-renewal checks for expiring customer tracking tokens, distinguished POD `404` vs `5xx` errors, preserved sessions on transient network refresh failures, aligned `ReportsPage` filters with CSV export, gated demo login with `VITE_DEMO_MODE`, and tightened Playwright E2E mocks (no catch-all).
- **Infrastructure, PostGIS CI & Test Coverage (138 Automated Tests Total):**
  - Aligned Gradle daemon toolchains to Java 21, switched `docker-compose*.yml` and Testcontainers to **`postgis/postgis:17-3.5`** so real PostGIS `ST_Contains` executes in CI, upgraded GitHub Actions to Node-24-native versions, fixed `scripts/dev.ps1`, `scripts/validate.ps1`, and k6 load test scripts (fail-fast auth, no `/api/health` fallback).

---

## v2.1.0 — Android Offline-First Refocus & Core Fleet Dispatch Streamlining

`v2.1.0` refocused FLOW around its production-oriented core: the **native Android Driver App**, the **Spring Boot 4 / PostgreSQL + PostGIS** dispatch backend, and the **MapLibre GL Web Operations Console**, removing experimental demo modules (digital twin simulator, chaos injector, voice AI palette, 16x replay scrubber, X-Ray burst overlay, and QR phone-bridge PWA).

---

## v2.0.0 — Expanded Telemetry, Spatial & Audit Capabilities

Added PostGIS geofencing (`V6`), POD verification (`V5`), public customer tracking links (`V4`), SHA-256 hash-chained audit logging (`V7`), batched telemetry persistence (`TelemetryBatchWriter`), `k6` load testing suite, and Android on-device `DrivingSafetyMonitor` edge telematics (`V8`).

---

## v1.0.0 — Initial Full-Stack Release

Initial release of the 3-stack FLOW platform: Spring Boot Kotlin backend with Flyway and Testcontainers integration tests, native Android Jetpack Compose driver app with Hilt/Room/WorkManager offline sync and foreground location tracking, React + TypeScript + MapLibre web console, Docker production stack, and 3-job parallel GitHub Actions CI.
