# FLOW — Design Contract

## 1. Product Brief
- **Product:** Offline-first native Android fleet driver app (Jetpack Compose) and real-time web operations console (React + Tailwind + MapLibre 2D) for freight dispatch and live delivery tracking.
- **Users:** Field truck drivers checking assigned deliveries on cab phone mounts with intermittent cellular coverage, and dispatchers/fleet managers tracking vehicles, warehouse geofences, proof of delivery, and audit logs on desktop browsers.
- **Primary job:** Dispatch trips with real pinned locations and monitor live fleet status in one glance (Web); start/complete deliveries safely offline, hand off turn-by-turn routing to Google Maps, and submit POD photos or road issues (Android).
- **Three adjectives:** Clear, tactile, dependable.
- **Two it must NOT feel like:** Generic dark-mode crypto/SaaS template, cluttered buzzword-heavy demo theater.
- **Brand mark:** Official FLOW truck-wave logo (`web/public/assets/flow_logo.png` and `android/app/src/main/res/drawable-nodpi/flow_logo.png`) — never replaced by a generic letter badge.

## 2. Visual Direction & Signature Elements
- **Direction:** Warm Ceramic Daylight (`#FFFDFB` cards over `#F7F3EE` warm canvas) paired with Persimmon Coral (`#F94119`) exclusively for active motion/routes/primary accents and Espresso Ink (`#141210`) for high-contrast primary actions, plus automatic light/dark switching on Android.
- **Signature elements:**
  1. **Active Route Strip & Crisp 2D Fleet Map (Web):** Clean flat 2D MapLibre map displaying real Origin (A) & Destination (B) pins, real recorded GPS trails, PostGIS geofences, and an always-visible top-bar `Geofences` trigger.
  2. **Lightweight Native Driver Card Deck + 1s Hold-to-Complete (Android):** Pure Jetpack Compose swipeable delivery cards (zero WebView on home screen), one-tap Google Maps navigation, and a 1-second haptic radial hold-to-confirm button to prevent accidental taps on bumpy roads.

## 3. Design Tokens

### Color Palette (`web/src/index.css` & `android/.../ui/Theme.kt`)

| Role | Token (Web / Android) | Light | Dark (Android) | Contrast / Usage |
| --- | --- | --- | --- | --- |
| Warm Canvas | `--color-diorama-canvas` / `DioramaCanvas` | `#F7F3EE` | `#110F0D` | Page backdrop, secondary wells |
| Ceramic Surface | `--color-diorama-surface` / `CeramicWhite` | `#FFFDFB` | `#1C1916` | Floating pills, cards, drawers, sheets |
| Warm Apricot | `--color-diorama-apricot` / `WarmApricot` | `#FFF2E8` | `#2E2019` | Plate badges, active metric tiles, peek card |
| Apricot Deep | `--color-diorama-apricot-deep` / `ApricotDeep` | `#FFE3D0` | `#3D281D` | Secondary stacked card / hover accent |
| Persimmon Coral | `--color-diorama-coral` / `PersimmonCoral` | `#F94119` | `#FF6240` | Active routes, active nav icon, progress bar, hold ring |
| Coral Ink | `--color-diorama-coral-ink` / `CoralInk` | `#C72E0C` | `#FF8366` | Coral text on `#FFFDFB`/`#FFF2E8` (≥ 4.6:1 WCAG AA) |
| Espresso Ink | `--color-diorama-ink` / `EspressoInk` | `#141210` | `#F7F2EC` | Primary headings, dark pills, primary buttons |
| Espresso Soft | `--color-diorama-ink-soft` / `EspressoSoft` | `#463F3A` | `#CEC5BC` | Secondary body copy (≥ 8.5:1) |
| Warm Muted | `--color-diorama-muted` / `WarmMuted` | `#6B625B` | `#A39990` | Labels, timestamps, metadata (≥ 5.1:1 on `#FFFDFB`) |
| Hairline Border | `--color-diorama-border` / `WarmBorder` | `#E9E1D8` | `#332D28` | 1px card and input borders |
| Soft Divider | `--color-diorama-divider` / `WarmDivider` | `#F1EAE2` | `#27221E` | Table rows, internal hairlines |
| Mint Signal | `--color-diorama-mint` / `MintLive` | `#00C27C` | `#2EDB96` | Verified badges, origin pin, live connection |
| Mint Ink | `--color-diorama-mint-ink` / `MintInk` | `#007A4E` | `#5EEBB4` | Accessible green text on `#E8FAF2` / `#FFFDFB` (≥ 5.0:1) |
| Mint Soft | `--color-diorama-mint-soft` / `MintSoft` | `#E8FAF2` | `#132B22` | Safety highlight, verified chain badge |
| Amber Warning | `--color-diorama-amber` / `AmberInk` | `#9A5B00` | `#F5B942` | Stale GPS, maintenance, caution |
| Amber Soft | `--color-diorama-amber-soft` / `AmberSoft` | `#FEF4E2` | `#2D2212` | Warning surfaces |
| Danger Crimson | `--color-diorama-danger` / `DangerInk` | `#B42318` | `#FF7A70` | Errors, integrity breach, harsh-brake alert |
| Danger Soft | `--color-diorama-danger-soft` / `DangerSoft` | `#FEECEB` | `#331817` | Error banners |

