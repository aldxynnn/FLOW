# FLOW v3.0 — "Cargo Diorama" Design Contract

## 1. Product Brief (Phase 1)
- **Product:** Offline-first fleet driver cockpit (Android Jetpack Compose) and real-time 3D dispatch console (Web React + Tailwind + MapLibre) for corridor freight logistics.
- **Users:** Field truck drivers glancing at phone mounts in daylight glare or night cabs with intermittent cellular coverage, and dispatchers/fleet managers overseeing live corridors, PostGIS geofences, proof of delivery, and SHA-256 audit trails on desktop screens.
- **Primary job:** Monitor live corridor progress and inspect/share shipment status in one glance (Web); manage assigned deliveries and hold-to-complete safely without accidental taps while offline-capable (Android).
- **Three adjectives:** Tactile, spatial, calm-precision.
- **Two it must NOT feel like:** Generic dark-mode crypto/SaaS template, cluttered spreadsheet admin panel.
- **Reference anchors:** Architectural clay/ceramic scale models (dioramas), Japanese transit corridor strips, Apple Wallet stacked passes, and physical industrial waybill stamps.

## 2. Aesthetic Direction & Signature Elements (Phase 2)
- **Direction chosen:** **Cargo Diorama (90% Ceramic Scale-Model Spatial UI + 10% High-Contrast Espresso Telemetry)** — warm ceramic surfaces (`#FFFDFB`) floating over a full-bleed pitched 3D MapLibre canvas, punctuated by Persimmon Coral (`#F94119`) exclusively for active motion/routes/primary accents and Espresso Ink (`#141210`) for high-contrast telemetry capsules and primary actions.
- **Rejected default:** Flat forest-green/gray sidebar + 5 KPI card boxes + boxed map widget (standard SaaS dashboard layout).
- **Signature elements:**
  1. **Living 3D Corridor Diorama Ribbon (Web):** Floating top ceramic capsule connecting an isometric Port Crane → coral corridor progress bar with an Espresso Ink moving telemetry capsule → isometric Warehouse Hub.
  2. **3D Pop-Out Isometric Truck Cards (Web & Android):** Tactile Ceramic White cards where a bespoke isometric truck breaks cleanly above the top-right edge, paired on Android with a swipeable Apple-Wallet deck and a 1-second haptic Hold-to-Complete radial ring.

## 3. Design Tokens

### Color Palette (`web/src/index.css` & `android/.../ui/Theme.kt`)

| Role | Token (Web / Android) | Light (Cargo Diorama) | Night-Cab Dark (Android) | Contrast / Usage |
| --- | --- | --- | --- | --- |
| Warm Canvas | `--color-diorama-canvas` / `DioramaCanvas` | `#F7F3EE` | `#110F0D` | Page backdrop, secondary surface wells |
| Ceramic Surface | `--color-diorama-surface` / `CeramicWhite` | `#FFFDFB` | `#1C1916` | Floating pills, cards, drawers, sheets |
| Warm Apricot | `--color-diorama-apricot` / `WarmApricot` | `#FFF2E8` | `#2E2019` | Plate badges, active metric tiles, peek deck card |
| Apricot Deep | `--color-diorama-apricot-deep` / `ApricotDeep` | `#FFE3D0` | `#3D281D` | Secondary stacked card / hover accent |
| Persimmon Coral | `--color-diorama-coral` / `PersimmonCoral` | `#F94119` | `#FF6240` | Active routes, active dock squircle, progress bar, hold ring |
| Coral Ink | `--color-diorama-coral-ink` / `CoralInk` | `#C72E0C` | `#FF8366` | Coral text on `#FFFDFB`/`#FFF2E8` (≥ 4.6:1 WCAG AA) |
| Espresso Ink | `--color-diorama-ink` / `EspressoInk` | `#141210` | `#F7F2EC` | Primary headings, dark floating telemetry pills, primary buttons |
| Espresso Soft | `--color-diorama-ink-soft` / `EspressoSoft` | `#463F3A` | `#CEC5BC` | Secondary body copy (≥ 8.5:1) |
| Warm Muted | `--color-diorama-muted` / `WarmMuted` | `#6B625B` | `#A39990` | Labels, timestamps, metadata (≥ 5.1:1 on `#FFFDFB`) |
| Hairline Border | `--color-diorama-border` / `WarmBorder` | `#E9E1D8` | `#332D28` | 1px card and input borders |
| Soft Divider | `--color-diorama-divider` / `WarmDivider` | `#F1EAE2` | `#27221E` | Table rows, internal hairlines |
| Mint Signal | `--color-diorama-mint` / `MintLive` | `#00C27C` | `#2EDB96` | Live GPS dot, safety score highlight, verified check |
| Mint Ink | `--color-diorama-mint-ink` / `MintInk` | `#007A4E` | `#5EEBB4` | Accessible green text on `#E8FAF2` / `#FFFDFB` (≥ 5.0:1) |
| Mint Soft | `--color-diorama-mint-soft` / `MintSoft` | `#E8FAF2` | `#132B22` | Safety metric tile, verified chain badge |
| Amber Warning | `--color-diorama-amber` / `AmberInk` | `#9A5B00` | `#F5B942` | Stale GPS, maintenance, caution |
| Amber Soft | `--color-diorama-amber-soft` / `AmberSoft` | `#FEF4E2` | `#2D2212` | Warning surfaces |
| Danger Crimson | `--color-diorama-danger` / `DangerInk` | `#B42318` | `#FF7A70` | Errors, integrity breach, harsh-brake alert |
| Danger Soft | `--color-diorama-danger-soft` / `DangerSoft` | `#FEECEB` | `#331817` | Error banners |

