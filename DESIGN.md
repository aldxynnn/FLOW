# FLOW — Design Contract

## 1. Product Brief
- **Product:** Offline-first native Android fleet driver app (Jetpack Compose) and real-time spatial web operations console (React + Tailwind + MapLibre 3D/2D) for freight dispatch and live delivery tracking.
- **Users:** Field truck drivers checking assigned deliveries on cab phone mounts with intermittent cellular coverage, and dispatchers/fleet managers tracking vehicles, warehouse geofences, proof of delivery, and cryptographic audit logs on desktop browsers.
- **Primary job:** Dispatch trips with real pinned A→B coordinates, explore active corridors on a 3D/2D live fleet map, and verify proof of delivery or SHA-256 audit integrity (Web); start/complete deliveries safely offline, hand off turn-by-turn routing to Google Maps, and submit POD photos or road issues (Android).
- **Three adjectives:** Spatial, architectural, dependable.
- **Two it must NOT feel like:** Generic SaaS KPI-card dashboard template, cluttered buzzword-heavy demo theater.
- **Unified Brand Mark:** Crisp vector FLOW truck-ribbon "F" emblem rendered in Persimmon Coral (`#F94119`) + Espresso Ink (`#141210`) on bright ceramic surfaces (`#FFFDFB`), and Persimmon Coral + Ceramic White (`#FFFDFB`) on dark Obsidian rails (`web/public/assets/flow_logo.svg`, `web/public/assets/flow_logo.png`, `android/app/src/main/res/drawable/ic_flow_logo_light.xml`, `ic_flow_logo_dark.xml`, bright Ceramic White `#FFFDFB` adaptive Android launcher icon and splash screen).

## 2. Visual Direction & Signature Elements
- **Direction (Architectural Spatial Command × Swiss Tactile Instrument — 90 / 8 / 2 Color Discipline):** Warm Ceramic Neutrals (`#F6F2EC` canvas, `#FFFDFB` surfaces, `#E7DFD5` hairlines — 90%), Obsidian Espresso (`#141210` primary rail anchor, display typography, and primary CTAs — 8%), and Persimmon Coral (`#F94119` / `#C72E0C` exclusively for brand emblem, active rail/route trail, live radar pulse, and active focus states — 2%). Semantic status colors (`mint`, `amber`, `danger`) are strictly limited to small badges, score bars, and error alerts.
- **Signature elements:**
  1. **Calm Modern Ceramic Sidebar + Spatial 3D/2D Fleet Command Stage (Web):** A calm `216px` Warm Ceramic sidebar with always-visible text labels (replacing the dark icon-only rail) paired with a dominant MapLibre live fleet map featuring real OpenFreeMap 3D architectural building extrusions with instant `2D | 3D` switching, smooth `flyTo` camera choreography, a `Ctrl+K` Command Palette, an editorial Swiss instrument status bar, a flat hairline-divided `360px` Mission Inspector (no dark header slabs or nested boxes) with transparent Haversine route progress breakdown (`? Formula`), light map marker pills, an interactive 3D isometric corridor diorama on the Login screen, and architectural vehicle blueprint cards in Vehicles.
  2. **Lightweight Calm Light-First Native Driver Deck + 1s Hold-to-Confirm (Android):** Opens in **Light Mode (`DAY`) by default** with a bright Ceramic White + Coral/Espresso app icon and splash screen; one clean editorial header (without stacked mini-KPI boxes or raw GPS coordinates), flat hairline-divided swipeable delivery cards (zero WebView on home screen and zero nested boxes), vertical A→B route timeline, one-tap Google Maps navigation, flat single-row Driving Safety card, optional `NIGHT` / `AUTO` (follows device theme) toggle, and a 1-second haptic radial hold-to-confirm button.

## 3. Design Tokens

### Color Palette (`web/src/index.css` & `android/.../ui/Theme.kt`)

| Role | Token (Web / Android) | Light | Dark (Android) | Contrast / Usage |
| --- | --- | --- | --- | --- |
| Warm Canvas | `--color-diorama-canvas` / `canvas` | `#F6F2EC` | `#110F0D` | Page backdrop, secondary wells |
| Ceramic Surface | `--color-diorama-surface` / `surface` | `#FFFDFB` | `#1C1916` | Cards, headers, drawers, bright launcher icon |
| Obsidian Rail | `--color-diorama-rail` / `capsuleBg` | `#141210` | `#24201C` | Web left navigation rail & dark inspector header |
| Rail Surface | `--color-diorama-rail-surface` | `#221E1B` | — | Active rail button & dark badge wells |
| Warm Apricot | `--color-diorama-apricot` / `apricot` | `#FEF1E6` | `#2E2019` | Active highlight chips, subtle accent surface |
| Apricot Deep | `--color-diorama-apricot-deep` / `apricotDeep` | `#F9DCC7` | `#432B1E` | Hairline border for apricot chips |
| Persimmon Coral | `--color-diorama-coral` / `coral` | `#F94119` | `#FF5A36` | Brand ribbons, GPS trail, radar ring, focus ring |
| Coral Ink | `--color-diorama-coral-ink` / `coralInk` | `#C72E0C` | `#FF8366` | Accessible coral text (≥ 4.6:1 WCAG AA) |
| Espresso Ink | `--color-diorama-ink` / `ink` | `#141210` | `#F7F2EC` | Primary headings, primary text |
| Espresso Soft | `--color-diorama-ink-soft` / `inkSoft` | `#463F3A` | `#CEC5BC` | Secondary body copy (≥ 8.5:1) |
| Warm Muted | `--color-diorama-muted` / `muted` | `#6B625B` | `#A39990` | Labels, timestamps, metadata (≥ 5.1:1) |
| Hairline Border | `--color-diorama-border` / `border` | `#E7DFD5` | `#332D28` | 1px card, input, and divider hairlines |
| Soft Divider | `--color-diorama-divider` / `divider` | `#F0E9E0` | `#27221E` | Table rows, internal hairlines |
| Primary CTA | `.diorama-dark-pill` / `primaryActionBg` | `#141210` | `#F7F2EC` | Guaranteed high-contrast primary actions |
| Mint Signal | `--color-diorama-mint` / `mint` | `#00B875` | `#2EDB96` | Active GPS, verified audit chain |
| Mint Ink | `--color-diorama-mint-ink` / `mintInk` | `#007248` | `#5EEBB4` | Accessible status badge text (≥ 5.0:1) |
| Mint Soft | `--color-diorama-mint-soft` / `mintSoft` | `#EAF8F1` | `#132B22` | Status pill surface only |
| Amber Warning | `--color-diorama-amber` / `amber` | `#9A5B00` | `#F5B942` | Stale GPS, maintenance, caution |
| Danger Crimson | `--color-diorama-danger` / `danger` | `#B42318` | `#FF7A70` | Errors, integrity breach, cancel actions |

