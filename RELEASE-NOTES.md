# FLOW — Release Notes

## v2.1.0 — Android Offline-First Refocus & Core Fleet Dispatch Streamlining

`v2.1.0` refocuses FLOW around its production-oriented core: the **native Android Driver App** (`Kotlin`, `Jetpack Compose`, `Hilt`, `Room`, `WorkManager`, `OkHttp`, `SensorManager`), the **Spring Boot 4 / PostgreSQL + PostGIS** dispatch backend, and the **MapLibre GL Web Operations Console**.

### Summary of Changes
- **Removed Experimental Demo Modules:** Removed the in-memory digital twin simulator, chaos injector, voice AI command palette, 16x replay scrubber, X-Ray burst simulator overlay, and duplicate QR phone-bridge PWA (`web/` and `backend/`) so the codebase focuses cleanly on real fleet dispatch and the native Android driver client.
- **Preserved Core Fleet Capabilities & Schema Compatibility:** Kept all Flyway migrations (`V1`–`V8`), JWT refresh rotation + RBAC, single-use WebSocket tickets (`/ws/ops`), batched GPS ingestion (`TelemetryBatchWriter`), PostGIS geofences with JVM fallback, cold-chain telemetry alerting (`/api/ops/cold-chain/alerts`), POD geo-lock & integrity verification, driver safety telemetry scoring, SHA-256 hash-chained audit logs, and zero-PII public customer tracking (`/track/:token`).
- **Test & Dependency Cleanup:** Renamed web test files from phase numbers to domain modules (`publicTracking`, `podVerification`, `geofenceAndColdChain`, `auditChain`, `driverSafety`), updated Playwright E2E coverage to test the core operations journey, and removed unused `qrcode.react`.
- **Android App (`v2.1.0`):** Bumped `versionCode` to `4` and `versionName` to `2.1.0`; verified unit tests, Android Lint, and APK build.
- **Documentation Rewrite:** Restructured `README.md` and `docs/ARCHITECTURE.md` to lead with the Android Driver App offline-first architecture and include explicit **Architecture Decisions & Trade-offs** and **Known Limitations**.

---

## v2.0.0 — Expanded Telemetry, Spatial & Audit Capabilities

Added PostGIS geofencing (`V6`), cold-chain anomaly detection, POD verification (`V5`), public customer tracking links (`V4`), SHA-256 hash-chained audit logging (`V7`), batched telemetry persistence (`TelemetryBatchWriter`), `k6` load testing suite, and Android on-device `DrivingSafetyMonitor` edge telematics (`V8`).

---

## v1.0.0 — Initial Full-Stack Release

Initial release of the 3-stack FLOW platform: Spring Boot Kotlin backend with Flyway and Testcontainers integration tests, native Android Jetpack Compose driver app with Hilt/Room/WorkManager offline sync and foreground location tracking, React + TypeScript + MapLibre web console, Docker production stack, and 3-job parallel GitHub Actions CI.
