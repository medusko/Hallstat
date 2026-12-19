# Hallstat

**Hallstat** is a three-pillar landscape hallway dashboard for **Android (Jetpack Compose)** and the **Web**, designed with the Medusko Dark Obsidian and Warm Linen visual system shared by [Keyboardy](https://github.com/medusko/Keyboardy), [Lagatron](https://github.com/medusko/Lagatron), and [HotBoi](https://github.com/medusko/HotBoi).

## Three-Pillar Layout

1. **Left Pillar (5 Locations Selector):** Displays your Current Location plus 4 customizable locations with live weather summaries. Tapping any card updates the Center pillar, and selecting a custom slot automatically returns to Current Location after a configurable idle timeout (default 60 seconds).
2. **Center Pillar (Weather Hero & Forecasts):** Shows current conditions, environmental metrics (feels like, wind, humidity, UV, sunset), a horizontally scrolling rest-of-day hourly forecast, and a multi-day forecast with normalized min/max temperature range bars. Uses free, no-key feeds from [Open-Meteo](https://open-meteo.com/) and optional [NOAA / NWS](https://www.weather.gov/documentation/services-web-api) enrichment.
3. **Right Pillar (Tesla Powerwall Telemetry):** Connects to your [Tesla Powerwall](https://www.tesla.com/powerwall) to show battery State of Charge (SoC), backup reserve marker, live activity status, 2x2 power flow cards (House load, Solar generation, Battery charge/discharge, Grid import/export), self-powered ratio, and voltage/frequency.

## Powerwall Connection Modes

- **Live Demo Simulation:** Built-in time-of-day aware simulation active out of the box.
- **Direct Local Gateway HTTPS (Powerwall 2 / Powerwall+):** Authenticates directly over LAN HTTPS (`/api/login/Basic`) using your Gateway IP and customer password (encrypted locally via Android Keystore / `EncryptedSharedPreferences`).
- **`pypowerwall` / Companion Proxy (Powerwall 3 & Web CORS):** Supports [pypowerwall](https://github.com/jasonacox/pypowerwall) (`/soe` and `/aggregates`) and the included zero-dependency Python companion server (`server/hallstat_server.py`).

## Hallway Kiosk Mode (Android)

- Locked to `sensorLandscape` orientation.
- Keeps the screen awake (`FLAG_KEEP_SCREEN_ON`) with immersive transient system bars.
- Zero ads and zero tracking.

## Build & Run (Android)

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21"
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Run Standalone Website & Powerwall Companion Proxy

```bash
# Static site + local Powerwall proxy on http://127.0.0.1:8787
POWERWALL_HOST="192.168.1.50" \
POWERWALL_PASSWORD="YOUR_LAST_5_CHARS" \
python3 server/hallstat_server.py --bind 127.0.0.1 --port 8787
```

You can also open `docs/index.html` from any static host (such as GitHub Pages) and configure custom cities, free weather feeds, units, theme, and a `pypowerwall` / companion proxy URL inside Settings.

## Links & Contact

- **Website:** [medusko.com](https://medusko.com)
- **Support:** [support@medusko.com](mailto:support@medusko.com)
- **Social:** [@meduskodev](https://twitter.com/meduskodev)
