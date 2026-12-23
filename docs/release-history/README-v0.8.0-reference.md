# TrailOS Preview 0.8.0 — Personalization
For the tested Hamilton Android 13 head unit in the 2016 Toyota 4Runner. Update the existing TrailOS Preview package (com.trailos.dashboard.preview, versionCode 15) **without uninstalling**. Same signer as 0.7.2. The original 0.6 app remains separate.

## What's new
- Map-first Road dashboard: nominal 78% of the main content width for native navigation on sufficiently wide displays, with responsive panel sizing. Compact Now Playing panel, floating turn instructions with distance, ETA and route actions, dedicated recenter/zoom/expand map buttons.
- Road layout options: Map first, Balanced, Full map; manually expand/restore the map, and optionally expand automatically when guidance begins. Music mode retains the larger player; Trail mode retains GPS telemetry, trip recording, waypoints and GPX.
- Settings > Appearance & Layout: Terrain (forest/sand, default), Focus (slate/ice blue), Heritage (charcoal/copper). Choose a preset accent or enter a high-contrast custom RGB hex color. Dashboard and route accents are themed; day/night basemap remains independent (Settings > Startup & Display). Skins do not add new imagery or map detail.
- Toggle Road album artwork and GPS metrics and choose one quick app. The lower dock now offers native Navigate, a configurable quick app (Phone by default), Apps and Settings. Google Maps and Waze remain accessible separately via Apps when installed, not the quick dock.
- Settings are local and persisted; selected theme appears when TrailOS starts. Change skin/accent only when parked and without an active route or trip recording, because these changes recreate the activity. Existing startup-mode and optional Home launcher controls remain. No changes to OEM boot graphics, firmware or root.
- Existing 0.7.2 GPS smoothing, navigation, voice, favorites/recent destinations, offline map storage/import, Spotify integration and diagnostics retained. Offline map rendering is distinct from offline routing: searches and new routes/reroutes require internet.
- Map test report now includes theme, layout, expanded state and map viewport size.

## Suggested head-unit test
1. Park and install over 0.7.2. Check the default home launcher, native GPS fix, existing favorites and navigation key; confirm your existing offline map remains available.
2. Road: check map size, recenter, zoom, manual expand/restore. Inspect all three skins and layouts, custom accent, album artwork toggle and quick app. Verify Google Maps is in Apps, not the dock. Restart to check appearance persistence.
3. Verify Music and Trail layouts, Spotify controls and trip controls. Test day/night under display settings. Test the saved offline map with hotspot off.
4. While parked, search and preview a known route. Begin navigation on a familiar drive (use a passenger for operating/observing the screen); verify instructions, rerouting, ETA, audio, camera, smooth GPS, expand/restore, arrival and recovery. Check adaptive zoom and retained favorites.
5. Send a parked screenshot and Settings > System & Diagnostics > Map test if any layout or map issues arise.

## Verification and constraints
See BUILD-VERIFICATION.txt. This incremental build recompiled TrailOS Java and preserved all previous third-party APK resources, MapLibre native binaries, and glyph assets. Only project DEX and AndroidManifest.xml payloads changed. Signature and ZIP integrity checked. No independent clean Gradle build, Android emulator or physical head-unit UI test performed. Layouts and widgets are configurable presets, not freeform drag-and-drop. No OBD gauge implementation or offline routing engine change. No signing keys or API keys included. Historical README files provide source and data attribution details.
