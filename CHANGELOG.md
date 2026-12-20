# Changelog

## [1.0.0-rc.1] - 2026-12-19 - Hallway Polish, Icons, Security & Privacy Hardening

### Security
- **Android / iOS:** Per-host TOFU TLS pin store (Gateway and HTTPS LAN proxies), host-bound Gateway tokens and cookies, no redirect following on LAN calls, strict proxy URL validation (cleartext only on the LAN), and a 5 minute login back-off after a rejected password.
- **Android:** Password and token fields use a password keyboard so the IME does not learn secrets. New optional encrypted **Companion API Token** setting.
- **iOS:** Atomic Keychain writes with status checks, lock-protected TLS mismatch state, and legacy pin/token migration.
- **Companion server:** Host header allowlist, required `X-Hallstat` header, API token for LAN binds, no redirects or environment proxies, RFC 1918 / `.local` upstream targets only, one scan at a time, and `--password` replaced by `POWERWALL_PASSWORD` / `--prompt-password`.
- **Web:** Narrower Content Security Policy `connect-src`, request timeouts, and companion headers on every API call.

### Privacy
- IP geolocation fallback is now opt-in on all platforms and cached (1 hour on mobile, 6 hours on Web).
- Web no longer persists current-location coordinates or the Tesla email. iOS uses ephemeral, cache-free network sessions and ships `PrivacyInfo.xcprivacy`; the unused location usage string was removed.

### Efficiency
- Weather, AQI, and alerts refresh at most every 10 minutes while energy keeps the chosen interval (up to 10x fewer third-party requests on the default 1 minute interval).
- Android reuses keep-alive connections and TLS sessions between polls, removes a duplicate refresh at launch, and drops a 1 Hz idle countdown that recomposed the whole screen.
- Failed weather refreshes keep the last good reading instead of showing placeholder values.
- iOS polls with a re-entrancy guard, fetches energy concurrently with weather, debounces city search, and renders the clock with `TimelineView(.everyMinute)`.
- Companion server fetches Gateway endpoints in parallel and caches backup reserve for 5 minutes.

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
