# TrailOS Preview 0.9.0 — Refinement
For the Hamilton Android 13 head unit in the 2016 Toyota 4Runner. Install directly over v0.8.0 (same preview package com.trailos.dashboard.preview, versionCode 16, same signing certificate). Do not uninstall. No app-data schema migration or firmware changes.

## Changes
- Responsive Road-mode artwork can now grow to 240 dp (previously 132 dp), Music-mode artwork to 340 dp (previously 240 dp), with reserved space for track information. Title and artist typography are larger, and artwork is hidden if it would crowd the title. Existing artwork/GPS-widget settings retained.
- Terrain, Heritage and Focus have coordinated day/night basemap palettes. Online MapLibre uses the existing OpenFreeMap Liberty/Dark styles and selectively recolors recognized background, park, water and building fill layers; road and label styling, sources, attribution, filters and routing are preserved. Unknown provider layer IDs are skipped. Local Shortbread vector map palettes are applied directly. Settings > Appearance & Layout > Match map to skin (Off restores provider/default map colors). Existing independent Day/Night settings remain.
- Moving marker: an original high-contrast arrow appears only with fresh accurate measured GPS course, speed at least 2 m/s, speed error at most 2 m/s, bearing error at most 30 degrees. Bearing smoothing crosses north by the shortest arc, and duplicate/older fixes are not applied. A stationary, unreliable or stale fix uses a dot. MapLibre vector only, heading-up and north-up; the raster fallback remains unchanged. Position interpolation and raw route/recording fixes unchanged.
- Consistent Navigate / Apps / Settings icons in dock; quick app keeps its original application icon. Larger adaptive turn card, turn distance, ETA metrics, and explicit offline existing-route indicator. Existing layout presets retained.
- Offline maps: custom display labels (no file renames), imported usage and available storage, declared coverage relative to fresh GPS, a confirmed shortcut to select a region covering current GPS, cancellable copying. Keep current covering selection; otherwise suggest the smallest declared bounding box. Missing or invalid bounds never imply coverage. This is a metadata-only check: it cannot confirm every tile or zoom. Existing regions/imports are retained and can always be selected manually. Removing a map deletes only its imported private copy. Map actions are intended while parked.
- OBD2 integration deferred; no new ECU queries or vehicle-control changes. Existing Bluetooth diagnostic screens retained.

## Offline routing evaluation
Shortbread is a general-purpose vector tile schema, not a complete routing graph. Valhalla's routing graph construction uses additional source road and restriction data. See https://shortbread-tiles.org/ and https://valhalla.github.io/valhalla/contributing/data/data-sources/. Offline routing would need its own compatible regional routing graph, offline geocoder (for offline destination search), Android integration, storage/performance testing, and route correctness tests. Do not calculate routes from visual road tiles. Current foreground guidance can retain the already calculated route in memory if the network drops, but new searches and routes/reroutes require online OpenRouteService. No offline routing engine, live traffic, new topographic imagery or OBD gauges added.

## Head-unit acceptance checklist
While parked:
1. Update over 0.8.0. Check the Home launcher, saved favorite, navigation key, imported offline map, skin, layout and day/night preference.
2. Open Spotify, verify artwork, title, artist, progress and transport controls in Road and Music. Check art toggle. Try a long track title.
3. Try all three skins in day and night. Compare Match map to skin On/Off and verify online street labels, roads and map attribution remain legible. Check map test report (map palette, online area layers recolored, marker type).
4. Navigate > Offline maps > Saved maps: assign a display label, inspect storage and coverage, check Find a map covering my GPS position. A missing bounds field means coverage unknown; manual selection is still supported. Verify selected local map with hotspot off and Always use local map On. Verify cancel import using a copied file; do not delete the working map for testing.
5. Preview a known route and inspect the turn card at map-first, balanced and fullscreen widths.

On a familiar drive (have a passenger observe/operate screen):
6. Verify directional marker in heading-up and north-up, dot when stopped, smooth GPS, instructions, voice, remaining distance, ETA, adaptive zoom, rerouting and arrival.
7. With an already calculated route, test hotspot loss and reconnection. The existing route can be guided while offline if map/GPS available, but a missed turn cannot be recalculated without internet. Keep a backup navigation option.
8. Recheck Spotify pause/resume on a phone call, startup and sleep/wake.

## Build and limits
See BUILD-VERIFICATION.txt for the signed APK checksum and tests. Incremental build recompiles TrailOS-owned Java against Android 35, reuses the verified v0.8.0 third-party DEX/resources/native MapLibre libraries, and updates the manifest and project DEX. No independent clean Gradle build, physical head-unit test, live API request or emulator test performed. No source signing keys or API keys bundled. Online theme tuning is deliberately conservative, dependent on the provider's actual layer IDs; check all themes on device and disable matching if necessary. Existing map attribution and font license information are in the historical README files.
