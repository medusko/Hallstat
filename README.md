# Hallstat

**Hallstat** is a three-pillar hallway dashboard for **Android**, **iOS**, **iPadOS**, and the **Web**, built with the Medusko Dark Obsidian, Pure Black (OLED), and Warm Linen design system shared by [Keyboardy](https://github.com/medusko/Keyboardy), [Lagatron](https://github.com/medusko/Lagatron), and [HotBoi](https://github.com/medusko/HotBoi).

## Live Links

- **Live Web App (GitHub Pages):** [medusko.github.io/Hallstat](https://medusko.github.io/Hallstat/)
- **Releases:** [github.com/medusko/Hallstat/releases](https://github.com/medusko/Hallstat/releases)
- **Changelog:** [CHANGELOG.md](CHANGELOG.md)
- **Privacy Policy:** [medusko.github.io/privacy/#hallstat](https://medusko.github.io/privacy/#hallstat)
- **Security Policy:** [SECURITY.md](SECURITY.md)

## Screenshots (Landscape Full Screen Mode)

### iPadOS
![Hallstat on iPadOS in Landscape Full Screen Mode](screenshots/ipados-landscape-fullscreen.png)

### iOS
![Hallstat on iOS in Landscape Full Screen Mode](screenshots/ios-landscape-fullscreen.png)

### Android
![Hallstat on Android in Landscape Full Screen Mode](screenshots/android-landscape-fullscreen.png)

## Features (v1.0.0-rc.2)

1. **Immersive Full Screen Kiosk Mode & OLED Black Theme:**
   - Standard mode provides a large monospace hallway clock, date, unit toggle, refresh, **Flip Screen**, **Full Screen**, Information, Theme (`Dark Obsidian`, `Pure Black (OLED)`, `Warm Linen Light`, and `System`), and Settings.
   - **Full Screen Mode** hides the top bar and system status bars (including iOS/iPadOS date, time, Wi-Fi, battery, and system overlays, Android immersive system bars, and browser chrome via the Web Fullscreen API), places a quick-refresh button next to the top-right controls drawer, and moves the enlarged clock above the current forecast.
2. **Expanded `20 / 60 / 20` Three-Pillar Layout & Up to 20 Locations:**
   - Maximizes center weather readability (`~60%` center width) with smooth dashboard text scaling from `100%` to `200%` and two-line wrapping city names.
   - City search bar in **Settings -> Locations** adds up to `20` cities via [Open-Meteo](https://open-meteo.com/) geocoding (tap any search result row to add immediately), with drag-and-drop reordering and one-tap removal.
   - Selecting a remote city in a different timezone displays a live `Current time:` row with its `UTC` offset (honoring 12-hour and 24-hour clock preferences), while a pinned bottom footer tracks `Last refreshed at <time> on <date> (X min ago)` and highlights in red if older than one hour.
3. **Weather Hazards & Air Quality:**
   - Tap the already-selected location tile (or the Center Weather hero header) to view live [NOAA / NWS](https://www.weather.gov/documentation/services-web-api) active alerts, local meteorological risk notices, and [Open-Meteo](https://open-meteo.com/) Air Quality (`US AQI`, `PM2.5`, `PM10`).
   - Condition-coded multi-color weather icons distinguish clear sun, partly cloudy, overcast, rain, drizzle, fog, snow, and thunderstorms across all platforms.
4. **Animated [Tesla Powerwall](https://www.tesla.com/powerwall) & [Tesla Wall Connector](https://www.tesla.com/wallconnector) Telemetry:**
   - Enlarged top hero card featuring a 200% battery capacity readout, an animated Smart Home Energy Flow graphic (solar roof, home load, wall-mounted Powerwall, EV garage bay, and utility grid with directional glowing energy pulses), and a plain-English multi-flow status summary.
   - 3-row balanced grid: `SOLAR` | `BATTERY`, `HOUSE` | `GRID`, and optional `CAR` | `SELF`.
   - Built-in LAN auto-discovery strictly scoped to private RFC 1918 `/24` subnets for Tesla Energy gateways (port 443), [pypowerwall](https://github.com/jasonacox/pypowerwall) companion proxy mode (`server/hallstat_pypowerwall_proxy.py`), and Gen 3 Wall Connectors (port 80).
   - Trust-On-First-Use (TOFU) SHA-256 TLS certificate pinning on direct Gateway connections, Keystore/Keychain-only storage with zero plaintext fallback, and one-tap **Clear Credentials**.
5. **Privacy-Forward & Efficient Kiosk Architecture:**
   - Default **Approximate Location Privacy (~1 km)** rounds outgoing weather, AQI, and alert coordinates to `2` decimal places so exact home GPS coordinates never leave the device; Android requests `ACCESS_COARSE_LOCATION` only and skips prompts when **Remove Current Location** is enabled.
   - Minute-aligned clock ticks, lifecycle-aware polling pause in background, concurrent weather/AQI/alert requests, gzip bounded reads, and coordinate grid-cell deduplication minimize battery, CPU, and network usage.
6. **Universal iOS & iPadOS SwiftUI App (`ios/`):**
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
- **Hosted HTTPS Web vs. Remote LAN Proxy (`hallstat_pypowerwall_proxy.py`):** Native Android, iOS, and iPadOS apps can connect directly to `http://<lan-ip>:8675`, and browsers on the same computer can reach `http://127.0.0.1:8675`. Because browsers block `https://` pages (such as GitHub Pages) from calling cleartext `http://<lan-ip>` endpoints on another LAN machine (Mixed Content), enable TLS on the proxy (`--tls-port 8676 --tls-cert ... --tls-key ...`) with a local Root CA trusted by your OS and enter `https://<hostname>.local:8676`, or open the dashboard over HTTP from `hallstat_server.py`.

## Contact

- **Website:** [medusko.com](https://medusko.com)
- **Support:** [support@medusko.com](mailto:support@medusko.com)
- **Privacy:** [privacy@medusko.com](mailto:privacy@medusko.com)
- **Social:** [@meduskodev](https://twitter.com/meduskodev)
