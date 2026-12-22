TrailOS

A custom Android automotive dashboard built for a 2016 Toyota 4Runner equipped with a Hamilton Motor Company Android head unit.

TrailOS brings navigation, media, driving information and native Android apps together in a cockpit-inspired interface without replacing the head unit firmware.

Features

•	Live MapLibre map with heading and GPS information
•	Online turn-by-turn navigation and voice guidance using OpenRouteService
•	Imported offline maps for supported regions
•	Spotify and compatible Android media session controls, album art and tap-to-open shortcut
•	Configurable dashboard themes and large navigation controls
•	Android home-screen launcher and app shortcuts
•	Trip recording and GPX export
•	Favorites, recent destinations and settings backup
•	Startup and connectivity diagnostics

Compatibility

Developed for a Hamilton Android 13 head unit (GT6-CAR / SM6125) with a 1280 × 640 display in a 2016 Toyota 4Runner. The app targets Android 13 and requires Android 9 or newer, but compatibility with other devices and Android versions has not been established.

This is an independent personal project, not an official Toyota, Hamilton Motor Company or Spotify product.

Project status

Version 1.0.0 is the current personal build. A broader public preview is planned after compatibility and release checks.

Online navigation requires an internet connection and your own OpenRouteService API key. Offline map display does not provide offline route calculation or rerouting. OBD-II connectivity, vehicle telemetry and true offline routing are planned, not implemented.

Configure and test the app while parked. Retain access to the factory launcher and normal navigation apps.

Development

The repository contains the Android Java source, MapLibre dependency configuration, assets, tests and historical release documentation.

The personal v1.0.0 APK was built and verified using the incremental packaging method described in the release notes. Reproducing that exact APK requires the verified v0.9.0 base APK, Android build tools, compile dependencies and the original private signing key. The signing key is not part of this repository.

The Gradle project is a source reference; a clean independent Gradle build has not yet been verified. See build verification for the checks performed on the original personal APK.

Roadmap

•	Public preview and compatibility testing
•	Reproducible standalone Android build
•	Further startup and connectivity improvements
•	OBD-II integration and vehicle telemetry
•	True offline route calculation

Third-party components

MapLibre Native, Noto Sans and OpenRouteService are separate projects and services with their own terms. Third-party notices supplied in the original source are retained. TrailOS does not distribute the routing API key or personal settings.

A license for the TrailOS project itself has not yet been selected.
