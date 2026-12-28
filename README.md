# Hallstat

**Hallstat** is a hallway weather and home-energy dashboard for **Android**, **iOS**, **iPadOS**, **ESP32-S3 86-Box Wall Panels**, and the **Web**, built with the Medusko Dark Obsidian, Pure Black (OLED), Warm Linen, and **Feels Like** blurred-weather design system shared by [Keyboardy](https://github.com/medusko/Keyboardy), [Lagatron](https://github.com/medusko/Lagatron), and [HotBoi](https://github.com/medusko/HotBoi).

## Live Links

- **Live Web App (GitHub Pages):** [medusko.github.io/Hallstat](https://medusko.github.io/Hallstat/)
- **Releases:** [github.com/medusko/Hallstat/releases](https://github.com/medusko/Hallstat/releases)
- **Latest Pre-Release:** [Hallstat v1.0.0-rc.6 (Build 9)](https://github.com/medusko/Hallstat/releases/tag/v1.0.0-rc.6)
- **Changelog:** [CHANGELOG.md](CHANGELOG.md)
- **Privacy Policy:** [medusko.github.io/privacy/#hallstat](https://medusko.github.io/privacy/#hallstat)
- **Security Policy:** [SECURITY.md](SECURITY.md)

## Screenshots

### iPadOS

#### Feels Like Theme (Sunny Clear Sky)
![Hallstat on iPadOS in Feels Like Sunny Theme](screenshots/ipados-feels-like-sunny.jpg)

#### Live Doppler Radar & Precipitation Timeline
![Hallstat on iPadOS with Tokyo Doppler Radar and Precipitation Timeline](screenshots/ipados-tokyo-radar.jpg)

#### Settings (Text Scaling, Fonts & Metrics)
![Hallstat Settings on iPadOS](screenshots/ipados-settings-display.jpg)

### iPhone Duo
![Hallstat on iPhone Duo with Hallstatt Precipitation Radar](screenshots/iphone-duo-hallstatt-radar.jpg)

### Android (Feels Like Weather Mode)

#### Sunny Warm Yellow (Perth, AU)
![Hallstat on Android in Feels Like Sunny Theme showing Perth](screenshots/android-feels-like-sunny.png)

#### Overcast Slate (San Jose, CA)
![Hallstat on Android in Feels Like Overcast Theme showing San Jose](screenshots/android-feels-like-overcast.png)

### ESP32-S3 4-Inch 86-Box Wall Panel (`480x480`)

| Weather & Live Powerwall Highlights | Keyless `z11` OpenStreetMap + RainViewer Radar | Tidecast NOAA Tides & Tidepooling |
| :---: | :---: | :---: |
| ![Hallstat ESP32-S3 Highlights Screen](screenshots/esp32-highlights.png) | ![Hallstat ESP32-S3 z11 Radar Map Screen](screenshots/esp32-radar-map.png) | ![Hallstat ESP32-S3 Tidecast Tides Screen](screenshots/esp32-tidecast.png) |

## Features (v1.0.0-rc.6)

1. **"Feels Like" Blurred Weather Theme, OLED Black & Full Screen Kiosk Mode:**
   - Choose between **Feels Like** (a full-bleed blurred atmospheric sky backdrop and frosted glass cards matched to live weather conditions: warm golden yellow when sunny, overcast slate when cloudy or foggy, cool blue during rain, frosted ice during snow, deep storm slate for thunderstorms, and twilight indigo at night), **Dark Obsidian**, **Pure Black (OLED)**, **Warm Linen Light**, and **System**.
   - **Full Screen Mode** hides the top bar and system status bars across iOS, iPadOS, Android, and Web, moves the enlarged clock above the current forecast, and keeps quick Refresh and Menu controls accessible.
2. **Location-Synced Clock & Slide-Out Cities Drawer:**
   - Switching cities automatically updates the top-bar clock, full-screen embedded clock, and radar timestamp to the selected location's local time and date.
   - Left-edge translucent `>` pull-tab overlays column 1 without reserving horizontal gutter space and opens a compact, reorderable **Cities** drawer supporting up to `20` saved locations via [Open-Meteo](https://open-meteo.com/) geocoding.
   - Idle auto-return switches back to Current Location and updates the map automatically. A pinned footer tracks `Last refreshed at <time> on <date> (X min ago)` and highlights in red if older than one hour.
3. **Paired Precipitation Timeline & Interactive Radar Map:**
   - Always pairs the **Precipitation Timeline** and **Precipitation Map** together when the side column is shown (with clear `"No precipitation expected today"` dry-day messaging when chance is `0%`).
   - Keyless [OpenStreetMap](https://www.openstreetmap.org/) / Esri basemaps with [RainViewer](https://www.rainviewer.com/) Doppler radar frames, optional **Clouds** and **Wind** overlays, loop scrubber playback controls, default `z7.9` zoom (+50% closer framing), and **Leave Map Zoomed In** persistence (enabled by default).
4. **Combined Solar Outlook, Weather Hazards, Pollen & Air Quality:**
   - Matching bold colored section headings with icons: amber **SOLAR OUTLOOK** (or **DAYLIGHT ARC**), blue **PRECIPITATION TIMELINE** / **PRECIPITATION MAP**, and light green **POWERWALL**.
   - Displays hourly solar irradiance bars (`W/m²`), daylight arc with live sun position, moon phase and illumination, gusts, visibility, **Pollen** badge alongside **US AQI** (`PM2.5`, `PM10`), and tappable [NOAA / NWS](https://www.weather.gov/documentation/services-web-api) active weather hazards.
   - Automatic failover to keyless [MET Norway Locationforecast 2.0](https://api.met.no/) when Open-Meteo is rate-limited.
5. **Animated [Tesla Powerwall](https://www.tesla.com/powerwall) & [Tesla Wall Connector](https://www.tesla.com/wallconnector) Telemetry:**
   - Enlarged hero card with battery capacity readout, animated Smart Home Energy Flow graphic (solar roof, home load, Powerwall, EV garage bay, and utility grid with directional energy pulses), and a plain-English multi-flow summary.
   - 3-row balanced grid: `SOLAR` | `BATTERY`, `HOUSE` | `GRID`, and optional `CAR` | `SELF`.
   - Built-in LAN auto-discovery scoped to private RFC 1918 `/24` subnets for Tesla Energy gateways (port 443), [pypowerwall](https://github.com/jasonacox/pypowerwall) companion proxy mode (`server/hallstat_pypowerwall_proxy.py` with TLS 1.2 Tesla OAuth refresh recovery), and Gen 3 Wall Connectors (port 80).
   - Trust-On-First-Use (TOFU) SHA-256 TLS certificate pinning on direct Gateway connections, Keystore/Keychain-only storage with zero plaintext fallback, and one-tap **Clear Credentials**.
6. **Organized Settings, Fonts & Privacy-Forward Architecture:**
   - Categorized Settings (**Appearance & Layout**, **Clock, Units & Weather Feed**, **Privacy & Location**) with smooth `100%` to `200%` font scaling, a 5-family Font Picker (`Sans`, `Poppins`, `Courier`, `Mono`, `Serif`), and individual metric toggles.
   - Default **Approximate Location Privacy (~1 km)** rounds outgoing weather, AQI, and alert coordinates to `2` decimal places so exact GPS coordinates never leave the device.
   - Minute-aligned clock ticks, lifecycle-aware polling pause in background, gzip bounded reads, and coordinate grid-cell deduplication minimize battery, CPU, and network usage.
   - Built for 24/7 wall-mounted tablets: decoded map tiles are cached once and reused, only the moving wind streaks redraw per frame, every tile and snapshot cache has a hard byte ceiling, and caches are purged on system memory warnings.
7. **ESP32-S3 4-Inch 86-Box Wall Panel Highlights + Tidecast Edition (`esp32/`):**
   - Native C++ firmware for `480x480` ST7701 RGB + GT911 capacitive touch wall-switch panels (`ESP32-4848S040` with 16 MB Flash and 8 MB Octal PSRAM) with three swipeable screens (**Weather + Solar / Powerwall Highlights**, **Live [RainViewer](https://www.rainviewer.com/) Doppler Precipitation Radar Map**, and **[Tidecast](https://gettidecast.com) Coastal Tides & Tidepooling**) plus a **top pull-down Settings screen** (select **Feels Like**, **Dark Obsidian**, **Pure Black OLED**, or **Warm Linen Light**, set up Wi-Fi, or rotate the display `0 / 90 / 180 / 270` degrees).
   - Real-time **Powerwall Off-Grid Outage Warnings** and active **[NOAA / NWS](https://www.weather.gov/) Critical Weather Alerts** with auto-wake, colored perimeter framing, and a dedicated alert detail view.
   - **[NimBLE-Arduino](https://github.com/h2zero/NimBLE-Arduino) Bluetooth Phone Pairing & Hands-Free Proximity Auto-Wake** (LE Secure Connections `IRK` bonding + passive AES-128 `RPA` matching while asleep), 5 kHz PWM dimming, UDP Port 9 Wake-on-LAN, wireless Wi-Fi OTA firmware updates (`/api/ota`), on-screen touch Wi-Fi keyboard, and RFC 1918 LAN target validation matching `SECURITY.md`.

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

### ESP32-S3 4-Inch 86-Box Smart Wall Panel ([Arduino CLI](https://github.com/arduino/arduino-cli))
```bash
arduino-cli compile esp32/hallstat_panel
arduino-cli upload -p /dev/cu.usbserial-210 esp32/hallstat_panel
python3 esp32/set_wifi.py --ssid "Your_2.4GHz_SSID" --prompt-password --proxy "http://192.168.0.10:8675"
```
- **Local Web Setup & Microclimate Location Tuning:** Once connected to Wi-Fi, open `http://hallstat-panel.local` (or `http://<panel-ip>`, shown by swiping down from the top of the touchscreen to open **Settings**; before Wi-Fi setup, join the `Hallstat-Panel` hotspot at `http://192.168.4.1`). Under **2. Weather Location**, search any town or coastal microclimate via [Open-Meteo](https://open-meteo.com/) geocoding or enter exact `Latitude` / `Longitude` coordinates (`2`-decimal `~1.1 km` grid precision) and click **Save Settings & Refresh Panel** for an instant on-screen update.
- See [`esp32/README.md`](esp32/README.md) for prebuilt binary flashing, library setup, touchscreen Wi-Fi keyboard usage, and headless LAN configuration.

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
