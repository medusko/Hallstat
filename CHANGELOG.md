# Changelog

## [1.0.0-beta.3] - 2026-12-19

### Added
- **Full Screen Mode with Control Drawer:** Hides the top bar and left Hallstat header to give more vertical space to all three pillars, places the Clock and Date above Current Weather, and tucks action buttons inside a top-right slide-out drawer.
- **Weather Hazards & Air Quality Dialog:** Tap the selected location tile or the Center Weather hero header to view active NOAA/NWS alerts, local forecast risk notices, and live US AQI / PM2.5 / PM10 air quality readings.
- **Dynamic Add & Delete Cities:** Moved the Open-Meteo city search bar to the top of Settings -> Locations (`+ Add`) and added `X` delete buttons on custom city tiles.
- **Universal iOS & iPadOS SwiftUI App (`ios/`):** Added `HallstatKit` Swift package, Keychain-backed storage, `HallstatApp` wrapper (`project.yml` targeting iPhone and iPad on iOS 17+), unit tests (`HallstatKitTests`), and GitHub Actions Xcode build workflow (`.github/workflows/ios-build.yml`).

### Changed
- Reordered Settings tabs to `Locations`, `Display & Feeds`, and `Powerwall & EV`.
- Removed `Up`/`Dn` buttons in Settings -> Locations and enabled direct tap-and-drag reordering across entire tiles.
- Removed the data source badge (`Open-Meteo`) and removed the `Home in Xs` / `Tap to return` UI controls.
- Enlarged and right-aligned numeric values across `SOLAR`, `BATTERY`, `HOUSE`, `GRID`, `CAR`, and `SELF` tiles in both Landscape and Portrait modes.
- In Portrait mode, capped `NEXT DAYS` to 3 visible scrollable rows and placed `LOCATIONS` directly underneath as compact mini-widgets.
- Synced all changes across Android, Standalone Web (`docs/`), and iOS/iPadOS (`ios/`).

## [1.0.0-beta.2] - 2026-12-19

### Added
- Portrait and Landscape orientation layouts with Flip Screen toggle.
- Drag-and-drop city reordering, unified 1m/5m/15m/1h refresh interval, Sunrise metric toggle, LAN auto-discovery, Tesla Gen 3 Wall Connector EV tile, expanded Information menu, and `PRIVACY.md` / `SECURITY.md` / issue templates.
- Updated Medusko Privacy Portal (`https://medusko.github.io/privacy/#hallstat`).

## [1.0.0-beta.1] - 2026-12-19

### Added
- Initial Android (Jetpack Compose) and Standalone Web beta dashboard with three-pillar layout, Open-Meteo feeds, and Powerwall telemetry.
