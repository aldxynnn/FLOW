# FLOW — Design Contract

## Product Brief
- **Product:** Offline-first fleet driver app (Android) and live dispatch console (Web) for small logistics operations.
- **Users:** Field truck drivers checking routes on a phone mount with intermittent signal, and office dispatchers monitoring active vehicles and proof of delivery on a desktop screen.
- **Primary job:** Start/complete a delivery trip reliably offline (Android) and verify live location, route history, and POD at a glance (Web).
- **Feel:** Calm, utilitarian, legible in daylight/cab glare. **Not:** flashy dark-mode crypto dashboard or generic purple SaaS template.
- **Reference anchors:** Logistics waybills, highway signage clarity, and aviation/marine status readouts.
- **Signature element:** High-contrast forest-green route & status signal (`#0B7A55`) paired with green-tinted paper neutrals (`#F4F7F5` canvas, `#112F25` ink) and an unmistakable amber offline-sync banner whenever local Room actions are queued.

## Core Tokens (`android/.../ui/Theme.kt` & `web/src/index.css`)
- **Canvas:** `#F4F7F5` (`FlowBackground`) — green-tinted paper neutral, never sterile `#FFFFFF` page wash.
- **Surface:** `#FFFFFF` (`FlowSurface`), hairline border `#D9E3DE` (`Border`, `1.dp`), subtle fill `#EEF2EF`.
- **Primary ink:** `#112F25` (`FlowInk`), secondary `#2B4B40`, muted `#66756E` (≥ 4.5:1 on white).
- **Accent:** `#0B7A55` (`FlowGreen`), dark `#07583E`, soft pill fill `#E3F2EC` (`SoftGreen`).
- **Semantic status:** Live/Success `#0B7A55`, Queued/Warning `#9A6700` on `#FFF4DB`, Error/Cancelled `#B42318` on `#FEEFEB`, Info `#026AA2` on `#E6F4FA`.
- **Typography:** Material 3 / system sans tuned for legibility, tight tracking on display headers (`-0.2` to `-0.7sp`), uppercase tracked micro-labels (`10–11sp`, `+0.8–1.2sp`), `tnum` tabular numerals on distances, coordinates, and safety scores.

## Design Rules
1. **Role-accurate copy:** Driver screens speak directly to the driver ("Assigned trips", never dispatcher labels like "Trip planning" or redundant "Driver: demo_driver" columns).
2. **Real operational values:** Completed/cancelled trips display `"Delivered"` / `"Cancelled"` or `"—"` rather than `"0 min"`. Never show unfiltered GPS teleport distances.
3. **One language per surface:** All UI copy, empty states, error banners, and map fallback notices are in plain English without internal library jargon ("Offline sync queue", not "Offline Room Queue").
4. **All states covered:** Every list and detail view handles loading, filtered empty, first-run empty, offline-queued, and error states with clear next actions.
5. **No decorative slop:** No purple gradients, no gradient text, no glassmorphism cards, no emoji icons, no hype copy.