### Typography
- **UI Sans:** `Plus Jakarta Sans` (`-0.025em` display tracking, balanced wraps, plain specific copy).
- **Monospace:** `JetBrains Mono` with `tabular-nums` (`tnum` on Android) for plates, trip codes, coordinates, distances, ETAs, and SHA-256 digests.

### Radius & Motion
- **Radius tokens (4 steps):** `10px` (controls), `14px` (tiles), `20px` (cards), `9999px` (pills).
- **Motion:** `150ms–220ms cubic-bezier(0.22, 1, 0.36, 1)` micro-interactions, GPU-only `transform`/`opacity` page enter, live vehicle radar ring, tactile hover lift (`@media (hover: hover)` only), and smooth MapLibre `flyTo`/`easeTo` 2D↔3D camera transitions — all respecting `prefers-reduced-motion`.

## 4. Decision Log & Audit Justifications
- **Architectural Obsidian Rail + 3D/2D Web Map Over Generic SaaS Dashboard:** Replaced the standard 224px white sidebar and 4-card KPI row with a slim 72px Obsidian navigation rail, editorial header + compact Swiss instrument ticker, interactive 3D isometric login diorama, and MapLibre 3D architectural building extrusions with a `2D | 3D` toggle — keeping Android 100% lightweight native Compose without WebView overhead.
- **Transparent Delivery Progress Calculation:** Exposed exact Haversine distance breakdown (`(A→B − GPS→B) ÷ A→B`) and an inline `? Formula` disclosure in both the Web Mission Inspector and Public Customer Tracking page so operators and customers always know whether progress comes from real pinned A→B coordinates or legacy fallback estimation.
- **Light-First Android Default & Bright Launcher Icon:** Switched Android default theme from time-forced dark (`NightCabMode.AUTO` after 18:00) to `NightCabMode.DAY` (with `AUTO` following system dark mode only), upgraded Admin screens and all dialogs to full `FlowThemeTokens.colors` Light/Dark parity, and changed `ic_launcher_background`, `ic_launcher_foreground`, `drawable-nodpi/flow_logo.png`, and `windowSplashScreenBackground` to bright Ceramic White (`#FFFDFB`) + Persimmon Coral & Espresso so the launcher icon and app launch stay crisp and bright.
- **Production Copy, Rail Tooltips, Active-Only Dashboards & 1-Tap Mobile Navigation:** Stripped all developer/tech-stack jargon from Login, Profile, Command Palette, Geofences, and Android dialogs; added non-clipping instant floating hover/focus tooltips to every Obsidian left-rail item; scoped both Web Overview and Android Driver Home strictly to active (`IN_PROGRESS`) and newly assigned (`ASSIGNED`) deliveries (showing a clear Fleet Standby / Ready card when all trips are completed, keeping history in Trips); added inline 2-step confirmation for destructive cancel/delete actions; cleared React Query cache on sign-out to prevent cross-account stale data; and fixed Android bottom navigation so tapping Home, Trips, or Account from Trip Detail navigates in a single tap.
- **Calm Modern De-clutter Pass (Web & Android):** Replaced the dark `72px` icon-only rail with a calm `216px` Warm Ceramic sidebar with always-visible menu labels, removed the redundant Corridor Ribbon above the Overview map, flattened the Mission Inspector and Fleet Standby cards onto clean hairline-divided ceramic surfaces (removing heavy dark header slabs and nested boxes), softened map marker capsules to light pills, and streamlined Android Driver Home into one airy editorial header + flat hairline-divided delivery and safety cards (removing redundant top sync capsules, mini-KPI tiles, raw GPS coordinate strings, and nested borders) while keeping all 3D/2D mapping, telemetry, and safety features intact.
- **Static Audit Scores:** Web `slop-audit.mjs`: **98/100** (0 errors, 0 warnings; `backdrop-blur` used only on sticky header/mobile nav/modal overlay chrome, never on cards). Android `slop-audit.mjs`: **100/100** (0 errors, 0 warnings).
