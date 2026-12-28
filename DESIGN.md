# FLOW — Design Contract

## Product Brief
- **Product:** Offline-first fleet driver app (Android) and live dispatch console (Web) for small logistics operations.
- **Users:** Field truck drivers checking routes on a phone mount with intermittent signal, and office dispatchers monitoring active vehicles and proof of delivery on a desktop screen.
- **Primary job:** Start/complete a delivery trip reliably offline (Android) and verify live location, route history, and POD at a glance (Web).
- **Feel:** Calm, utilitarian, legible in daylight/cab glare. **Not:** flashy dark-mode crypto dashboard or generic purple SaaS template.
- **Reference anchors:** Logistics waybills, highway signage clarity, and aviation/marine status readouts.
- The folded orange parcel doubles as the letter F. The same mark appears on the truck, the waybill, the web console, and the Android launcher. Amber identifies queued work and blue identifies live GPS signals. Use a check and explicit label for completed work.

## Web tour and driver identity
- Follow one shipment from dispatch to handoff in five chapters. The truck, container, loading equipment and parcel share the same scale and lighting. Vehicle B 9204 FLW and waybill FLW-2404 connect the tour to the sample fleet.
- Match the cab’s diagonal stripes to section labels. Use a circle for the origin, a square for the destination and a fine line between them. Keep the direction explicit even when names wrap.
- Start in daylight. The theme control sets both the truck lighting and the web interface. Remember this preference through sign-in, customer links, refreshes and new tabs. Keep printed waybills on white paper. Center desktop navigation between equal side columns.
- Load the first still before the 3D scene. Keep the chapter controls, tracking and sign-in available with reduced motion or without WebGL2.
- Use Plus Jakarta Sans on the web and JetBrains Mono for vehicle identifiers and route labels. Keep the upright wordmark next to the parcel.
- Use the orange folded parcel on a white launcher and splash background. On Android, keep the truck image compact. Prioritize trip controls, sync notices and GPS status.
- Keep sample trips under `/demo` and distinguish them from authenticated fleet data.

## Dispatch and driver workspace
- Keep a single row of destinations on desktop and move it to the bottom on phones. Use an orange rule and a text label for the selected destination.
- The waybill pairs the vehicle plate and status with the same truck as the web tour. Keep the origin and destination above the perforation and the trip code below it. The driver’s open or start action stays in reach.
- Counts in the manifest reflect the search before applying the selected status. The report summary uses only the filtered rows. Exclude missing, reversed or invalid timestamps from average travel time.
- Keep GPS tracking status separate from the last known location. Preserve access to delivery proof and issues without scrolling past the map.
- Print only the selected waybill. Omit GPS, tracking links and account details. Mark samples and cancelled trips explicitly.

## Core tokens
- Use `#F4F4F1` on Android and `#F5F5F3` on the web as the paper background. Use `#FFFFFF` for raised surfaces, `#F0F0ED` for subtle fills and `#DFE0DD` for borders.
- Use `#191A1D` on Android and `#1B1C1E` on the web for primary text. Use `#42454B` for secondary text and `#606268` for muted labels.
- Pair container orange `#FF5618` with graphite `#191B1E`. On dark Android surfaces use `#FF753F` for the accent.
- Use burnt orange `#B73904` on `#FFE9DD` for active trips, graphite for primary controls, blue `#026AA2` for live GPS, amber `#9A6700` on `#FFF4DB` for queued actions, red `#B42318` on `#FEEFEB` for errors and blue `#026AA2` on `#E6F4FA` for information.
- Use Material 3 typography on Android with tabular numerals for distances and coordinates.

## Design Rules
1. **Role-accurate copy:** Driver screens speak directly to the driver ("Assigned trips", never dispatcher labels like "Trip planning" or redundant "Driver: demo_driver" columns).
2. **Real operational values:** Completed/cancelled trips display `"Delivered"` / `"Cancelled"` or `"—"` rather than `"0 min"`. Never show unfiltered GPS teleport distances.
3. **One language per surface:** All UI copy, empty states, error banners, and map fallback notices are in plain English without internal library jargon ("Offline sync queue", not "Offline Room Queue").
4. **All states covered:** Every list and detail view handles loading, filtered empty, first-run empty, offline-queued, and error states with clear next actions.
5. **No decorative slop:** No purple gradients, no gradient text, no glassmorphism cards, no emoji icons, no hype copy.
