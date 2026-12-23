# TrailOS v0.7.1 — Online native navigation preview

**Install over TrailOS Preview v0.7.0, not the original v0.6 launcher.** Package com.trailos.dashboard.preview, version code 12, Android 9+ (target API 33), same preview certificate as 0.7.0. Settings, permissions, media access, saved trips and optional Home selection should be retained by Android's normal in-place update. Do not uninstall the existing preview or the original TrailOS/Hamilton launcher. If Android rejects the update, stop and report the error.

## New in 0.7.1
- Destination/address/POI search using the hosted HeiGIT Pelias geocoder. Results are explicitly selected by the user.
- Online driving-car directions through OpenRouteService; GeoJSON route line with preview zoom on the existing MapLibre map, route start/end, next maneuver, estimated distance, travel time and ETA.
- Location quality gate (fresh <=10 s, accuracy <=25 m, not network/passive). Route progress is estimated by projecting onto a limited portion of the geometry around prior progress. This helps avoid jumps at crossing roads but is **not** production-quality map matching or lane guidance.
- Automatic reroute, after at least 3 distinct off-route fixes spanning 5 s, with distance threshold max(45 m, 2.5 x location uncertainty). Reroutes require internet, a valid fix and visible vector map. 45 s cooldown between requests; no automatic loop after a failure. Retry button when appropriate.
- Optional Android TTS voice instructions (off by default), requesting transient may-duck audio focus for individual announcements and releasing it after completion. Speaks only while visible, focused and Android audio mode normal; stops on focus/screen loss. OEM call/media/focus behavior must be tested.
- Route is held in memory only. Guidance pauses for stale/inaccurate position, hidden map, loss of app/window focus, screen off or raster fallback. If internet is lost, an existing route can continue with a usable local map/fix, but search/rerouting require internet and no map coverage is guaranteed. No background guidance, offline route calculation, live traffic, speed-limit data, lane guidance, or region downloads.
- Original Road/Trail/Music dashboard, Spotify controls, trip recording/GPX, live map, day/night, default Home option, Bluetooth and CAN diagnostics are retained. Navigation is the ordinary road driving profile even in Trail mode; it does not certify off-road access.

## First-time setup
1. Install the preview APK over v0.7.0 and launch **TrailOS Preview**. Keep the original TrailOS v0.6 and Hamilton controls available.
2. With the vehicle parked, connect the radio to the iPhone hotspot and check the vector map, precise GPS, Spotify and Home behavior.
3. Create/sign in to a personal HeiGIT account at https://account.heigit.org/ and obtain an API key with access to OpenRouteService directions and Pelias geocoding. Do not send the key to chat or place it in source code.
4. Settings > Navigation > Routing key: Set up. Paste the key into the masked field and save. The key is held in app-private preferences (not encrypted separately; no backup); remove it using the same settings dialog. No key is included with the APK.
5. Road mode > Navigate. Enter a destination while parked, tap Search, select one of the results, and review the route preview. Tap Start for guidance or Clear to discard.
6. Optional: Settings > Navigation > Voice directions to enable Android TTS. Check that the installed English voice works; verify guidance does not defeat incoming calls or Spotify handling.
7. Validate a short familiar trip with a passenger operating the radio, and keep a trusted navigation system available. Inspect navigation pane, next-turn distance, route line, remaining distance/time, ETA, wrong-turn reroute, poor GPS pause, loss of hotspot and End control. Do not rely solely on this experimental preview.
8. Park and send Settings > Navigation > Navigation test > Copy report, plus Settings > System & Diagnostics > Map test. Reports contain counts and configuration state only, not credentials, coordinates, addresses or route geometry.

## Privacy, network, attribution
OpenRouteService hosted service is operated by HeiGIT. The new URL is https://api.heigit.org (old api.openrouteservice.org was removed in November 2026). Requests use HTTPS with the saved key in the Authorization header. A search sends the query and approximate bias position; directions/reroutes send the current origin and chosen destination. Search requests only occur from explicit search, routing from explicit selection or qualifying automatic reroute. No account credentials, key, or API response contents in diagnostics. Provider terms and quotas apply. Route data attribution: © openrouteservice by HeiGIT / © OpenStreetMap contributors. MapLibre map retains OpenFreeMap, OpenMapTiles and OpenStreetMap attribution.
- https://ask.openrouteservice.org/t/deprecating-api-openrouteservice-org-in-favour-of-api-heigit-org/7912
- https://ask.openrouteservice.org/t/url-api-openrouteservice-org-removed/8189
- https://giscience.github.io/openrouteservice/api-reference/endpoints/directions/requests-and-return-types
- https://account.heigit.org/
- https://www.openstreetmap.org/copyright

## Build
Normal Gradle project: Android SDK 35, build-tools 34.0.0, JDK 17 or 21, Gradle 8.10.2, AGP 8.7.3, MapLibre Native 11.8.0; ./build.sh. Use the **original v0.7.0 preview signing key**. Never publish a different-signed APK with instructions to uninstall. No signing key is stored in the source archive. 
This delivery uses an incremental build because Gradle plugin resolution was unavailable in the executor. All TrailOS-owned Java was recompiled via ECJ 3.38 and dexed with the SDK D8 compiler. The byte-identical tested v0.7.0 dependency DEXes, native libraries, resources, and assets were retained. AAPT2 links the new manifest with the original app resource ID; APK is re-aligned and signed using the matching preview signer. See build-incremental.sh and BUILD-VERIFICATION.txt. The script requires the exact original v0.7.0 Preview APK and existing key, SDK, ECJ, compile jars for MapLibre Android SDK 11.8.0 (classes.jar), android-sdk-geojson 6.0.1, maplibre-android-gestures 0.0.3 (classes.jar), and kotlin-stdlib 2.0.20. Obtain the jars from the corresponding published Maven artifacts. The standard Gradle source remains included; a full clean Gradle build was not verified here.

## Tests and limitations
Tested synthetic route geometry/progress, maneuver/remaining distance/time, malformed route parsing, arrival/off-route and looping geometry. APK installation, real API requests, voice, vehicle drive, and Android runtime UI have not been tested on the Hamilton. Actual arrival, road access, route instructions and ETA are estimates. Keep original navigation available. Offline download is planned for v0.7.2, skins for v0.8.
