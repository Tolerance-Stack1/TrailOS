# TrailOS v0.7.1.1 — Navigation polish preview

Install in place over **TrailOS Preview v0.7.1** (package com.trailos.dashboard.preview; version code 13; existing preview signing certificate; Android 9+). Android should retain your saved routing API key, preferences, GPS permissions, media access, optional Home choice, and local trip files. Do not uninstall TrailOS or Hamilton's original launcher if an update is rejected.

## Changes
- Larger, original maneuver glyphs matched to the OpenRouteService maneuver type, with a prominent distance-to-turn and instruction. Roundabout/U-turn glyphs are schematic; the provider's instruction remains authoritative.
- Separate high-contrast remaining distance, estimated travel time, and ETA values, visible during route preview and accepted navigation fixes. When guidance pauses or the vehicle is off route, stale turn information/ETA is replaced by an explicit status.
- Amber finish-flag pin at the navigable endpoint of the route, rather than an unverified property entrance; retained through style reloads and reroutes. Route clear removes it. A marker failure does not break the existing route line.
- Starting navigation immediately zooms to a road-level view (if adaptive zoom is enabled). Subsequent changes are based on accepted route progress, proximity to the next turn and fresh speed with speed-accuracy <=2 m/s. Conservative fallback when speed is unavailable. Zoom target is bounded to 15.25–17.85, with a 4 s minimum interval and 0.49 zoom-level hysteresis; large transitions use a longer animation.
- Adaptive zoom only applies while following a fresh, active route. Pan/pinch overrides following; +/− overrides just the zoom. Observed map gestures and manual buttons suspend adaptive changes until Recenter. Recenter restores following and adaptive zoom if enabled. Reroutes do not override a manual camera choice. Settings > Navigation > Adaptive navigation zoom disables/re-enables it; default on.
- Navigation test reports adaptive enabled/applying/manual state, target zoom and whether the destination feature was loaded (not proof of pixel rendering).
- Existing routing endpoints, key storage, route parser/progress logic, voice guidance, trip recording, Spotify and launcher behavior retained. No new permissions required. Offline region downloading and offline routing remain unimplemented.

## Testing on the Hamilton
Parked, install update and open TrailOS Preview. Confirm v0.7.1.1 appears and routing key is Configured. Search for a destination, inspect full-route preview/pin, tap Start and verify road-level zoom, next maneuver arrow/text and the three trip readouts. Toggle day/night and make sure route and pin persist. Try the +/− buttons, pan/pinch and Recenter; confirm adaptive zoom doesn't override the manual camera. Test the Adaptive navigation zoom setting off/on.

On a familiar test drive with a passenger operating the screen, check smooth maneuver changes and zoom out at faster speeds / zoom in when approaching a turn. Check rerouting, loss of GPS, hotspot outage, End, incoming calls and voice guidance if enabled; keep a trusted navigation option available. Once parked, send Settings > Navigation > Navigation test > Copy report. Do not use experimental navigation as the sole source of driving decisions.

## Build and limitations
The source is a normal Gradle project with MapLibre Native 11.8.0. The delivered package was compiled using the reproducible incremental build helper (ECJ/D8 + AAPT2, with byte-identical third-party dex, resources/assets/libraries from the verified v0.7.1 preview APK). Requires the original preview signing key and Java/SDK jars listed in README-v0.7.1-reference.md. The original v0.7.1 APK digest is checked by build-incremental.sh; do not regenerate the signing key. A complete Gradle build was not performed in this environment. Automated tests exercise synthetic routing/progress and adaptive camera policy; physical Hamilton UI, icons, actual drive and audio behavior still require field validation. See BUILD-VERIFICATION.txt. The API key is not present in the source package or reports.

Maneuver mapping: https://giscience.github.io/openrouteservice/api-reference/endpoints/directions/instruction-types
All original routing setup, limitations, privacy and attribution details are in README-v0.7.1-reference.md.
