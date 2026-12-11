# FLOW — Engineering Roadmap & Completed Milestones

## v1.0 Baseline — Multi-Surface Fleet Operations
- [x] **Backend (Spring Boot + Kotlin + PostgreSQL + Flyway):** Stateless JWT access + rotating refresh tokens, strict 4-role RBAC (`ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, `DRIVER`), fail-fast `application-prod.properties`, OpenAPI/Actuator observability, and PostgreSQL Testcontainers integration suite.
- [x] **Android Driver App (Kotlin + Jetpack Compose + Hilt):** Foreground GPS tracking service, offline-first Room + WorkManager telemetry queue, compressed Proof of Delivery uploads, trip issue reporting, MockK + Turbine unit tests, and R8 release hardening.
- [x] **Web Operations Console (React + TypeScript + Vite + MapLibre GL):** Live WebSocket fleet map, automatic token refresh & socket reconnect, route history polyline playback, vehicle maintenance scheduling, CSV exports, and audit log viewer.
- [x] **Delivery & CI/CD:** Multi-stage Dockerfiles (`docker-compose.prod.yml`), cross-platform local launcher (`scripts/dev.{ps1,sh}`), and 3-stack parallel GitHub Actions CI.

## v2.0 — 3D Tactical Map, Edge Telematics & Cryptographic Audit Ledger
- [x] **3D Operations Map & Digital Twin Simulator:** MapLibre 3D building extrusions + `deck.gl` fleet layers, OSRM detour routing with caching/fallback, hazard & breakdown simulation, and zero-PII public shipment tracking (`/track/:token`).
- [x] **Phone-as-a-Truck QR Bridge & 3-Layer POD Audit:** Ephemeral 30-minute HMAC QR pairing (`/driver-live/:token`) and 3-layer Proof of Delivery verification (`<= 150m` geo-lock, MIME/EXIF check, Gemini Vision OCR with deterministic heuristic fallback).
- [x] **PostGIS Geofencing & Cold-Chain Alerts:** Interactive polygon geofences (`ST_Contains` + pure-JVM fallback), `2.0°C–8.0°C` thermal excursion alerts, and cargo door breach warnings.
- [x] **Bilingual AI Dispatch Palette (`Ctrl+K`):** Tool-calling dispatcher (`id-ID` / `en-US`) with deterministic local parser fallback and step-by-step execution trace.
- [x] **Fleet Time-Machine & SHA-256 Audit Ledger:** Multi-vehicle historical timeline scrubber (`1x`/`4x`/`16x`) and tamper-evident SHA-256 hash-chained `audit_logs` (`GET /api/audit/verify-chain`).
- [x] **Buffered Ingestion, Engineering X-Ray & `k6` Stress Suite:** Bounded 3-second batch GPS writer, 1Hz Admin SSE X-Ray telemetry (`Ctrl+Shift+X`), 200-vehicle burst probe, `k6` virtual-driver load scripts, and Android `SensorManager` safety scoring.
