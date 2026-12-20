# Hallstat

**Hallstat** is a three-pillar hallway dashboard for **Android (Jetpack Compose)** and the **Web**, built with the Medusko Dark Obsidian and Warm Linen design system shared by [Keyboardy](https://github.com/medusko/Keyboardy), [Lagatron](https://github.com/medusko/Lagatron), and [HotBoi](https://github.com/medusko/HotBoi).

## Live Links

- **Live Web App (GitHub Pages):** [medusko.github.io/Hallstat](https://medusko.github.io/Hallstat/)
- **Releases:** [github.com/medusko/Hallstat/releases](https://github.com/medusko/Hallstat/releases)
- **Changelog:** [CHANGELOG.md](CHANGELOG.md)
- **Privacy Policy:** [medusko.github.io/privacy/#hallstat](https://medusko.github.io/privacy/#hallstat)
- **Security Policy:** [SECURITY.md](SECURITY.md)

## Features (v1.0.0-beta.2)

1. **Top Bar & Dual Orientation:**
   - Large monospace hallway clock and date readout.
   - Top-bar controls for temperature unit (`°F`/`°C`), manual refresh, **Flip Screen orientation** (Landscape and Portrait layouts), expanded Information menu, Dark/Light theme, and Settings.
2. **Left Pillar (5 Drag-Reorderable Locations):**
   - Current Location plus 4 customizable cities backed by [Open-Meteo](https://open-meteo.com/) geocoding search.
   - Drag and drop directly on the main display (long-press card or drag grip handle) or inside Settings to reorder all 5 locations.
   - Selecting a custom city updates the center forecast and returns to Current Location after a configurable idle timer.
3. **Center Pillar (Fully Scrollable Weather & Forecasts):**
   - Hero readout with enlarged configurable metrics strip (`Sunrise`, `Feels`, `Wind`, `Humid`, `UV`, `Sunset`) toggleable individually inside Settings.
   - Horizontally scrolling `REST OF DAY` hourly row showing concise condition labels when rain chance is 0%.
   - Full `NEXT DAYS` multi-day forecast accessible by scrolling the center pillar vertically.
   - Free feeds from [Open-Meteo](https://open-meteo.com/) and optional [NOAA / NWS](https://www.weather.gov/documentation/services-web-api) US enrichment.
4. **Right Pillar ([Tesla Powerwall](https://www.tesla.com/powerwall) & Gen 3 Wall Connector):**
   - Battery State of Charge (SoC) card with backup reserve marker, grid connection pill, and live activity status.
   - 3-row balanced telemetry grid: `SOLAR` and `BATTERY`, `HOUSE` and `GRID`, and optional `CAR` (Tesla Gen 3 Wall Connector EV charging status) alongside a matching-size `SELF` (Self-Powered) widget.
   - Built-in **LAN Auto-Discovery** scans your subnet (`192.168.0.0/24` by default) to detect Tesla Energy Products TLS gateways (port 443) and Gen 3 Wall Connectors (`/api/1/version`, port 80).
5. **Unified Configurable Refresh Interval:**
   - Choose `1 min`, `5 min`, `15 min`, or `1 hour` to refresh weather, Powerwall, and Wall Connector telemetry together.
6. **Zero Ads & Local-First Privacy:**
   - Zero ad SDKs, zero tracking, encrypted Keystore storage on Android, and volatile in-memory password handling on Web.

## Build & Run (Android)

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21"
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Signed release builds require `keystore.properties` (excluded from git):

```bash
./gradlew testDebugUnitTest assembleRelease bundleRelease
```

## Run Standalone Website & Companion Proxy

```bash
python3 server/hallstat_server.py --bind 127.0.0.1 --port 8787 \
  --gateway-ip 192.168.0.55 \
  --wall-connector-ip 192.168.0.42
```

Set `POWERWALL_PASSWORD` in your environment when querying a local Powerwall 2 / Powerwall+ Gateway directly through the proxy.

## Contact

- **Website:** [medusko.com](https://medusko.com)
- **Support:** [support@medusko.com](mailto:support@medusko.com)
- **Privacy:** [privacy@medusko.com](mailto:privacy@medusko.com)
- **Social:** [@meduskodev](https://twitter.com/meduskodev)