### Typography
- **UI Sans:** `Plus Jakarta Sans` (`-0.025em` display tracking, plain readable copy with zero buzzwords or fake status pills).
- **Monospace:** `JetBrains Mono` with `tabular-nums` (`tnum` on Android) for vehicle plates, trip codes, coordinates, distances, ETAs, and SHA-256 digests.
- **Type Scale (floor 12px web / 11sp Android):** `12px`, `14px`, `16px`, `18px`, `20px`, `24px`, `36px`.

### Radius & Elevation
- **Radius tokens (4 steps):** `--radius-control` (`10px`), `--radius-tile` (`16px`), `--radius-card` (`24px`), `--radius-pill` (`9999px`).
- **Elevation:** Warm ambient shadow (`rgba(20, 18, 16, 0.08)` / `0.14` for map overlays).

### Motion
- Fast micro-interactions: `160ms cubic-bezier(0.2, 0.8, 0.2, 1)` respecting `prefers-reduced-motion`.
- Android Hold-to-Complete: 1000ms radial arc sweep with progressive haptic pulses (`TextHandleMove` at 33% and 66%, `LongPress` on completion).

## 4. Platform Architecture

### Web Console (`web/`)
- **Crisp 2D Live Map (Overview):** Flat 2D MapLibre canvas (OpenFreeMap Positron vector tiles with automatic OSM raster fallback and 2D SVG fallback) showing real Origin (A) & Destination (B) pins, real recorded GPS trails, dashed bearing guides when destination coordinates exist, live vehicle markers, and PostGIS geofences.
- **Always-Visible Geofences & Real Location Dispatch:** Dedicated `Geofences` button in the top header bar and OpenStreetMap Nominatim search + saved-hub quick-picks in `CreateTripModal`.
- **Route Playback, Vehicles, Trips, Reports, Audit Log, People, Profile, Login, Customer Tracking (`/track/:token`):** Strictly real data (never hardcoded speeds, fabricated distances, or decorative status dots), full empty/loading/error states.

### Android Driver App (`android/`)
- **Lightweight 100% Native Driver Home (`DashboardScreen`):** Zero WebView on the driver home screen. Shows sync status pill (with appearance toggle), driver shift & GPS strip, swipeable trip cards with one-tap **Google Maps** navigation, `POD`, `Issue`, and 1-second haptic Hold-to-Start/Complete, plus driving safety & offline queue summary.
- **On-Demand 2D Map (`TripMapCard` + `flow_map.html`):** Inside Trip Detail, drivers get direct Google Maps navigation plus an opt-in flat 2D route map that only mounts when toggled and plots strictly real GPS points and origin/destination pins.

## 5. Decision Log & Audit Justifications
- **No fabricated UI data:** Removed decorative hardcoded route splines, fake `64 km/h` speed labels, estimated progress/distance formulas, and synthetic `96/100` defaults. Unset metrics display `—`.
- **Flat 2D maps instead of 3D extrusions:** Keeps Web fast on office laptops and removes heavy WebView 3D rendering from Android driver devices.
- **Backdrop translucency:** Used only on sticky headers and modal backdrops, never on content cards.
- **Persimmon Coral (`#F94119`) vs Coral Ink (`#C72E0C`):** `#F94119` for graphic fills; `#C72E0C` for text on light surfaces (≥ 4.6:1 WCAG AA).
