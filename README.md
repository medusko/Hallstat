# Hallstat

**Hallstat** is a three-pillar hallway dashboard for **Android**, **iOS**, **iPadOS**, and the **Web**, built with the Medusko Dark Obsidian and Warm Linen design system shared by [Keyboardy](https://github.com/medusko/Keyboardy), [Lagatron](https://github.com/medusko/Lagatron), and [HotBoi](https://github.com/medusko/HotBoi).

## Live Links

- **Live Web App (GitHub Pages):** [medusko.github.io/Hallstat](https://medusko.github.io/Hallstat/)
- **Releases:** [github.com/medusko/Hallstat/releases](https://github.com/medusko/Hallstat/releases)
- **Changelog:** [CHANGELOG.md](CHANGELOG.md)
- **Privacy Policy:** [medusko.github.io/privacy/#hallstat](https://medusko.github.io/privacy/#hallstat)
- **Security Policy:** [SECURITY.md](SECURITY.md)

## Features (v1.0.0-beta.3)

1. **Full Screen Kiosk Mode & Top Controls Drawer:**
   - Standard mode provides a large monospace hallway clock, date, unit toggle, refresh, **Flip Screen**, **Full Screen**, Information, Theme, and Settings.
   - **Full Screen Mode** hides the top bar (removing the left Hallstat header), expands the Left and Right pillars vertically, moves the Clock and Date on top of Current Weather, and tucks right-side controls into a collapsible top-right drawer.
2. **Dynamic Locations with Drag-and-Drop & Delete:**
   - City search bar sits at the top of **Settings -> Locations** to add custom cities via [Open-Meteo](https://open-meteo.com/) geocoding.
   - Tap and drag entire tiles directly to reorder them (no Up/Down buttons), and tap `X` to remove custom cities.
   - Portrait mode displays **Locations** below **Next Days** as compact mini-widgets.
3. **Weather Hazards & Air Quality:**
   - Tap the already-selected location tile (or the Center Weather hero header) to view live [NOAA / NWS](https://www.weather.gov/documentation/services-web-api) active alerts, local meteorological risk notices, and [Open-Meteo](https://open-meteo.com/) Air Quality (`US AQI`, `PM2.5`, `PM10`).
   - Portrait mode displays 3 visible `NEXT DAYS` rows with the rest scrollable.
4. **[Tesla Powerwall](https://www.tesla.com/powerwall) & Gen 3 Wall Connector Telemetry:**
   - 3-row balanced grid: `SOLAR` | `BATTERY`, `HOUSE` | `GRID`, and optional `CAR` | `SELF`.
   - Enlarged right-aligned numeric values across both Landscape and Portrait modes.
   - Built-in LAN auto-discovery strictly scoped to private RFC 1918 `/24` subnets for Tesla Energy Products gateways (port 443) and Gen 3 Wall Connectors (port 80).
   - Trust-On-First-Use (TOFU) SHA-256 TLS certificate pinning on direct Gateway connections, Keystore/Keychain-only storage with zero plaintext fallback, and one-tap **Clear Credentials**.
5. **Privacy-Forward & Efficient Kiosk Architecture:**
   - Default **Approximate Location Privacy (~1 km)** rounds outgoing weather, AQI, and alert coordinates to `2` decimal places so exact home GPS coordinates never leave the device; Android requests `ACCESS_COARSE_LOCATION` only and skips prompts when **Remove Current Location** is enabled.
   - Minute-aligned clock ticks, lifecycle-aware polling pause in background, concurrent weather/AQI/alert requests, gzip bounded reads, and coordinate grid-cell deduplication minimize battery, CPU, and network usage.
5. **Universal iOS & iPadOS SwiftUI App (`ios/`):**
   - Native SwiftUI package (`HallstatKit`) and `XcodeGen` Universal target (`com.medusko.hallstat`, iOS/iPadOS 17+) using Keychain credential storage, adaptive Landscape 3-pillar and Portrait layouts, and automated GitHub Actions Xcode CI (`.github/workflows/ios-build.yml`).

## Build & Run

### Android
```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21"
./gradlew testDebugUnitTest assembleDebug assembleRelease bundleRelease
```

### iOS & iPadOS (SwiftUI)
```bash
cd ios
swift test
xcodegen generate   # Generates Hallstat.xcodeproj for iPhone and iPad
```

### Standalone Web App & Powerwall Companion Proxy
```bash
POWERWALL_PASSWORD=XXXXX python3 server/hallstat_server.py --bind 127.0.0.1 --port 8787 \
  --gateway-ip 192.168.0.55 \
  --wall-connector-ip 192.168.0.42
```

- The Gateway password comes from the `POWERWALL_PASSWORD` environment variable or `--prompt-password` (hidden input). The old `--password` flag was removed because command-line values are visible in `ps` and shell history.
- Every `/api/*` request must send `X-Hallstat: 1`, and the `Host` header must match the server, which blocks DNS rebinding and cross-site requests.
- Binding to a LAN address (for example `--bind 0.0.0.0`) requires an API token from `HALLSTAT_TOKEN` or `--api-token` (one is generated and printed if missing). Enter it as **Companion API Token** in the Android app or the web dashboard.

## Contact

- **Website:** [medusko.com](https://medusko.com)
- **Support:** [support@medusko.com](mailto:support@medusko.com)
- **Privacy:** [privacy@medusko.com](mailto:privacy@medusko.com)
- **Social:** [@meduskodev](https://twitter.com/meduskodev)
