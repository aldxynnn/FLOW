# FLOW — Design Contract

## 1. Product Brief
- **Product:** Offline-first native Android fleet driver app (Jetpack Compose) and real-time web operations console (React + Tailwind + MapLibre 2D) for freight dispatch and live delivery tracking.
- **Users:** Field truck drivers checking assigned deliveries on cab phone mounts with intermittent cellular coverage, and dispatchers/fleet managers tracking vehicles, warehouse geofences, proof of delivery, and audit logs on desktop browsers.
- **Primary job:** Dispatch trips with real pinned locations and monitor live fleet status in one glance (Web); start/complete deliveries safely offline, hand off turn-by-turn routing to Google Maps, and submit POD photos or road issues (Android).
- **Three adjectives:** Clear, tactile, dependable.
- **Two it must NOT feel like:** Generic dark-mode crypto/SaaS template, cluttered buzzword-heavy demo theater.
- **Unified Brand Mark:** Crisp vector FLOW truck-ribbon "F" emblem rendered in Persimmon Coral (`#F94119`) + Espresso Ink (`#141210`) on light ceramic surfaces and Bright Coral (`#FF5A36`) + Ceramic White (`#FFFDFB`) on dark surfaces (`web/public/assets/flow_logo.svg`, `web/public/assets/flow_logo.png`, `android/app/src/main/res/drawable/ic_flow_logo_light.xml`, `ic_flow_logo_dark.xml`, and adaptive Espresso launcher icon).

## 2. Visual Direction & Signature Elements
- **Direction (90 / 8 / 2 Color Discipline):** Warm Ceramic Neutrals (`#F6F2EC` canvas, `#FFFDFB` surfaces, `#E7DFD5` hairlines — 90%), Espresso Ink (`#141210` primary typography and primary CTAs — 8%), and Persimmon Coral (`#F94119` / `#C72E0C` exclusively for the brand emblem, active route trail, and active focus states — 2%). Semantic status colors (`mint`, `amber`, `danger`) are reserved strictly for small status badges and error states—never large pastel metric tiles.
- **Signature elements:**
  1. **Zero-Overlap Split Operations Stage (Web):** Structured left workspace sidebar (`224px` desktop, `68px` tablet rail, bottom tab bar mobile), slim `56px` sticky header with always-visible `Geofences` & `Dispatch` controls, normal-flow active route strip above the map, and a side-by-side 2D MapLibre fleet map + docked delivery inspector panel.
  2. **Lightweight Native Driver Card Deck + 1s Hold-to-Confirm (Android):** Pure Jetpack Compose swipeable delivery cards (zero WebView on home screen, zero overlapping illustrations), vertical A→B route timeline, one-tap Google Maps navigation, full light & dark mode parity across every screen, and a 1-second haptic radial hold-to-confirm button.

## 3. Design Tokens

### Color Palette (`web/src/index.css` & `android/.../ui/Theme.kt`)

| Role | Token (Web / Android) | Light | Dark (Android) | Contrast / Usage |
| --- | --- | --- | --- | --- |
| Warm Canvas | `--color-diorama-canvas` / `canvas` | `#F6F2EC` | `#110F0D` | Page backdrop, secondary wells |
| Ceramic Surface | `--color-diorama-surface` / `surface` | `#FFFDFB` | `#1C1916` | Cards, sidebars, headers, drawers |
| Warm Apricot | `--color-diorama-apricot` / `apricot` | `#FEF1E6` | `#2E2019` | Active nav surface, subtle accent chip |
| Apricot Deep | `--color-diorama-apricot-deep` / `apricotDeep` | `#F9DCC7` | `#432B1E` | Hairline border for apricot chips |
| Persimmon Coral | `--color-diorama-coral` / `coral` | `#F94119` | `#FF5A36` | Brand ribbons, GPS trail, active focus ring |
| Coral Ink | `--color-diorama-coral-ink` / `coralInk` | `#C72E0C` | `#FF8366` | Accessible coral text (≥ 4.6:1 WCAG AA) |
| Espresso Ink | `--color-diorama-ink` / `ink` | `#141210` | `#F7F2EC` | Primary headings, primary text |
| Espresso Soft | `--color-diorama-ink-soft` / `inkSoft` | `#463F3A` | `#CEC5BC` | Secondary body copy (≥ 8.5:1) |
| Warm Muted | `--color-diorama-muted` / `muted` | `#6B625B` | `#A39990` | Labels, timestamps, metadata (≥ 5.1:1) |
| Hairline Border | `--color-diorama-border` / `border` | `#E7DFD5` | `#332D28` | 1px card, sidebar, and input borders |
| Soft Divider | `--color-diorama-divider` / `divider` | `#F0E9E0` | `#27221E` | Table rows, internal hairlines |
| Primary CTA | `.diorama-dark-pill` / `primaryActionBg` | `#141210` | `#F7F2EC` | Guaranteed high-contrast primary actions |
| Mint Signal | `--color-diorama-mint` / `mint` | `#00B875` | `#2EDB96` | Active GPS, verified audit chain |
| Mint Ink | `--color-diorama-mint-ink` / `mintInk` | `#007248` | `#5EEBB4` | Accessible status badge text (≥ 5.0:1) |
| Mint Soft | `--color-diorama-mint-soft` / `mintSoft` | `#EAF8F1` | `#132B22` | Status pill surface only |
| Amber Warning | `--color-diorama-amber` / `amber` | `#9A5B00` | `#F5B942` | Stale GPS, maintenance, caution |
| Danger Crimson | `--color-diorama-danger` / `danger` | `#B42318` | `#FF7A70` | Errors, integrity breach, cancel actions |

### Typography
- **UI Sans:** `Plus Jakarta Sans` (`-0.025em` display tracking, plain readable copy, zero buzzwords).
- **Monospace:** `JetBrains Mono` with `tabular-nums` (`tnum` on Android) for plates, trip codes, coordinates, distances, ETAs, and SHA-256 digests.

### Radius & Motion
- **Radius tokens (4 steps):** `10px` (controls), `14px` (tiles), `20px` (cards), `9999px` (pills).
- **Motion:** `160ms cubic-bezier(0.2, 0.8, 0.2, 1)` micro-interactions + subtle `200ms` page entry transition, honoring `prefers-reduced-motion`.

## 4. Decision Log & Audit Justifications
- **Unified Vector Brand Mark:** Replaced the legacy forest-green raster logo with a sharp vector FLOW truck-ribbon emblem in Persimmon Coral & Espresso Ink (plus adaptive dark-mode & Espresso Android launcher icon) so Web and Android share one cohesive brand identity.
- **Structured Console Layout Over Floating Pill Soup:** Moved from floating fixed header/map overlays (which collided at 1024px–1366px and mobile 390px) to a structured sidebar + sticky header + normal-flow route bar + docked side-by-side map & inspector layout.
- **Full Light & Dark Parity on Android:** Migrated `TripListScreen`, `TripListComponents`, `TripDetailScreen`, `TripPodSection`, `TripIssuesSection`, and `DashboardComponents` to `FlowThemeTokens.colors`, added reactive `WindowInsetsControllerCompat` status/navigation bar icon contrast, and introduced high-contrast `primaryActionBg`/`primaryActionInk` tokens.
- **Sanitized Network Errors:** Mapped raw OkHttp/JVM exceptions (`UnknownHostException`, `SocketTimeoutException`) in Android `TripRepository` to plain human messages so internal hostnames are never shown to drivers.
