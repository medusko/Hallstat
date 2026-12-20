# Changelog

## [1.0.0-beta.2] - 2026-12-19

### Added
- Dynamic Portrait and Landscape orientation layouts with a Flip Screen button next to the unit and refresh controls.
- Drag-and-drop city reordering on both the main Locations pillar and Settings Locations tab (plus Up/Down arrows in Settings).
- Unified configurable auto-refresh interval (`1 min`, `5 min`, `15 min`, `1 hour`) refreshing weather, Powerwall, and Wall Connector data together.
- Sunrise metric placed before Feels Like, with individual on/off toggles for Sunrise, Feels Like, Wind, Humidity, UV Index, and Sunset.
- Local LAN auto-discovery scanner (`TeslaLanScanner.kt` and `/api/powerwall/discover`) detecting Tesla Energy Products TLS gateways (port 443) and Tesla Gen 3 Wall Connectors (port 80).
- Tesla Gen 3 Wall Connector EV charging status widget (`CAR`) paired with a matching-size `SELF` (Self-Powered) widget, with a toggle to hide the charger tile if unused.
- Pre-seeded default LAN addresses (`192.168.0.55` for Powerwall, `192.168.0.42` for Wall Connector) with zero passwords stored in git.
- Expanded Information dialog with Live Web App, Source Code, Changelog, Releases, Issue Tracker, Privacy Policy, and Sponsor links.
- Privacy toggle to enable or disable IP geolocation fallback when GPS is unavailable.
- GitHub documentation and templates: `PRIVACY.md`, `SECURITY.md`, and `.github/ISSUE_TEMPLATE/`.

### Changed
- Enlarged top-bar clock face and date readout.
- Styled `Edit` and `Setup` header buttons with lighter high-contrast pill backgrounds.
- Balanced Left and Right landscape columns symmetrically (`26%` / `48%` / `26%`).
- Made the entire Center Weather pillar vertically scrollable so all 7 forecast days are accessible without crowding.
- Enlarged font sizes across the weather metrics strip and replaced empty `--` slots under hourly temperatures with concise condition labels when rain probability is 0%.
- Reordered Powerwall telemetry tiles to `SOLAR` and `BATTERY`, `HOUSE` and `GRID`, and `CAR` and `SELF`.
- Replaced all web dashboard emojis with inline SVG icons and ensured gateway passwords stay strictly in volatile browser memory (never persisted to `localStorage`).

## [1.0.0-beta.1] - 2026-12-19

### Added
- Initial Android (Jetpack Compose) beta app (`com.medusko.hallstat`) with three-pillar Medusko layout in Dark Obsidian and Warm Linen themes.
- 5 location cards (Current Location plus 4 customizable slots) with Open-Meteo geocoding and configurable idle auto-return.
- Hero weather readout, horizontally scrolling rest-of-day forecast, and multi-day forecast bars via Open-Meteo and optional NOAA/NWS enrichment.
- Powerwall telemetry engine supporting Live Demo, Direct Local Gateway HTTPS, and `pypowerwall` / Companion Proxy modes.
- Standalone web dashboard in `docs/` and Python companion server in `server/hallstat_server.py`.