### Typography
- **UI Sans:** `Plus Jakarta Sans`, geometric humanism tuned for high-speed scanning (`-0.025em` display tracking, `text-wrap: balance` on headings).
- **Telemetry Mono:** `JetBrains Mono` with `font-variant-numeric: tabular-nums` (`tnum` on Android) for vehicle plates, trip codes, speeds (`64 km/h`), coordinates, distances, ETAs, and SHA-256 digests.
- **Type Scale (7 steps, floor 12px):** `12px` (metadata/labels), `14px` (body/table), `16px` (card titles), `18px` (section headers), `20px` (drawer titles), `24px` (page/card display), `36px` (login editorial hero). Never below `12px` on web or `11sp` on Android.

### Radius & Elevation
- **Radius tokens (4 steps):**
  - `--radius-control`: `10px` (inputs, table buttons, compact badges)
  - `--radius-tile`: `16px` (metric tiles, dock icon squircles, rows)
  - `--radius-card`: `24px` (floating diorama cards, garage cards, drawers)
  - `--radius-pill`: `9999px` (corridor ribbon, telemetry capsules, CTAs, status pills)
- **Elevation:** Warm ambient espresso shadow (`rgba(20, 18, 16, 0.08)` and `rgba(20, 18, 16, 0.14)` for floating overlays over the 3D map). Never raw gray/black shadows or colored neon glows.

### Motion
- Fast tactile micro-interactions: `160ms cubic-bezier(0.2, 0.8, 0.2, 1)` on explicit properties (`transform`, `opacity`, `background-color`, `border-color`).
- Reduced motion respected (`@media (prefers-reduced-motion: reduce)`).
- Android Hold-to-Complete: 1000ms linear radial arc sweep with progressive haptic pulses (`TextHandleMove` at 33% and 66%, `LongPress` on completion).

## 4. Platform Architecture

### Web Console (`web/`)
- **Full-Bleed 2D Command Map (Overview):** Crisp flat 2D MapLibre canvas (warm ceramic OpenFreeMap Positron vector styling with automatic OSM raster fallback and 2D SVG fallback) showing real Origin (A) & Destination (B) pins, real recorded GPS trails in Persimmon Coral, dashed destination bearing guides when coordinates exist, live vehicle markers, and PostGIS geofences — zero fabricated routes or hardcoded telemetry.
- **Always-Visible Geofences & Real Location Dispatch:** Dedicated `Geofences` pill in the top bar for instant access to PostGIS polygon management, plus OpenStreetMap Nominatim place search & saved-hub quick-picks in `CreateTripModal` so origins and destinations store real `latitude`/`longitude` coordinates.
- **Route Playback + Harsh-Brake Markers:** Flat 2D MapLibre trajectory with Persimmon Coral line, interactive harsh-brake deceleration markers plotted along the route and timeline scrubber, plus 2D SVG ceramic fallback when WebGL is unavailable.
- **Vehicles Garage Grid, Trips, Reports, Audit SHA-256, People, Profile, Login, Customer Tracking (`/track/:token`):** Unified Ceramic White + Warm Apricot + Espresso Ink surfaces, zero raw Tailwind gray/green defaults, full empty/loading/error/long-content states.

### Android Driver App (`android/`)
- **Lightweight 100% Native Driver Home (`DashboardScreen`):** Zero WebView / zero 3D map overhead on the driver home screen. Displays the Dynamic-Island Offline FIFO Capsule (pending Room actions + Auto Night-Cab toggle), compact real-time Driver Shift & GPS status strip, swipeable Cargo Diorama delivery card deck (`DriverWalletCardDeck`) with one-tap **Google Maps** navigation (`launchExternalNavigation`), `POD`, `Issue`, and 1-second haptic **Hold-to-Start / Hold-to-Complete** radial ring CTA.
- **On-Demand Lightweight 2D Map (`TripMapCard` + `flow_map.html`):** Inside Trip Detail, drivers get direct Google Maps navigation plus an opt-in flat 2D MapLibre route preview that only mounts when toggled and draws strictly real GPS points and origin/destination pins.
- **Auto Night-Cab Dark Mode:** Automatic daylight Ceramic Diorama vs. nocturnal Obsidian Espresso cab theme (`AUTO` based on system dark mode or 18:00–06:00 local time, overridable to `DAY` or `NIGHT`).

## 5. Decision Log & Audit Justifications
- **Backdrop translucency on floating map chrome:** Used sparingly (`backdrop-blur-md` on map-floating top/dock chrome only) per `craft-ui` rule allowing translucency strictly for chrome over moving map content, never on content cards.
- **Persimmon Coral (`#F94119`) vs Coral Ink (`#C72E0C`):** Pure `#F94119` is used for graphical fills (routes, progress bars, icon squircles, rings, dark-surface accents), while `#C72E0C` is used for text on `#FFFDFB` and `#FFF2E8` surfaces to guarantee ≥ 4.6:1 WCAG AA contrast.
- **Minimum 12px floor:** All micro-labels on web use `12px` (`text-xs`) with `+0.06em` uppercase tracking rather than sub-12px sizes, ensuring readability and zero `tiny-text` audit warnings.
- **WebGL fallback preserved:** `MapFallback2D` and `RoutePlaybackFallback2D` remain fully interactive in headless/no-WebGL environments, restyled to Ceramic White and Persimmon Coral.
