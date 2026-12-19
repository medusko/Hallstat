# Changelog

## [1.0.0-beta.1] - 2026-12-19

### Added
- Initial Android (Jetpack Compose) beta app (`com.medusko.hallstat`) locked to `sensorLandscape` with `FLAG_KEEP_SCREEN_ON` and immersive hallway kiosk bars.
- Three-pillar Medusko layout styled in Dark Obsidian (`#101216`) and Warm Linen (`#F6F1E8`) with Cobalt Blue (`#2E6BD9` / `#60A5FA`) accents.
- Left pillar with 5 live location cards (Current Location plus 4 customizable slots) using Open-Meteo city geocoding and configurable idle auto-return countdown.
- Center pillar with hero weather readout, metrics strip, horizontally scrolling rest-of-day hourly forecast, and multi-day forecast bars via Open-Meteo and optional NOAA/NWS enrichment.
- Right pillar for Tesla Powerwall telemetry supporting Live Demo Simulation, Direct Local Gateway HTTPS (Powerwall 2 / Powerwall+), and `pypowerwall` / Companion Proxy (Powerwall 3 & Web).
- Standalone zero-dependency web app in `docs/` (`index.html`, `styles.css`, `app.js`, `manifest.json`).
- Zero-dependency Python companion server in `server/hallstat_server.py` to serve `docs/` and proxy local Powerwall Gateway HTTPS endpoints without browser CORS or self-signed TLS blocks.
- Hardware-backed `EncryptedSharedPreferences` credential storage and unit test suite (`HallstatParsingTest.kt`).
