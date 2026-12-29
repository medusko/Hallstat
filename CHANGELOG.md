# Changelog

## [1.0.2] - Unreleased - ESP32-S3 Forecast & Conditional Precipitation Timeline Screen

### Added
- **Forecast & Conditional Precipitation Timeline Screen on ESP32-S3 (`esp32/`):** Added a 4th swipeable main screen (`Highlights` <-> `Forecast` <-> `Radar Map` <-> `Tidecast`) powered by 7-day / 168-hour [Open-Meteo](https://open-meteo.com/) forecasts:
  - **Conditional `PRECIPITATION TIMELINE` Card:** Displays automatically whenever precipitation is active or forecast, featuring `in today` / `mm today` and `% max` summary badges, dynamic peak-rate and timing copy (`in/h` or `mm/h` in `12-hour` or `24-hour` time), 24-hour background probability bars, foreground intensity bars, a smooth interpolated curve, and a live amber `Now` marker. Hides automatically on dry days so the hourly and multi-day outlook expands cleanly across the `480x480` screen.
  - **`REST OF DAY` & `NEXT DAYS` Forecast Views:** Renders 5 horizontal hourly cards (`Now` + next 4 hours) with vector weather icons, temperatures, and precipitation probabilities, followed by multi-day `NEXT DAYS` forecast rows with weekday labels, conditional precipitation percentages (`> 0%`), daily lows/highs, and proportional sky-to-amber weekly temperature range bars.

## [1.0.1] - 2026-12-27 - Multi-Device Stable Release & 12-Hour / 24-Hour Wall Panel Clock

### Added
- **12-Hour / 24-Hour Clock Format Setting on ESP32-S3 (`esp32/`):** Added a configurable **12-Hour (`AM / PM`, default)** and **24-Hour** time format setting across the `480x480` [Espressif ESP32-S3](https://www.espressif.com/en/products/socs/esp32-s3) 86-Box wall panel (top-bar clock, sunrise/sunset readout, [RainViewer](https://www.rainviewer.com/) radar timestamp, and [Tidecast](https://gettidecast.com) tide chart axis, tidepooling window, and upcoming High/Low tide cards). Toggle directly from the top pull-down **Settings** drawer (`12-HR` / `24-HR`), from `http://hallstat-panel.local`, or over USB serial (`CLOCK:12` / `CLOCK:24`), matching the 12-hour default across Android, iOS, iPadOS, and Web.
- **Per-Device Multi-Platform Release Artifacts (`v1.0.1` / Build 10):** Unified all branches onto `main` and packaged dedicated downloadable release artifacts with individual installation instructions for Android (`Hallstat-Android-v1.0.1.apk`), iOS & iPadOS (`Hallstat-iOS-iPadOS-v1.0.1.ipa` and `Hallstat-iOS-iPadOS-Simulator-v1.0.1.zip`), ESP32-S3 86-Box full flash (`Hallstat-ESP32S3-86Box-v1.0.1.bin`) and wireless Wi-Fi OTA (`Hallstat-ESP32S3-86Box-OTA-v1.0.1.bin`), Standalone Web Dashboard (`Hallstat-Web-Dashboard-v1.0.1.zip`), and Python Companion Server (`Hallstat-Companion-Server-v1.0.1.zip`).

## [1.0.0-rc.6] - 2026-12-27 - Always-On Stability & ESP32-S3 86-Box Wall Panel Highlights Edition

### Added
- **ESP32-S3 4-Inch 86-Box Wall Panel Highlights + Tidecast Firmware (`esp32/`):** Added a native C++ / [Arduino-ESP32](https://github.com/espressif/arduino-esp32) target for `480x480` ST7701 16-bit RGB + GT911 capacitive touch wall-switch displays (`ESP32-4848S040`, 16 MB Flash, 8 MB Octal PSRAM) with three swipeable screens and a top pull-down Settings shade:
  - **Screen 1 (Weather & Solar / Powerwall Highlights):** Location-synced clock, **Feels Like**, **Dark Obsidian**, **Pure Black (OLED)**, and **Warm Linen Light** themes, live [Open-Meteo](https://open-meteo.com/) weather, US AQI, solar irradiance (`W/m²`), and real-time Solar + Powerwall + Wall Connector power tiles (`SOLAR`, `BATTERY`, `HOUSE` with `Self %`, and `GRID`).
  - **Screen 2 (Keyless Precipitation Radar Map):** `456x364` keyless [OpenStreetMap](https://www.openstreetmap.org/) WebMercator basemap (dark-filtered in dark themes, natural light in Warm Linen Light mode) composited in Octal PSRAM via [PNGdec](https://github.com/bitbank2/PNGdec) with live alpha-blended [RainViewer](https://www.rainviewer.com/) Doppler radar echoes, `z5..z11` zoom (`z10` default), centered `Updating...` zoom overlay, and stale-zoom sequence cancellation.
  - **Screen 3 ([Tidecast](https://gettidecast.com) Coastal Tides & Tidepooling):** Live [NOAA CO-OPS](https://api.tidesandcurrents.noaa.gov/api/dev/) 72-hour High/Low predictions (`interval=hilo`, automatic nearest US coastal reference station or custom 7-digit ID), 24-hour `smoothStep` ocean wave curve, current height and `Rising` / `Falling` trend, configurable Tidepooling Window (`<= 1.5 ft` default, `+-45 min`), and next 3 High/Low tide cards.
  - **Top Pull-Down Settings Shade:** Clean top bar without a Wi-Fi button on the main screens; swipe down from the top to select themes (including **Warm Linen Light**), set up 2.4 GHz Wi-Fi, rotate the display (`0 / 90 / 180 / 270` degrees), pair a phone over Bluetooth, toggle the hotspot, adjust 5 kHz PWM brightness, or sleep the screen, and swipe up to dismiss.
- **Native Bluetooth Phone Pairing & Hands-Free Proximity Auto-Wake ([NimBLE-Arduino](https://github.com/h2zero/NimBLE-Arduino)):** Exposes `"Hallstat Panel"` directly in iPhone and Android **Settings -> Bluetooth** via a passive Consumer-Control BLE HID profile (`0x1812`) with `WIFI_PS_MIN_MODEM` 2.4 GHz Wi-Fi/BLE coexistence, LE Secure Connections bonding, 128-bit Identity Resolving Key (`IRK`) storage, passive AES-128 Resolvable Private Address (`RPA`) proximity wake while asleep, and custom GATT control/summary characteristics.
- **Outage Warnings, [NOAA / NWS](https://www.weather.gov/) Critical Alerts, Wake-on-LAN & Wireless OTA:** Automatic screen wake, red/amber perimeter alert framing, tappable alert pills, and a dedicated **Outage & Weather Alerts** detail screen on Powerwall `Off-Grid` outages or active `Severe` / `Extreme` NWS alerts (`status == "Actual"`), plus `/api/test-alert`, `/api/sleep`, `/api/wake`, UDP Port 9 Wake-on-LAN Magic Packet wake, ESP-IDF `nvs.net80211` Wi-Fi credential recovery, wireless Wi-Fi OTA firmware updates (`POST /api/ota`), captive web portal (`http://192.168.4.1` and `http://hallstat-panel.local`), and `esp32/set_wifi.py`.

### Fixed
- **iPad App Disappearing After Hours On Screen (iOS / iPadOS):** Device logs from a hallway iPad (6th generation, 2 GB RAM) showed Hallstat growing to roughly 830 MB until iOS terminated it, plus sustained 61% CPU. The precipitation map was decoding every PNG tile again on each wind animation frame (about 22 fps) and handing the renderer a new image every frame. Decoded tiles are now cached once in a bounded shared cache (32 MB) and reused across frames.
- **Snapshot Stack Overflow Crash (iOS / iPadOS):** Fixed an `EXC_BAD_ACCESS` crash during iPadOS app snapshots caused by an extremely deep SwiftUI view type in the weather metrics grid. The metric cells are now type-erased so the type stays shallow.
- **Android Light/Dark Tile Mix-Up:** The basemap fallback cache key now includes the map style, so light and dark modes can no longer show each other's fallback tiles.

### Changed
- **Static Map Layers Redraw Only On Change (All Platforms):** The basemap, clouds, radar, labels, wind arrows, and city pin are drawn separately from the animated wind streaks, so each wind frame redraws only the streaks instead of every tile and gradient (iOS split Canvases, Android separate layered Canvases, Web offscreen canvas cache).
- **Bounded Caches & Memory-Warning Purge:** iOS raw tile cache capped at 8 MB (was 360 entries with no byte limit) and map snapshots capped at 4 (was 24), Android tile bytes capped at 8 MB LRU with decoded tiles capped by memory class, Web tile images capped at 200 LRU and snapshots at 4. iOS clears map caches on memory warnings, and Android responds to `onTrimMemory` / `onLowMemory`.
- **Fewer Radar Downloads:** With the radar loop turned off, iOS now fetches only the latest radar frame (9 tile requests instead of 72 per refresh).
- **Lighter Animations:** iOS energy flow animates at 15 fps (was 24). Android wind and energy animations are capped at 30 fps (were display rate, up to 60 fps), redraw without recomposing the card, pause when the app is not in front, and the energy flow stops entirely when no power is moving.
- **Cheaper Feels Like Backdrop:** iOS flattens the blurred backdrop into one rasterized layer so it is not re-blurred under animations. Web removes the full-screen `filter: blur` and card `backdrop-filter` layers, which were visually identical over the soft gradient but costly on older iPads.
- **Fewer Redundant Updates:** iOS skips publishing unchanged Powerwall, Wall Connector, weather, and map values (each publish re-evaluated the whole dashboard) and reuses date formatters instead of creating new ones on every render. Android decodes tiles off the main thread. Web rebuilds the radar scrubber and energy-flow SVG only when their content actually changes and pauses SVG animations while the tab is hidden.
- **Companion Servers:** `hallstat_server.py` shares Powerwall snapshots for 2 seconds across simultaneous clients and evicts its oldest cached operation instead of clearing everything. Both servers time out stalled client sockets after 30 seconds.
- **Web Cache Busting:** `app.js` and `styles.css` are versioned so wall browsers pick up updates after a reload.

## [1.0.0-rc.5] - 2026-12-24 - Location-Synced Clock, Paired Precipitation Views, Map Switching Fix & UI Polish

### Added
- **Location-Synced Clock & Radar Timestamps:** Switching to a city in another timezone now updates the top-bar clock, full-screen embedded clock, and radar timestamp to that location's local time and date across Android, iOS, iPadOS, and Web.
- **Matching Colored Section Headings:** Updated `POWERWALL` with a bold uppercase heading and bolt icon in light green and `SOLAR OUTLOOK` / `DAYLIGHT ARC` with a matching sun icon in amber to match the `PRECIPITATION TIMELINE` and `PRECIPITATION MAP` header style across all platforms.
- **Organized iOS Settings Sections:** Split the Display settings group into clearly labeled `Appearance & Layout`, `Clock, Units & Weather Feed`, and `Privacy & Location` sections.

### Changed
- **Paired Precipitation Timeline & Map:** Always displays both `PRECIPITATION TIMELINE` and `PRECIPITATION MAP` together whenever the side column is shown (including dry cities such as Perth), with clear `"No precipitation expected today"` dry-day messaging when chance is `0%`.
- **Higher Default Map Zoom (+50%):** Increased default map zoom from `z7.3` to `z7.9` (1.5x WebMercator scale) across Android, iOS, iPadOS, and Web.
- **Faded Overlay Cities Pull-Tab:** Converted the left-edge `>` cities pull-tab into a translucent overlay positioned over the first column so it no longer reserves a vertical gutter.
- **Compact Cities Drawer Cards:** Reduced city card height and spacing so more saved cities fit on screen while keeping comfortable padding.

### Fixed
- **Blank Map When Switching Cities:** Cleared stale map snapshots on city switch and idle auto-return and anchored viewport recentering directly to the newly active location so map tiles render reliably after switching cities or returning home.

## [1.0.0-rc.4] - 2026-12-24 - Feels Like Blurred Weather Theme, Persistent Map Zoom & Proxy OAuth Recovery

### Added
- **"Feels Like" Blurred Weather Background Theme:** Added a `Feels Like` theme across Android, iOS, iPadOS, and Web (available in Settings and the top-bar/drawer theme switcher) that renders a full-bleed blurred atmospheric sky backdrop and frosted glass cards matched to live weather conditions: warm golden yellow when sunny, soft overcast gray when cloudy or foggy, cool rain-slate blue during rain, frosted ice blue during snow, deep storm slate for thunderstorms, and twilight indigo/pewter at night, with high-contrast readable typography verified against WCAG contrast targets.
- **Leave Map Zoomed In (Default On):** Added a `Leave Map Zoomed In` setting (enabled by default) under Precipitation Map settings on Android, iOS, iPadOS, and Web so manual pinch, scroll-wheel, or `+`/`-` zoom levels are preserved across refreshes, city switches, idle auto-returns, and app restarts. Tapping the map crosshair button when panned recenters on the city while preserving zoom, and tapping again while centered resets back to default `z7.3`.

### Fixed
- **Cross-OS TLS 1.2 Tesla OAuth Token Refresh (`hallstat_pypowerwall_proxy.py`):** Capped `httpx` Tesla OAuth and `owner-api` connections to TLS 1.2 across all operating systems and added automatic cloud refresh-token recovery so standalone Linux Python builds with OpenSSL 3.5+ do not encounter Tesla WAF `HTTP 403` errors after 8-hour token refreshes.

## [1.0.0-rc.3] - 2026-12-21 - Cities Side Drawer, Interactive Radar Map, Combined Solar Outlook & Weather Failover

### Added
- **Slide-Out Cities Side Drawer & Expanded Workspace:** Moved saved cities into a left-edge slide-out drawer with an edge `>` pull-tab and active hazard indicator, freeing the workspace for dual-column weather and conditional rain widgets.
- **Condensed Precipitation Timeline & Interactive Keyless Radar Map:** When rain is forecast, displays a condensed 24-hour precipitation timeline and a pan/zoom (`z7.3` default) keyless Esri/OpenStreetMap + RainViewer Doppler radar map with optional Clouds and Wind overlays and paused-by-default playback controls.
- **Combined Solar Outlook Widget Above Powerwall:** Placed the `SOLAR OUTLOOK` card above `POWERWALL` with the live Daylight Arch and sun orb arching directly over the hourly potential solar generation bar graph (`W/m²`), plus a `Moon` lunar phase and illumination metric inside the daily weather metrics strip.
- **Pollen Badge, Gusts, Visibility & Typography Controls:** Added measured/seasonal Pollen badges beside AQI, Wind Gusts, Visibility, 5% fine-grained font scaling, and a 5-family Font Picker (`Sans`, `Poppins`, `Courier`, `Mono`, `Serif`), with individual metric toggles in Settings.
- **Automatic MET Norway Weather Failover:** Added automatic failover to keyless MET Norway Locationforecast 2.0 (`api.met.no`) with 15-minute Open-Meteo rate-limit cooldown, astronomical solar irradiance (`W/m²`) synthesis, last-good caching, and zero-burn regional map cell synthesis.

### Changed
- **Refined Architectural Smart Home & EV Power Flow Visual:** Routed direct Grid-to-House power conduits straight into the home without passing through the Powerwall, upgraded the architectural home/solar/tower vector artwork, and rendered a side-profile car silhouette inside the garage bay.

## [1.0.0-rc.2] - 2026-12-20 - Hallway Layout Expansion, Energy Flow Graphic, OLED Black & 20-City Support

### Added
- **Animated Smart Home Energy Flow Graphic & 200% Capacity Hero:** Enlarged the top Powerwall hero card across iOS, iPadOS, Android, and Web with a 2x larger battery capacity percentage, an expanded live-animated vector home, solar roof, wall-mounted Powerwall, EV garage bay, and utility grid diagram with directional flowing energy pulses, and a multi-clause plain-English solar/battery/grid explanation.
- **Immersive Status-Bar-Free Full Screen Mode:** Full Screen mode on iOS and iPadOS now hides the system date/time, Wi-Fi/battery status bar, and system overlays (matching Android immersive kiosk bars and Web Fullscreen API) so 100% of the physical display is utilized.
- **Pure Black (OLED) Theme:** Added a `Black` (`#000000`) theme mode across all platforms with crisp `#384152` light widget outlines.
- **Remote City Live Clock & UTC Offset:** Selecting a non-current city in a different timezone displays a live `Current time:` row below `Region | H: L:` honoring 12-hour or 24-hour clock preferences alongside the city's UTC offset (automatically omitted when in the same timezone as Current Location).
- **Pinned Weather Refresh Timestamp & Age Alert:** Anchored a light-weight `Last refreshed at <time> on <date> (X min ago)` footer at the very bottom of the weather display that automatically highlights in red when weather data is older than 1 hour.
- **Up to 20 Saved Cities & Full-Screen Refresh Button:** Raised the saved location limit from 5 to 20 cities (scrolling smoothly past 5 visible slots) and placed a dedicated Refresh button directly beside the Menu button in Full Screen mode.

### Changed
- **Expanded Center Weather Proportions (`20 / 60 / 20`):** Trimmed side pillars down to ~20% each to give ~60% horizontal space to the center weather forecast, allowed city names to wrap onto a second line, and increased clock typography by 10%.
- **Condition-Coded Weather Icons & Enlarged Alerts:** Color-coded iOS, iPadOS, and Web weather icons per WMO condition to match Android, softened `LOCATIONS` and `POWERWALL` headers to a smaller light-gray font, improved Settings tab contrast, unlocked smooth 100% to 200% font scaling across all platforms, and enlarged Weather Hazards typography and NWS text limits (up to 2400 characters).
- **Physical iOS/iPadOS Hardware Signing & Local Proxy Script:** Enabled automatic Xcode signing for physical devices while keeping Simulator builds unsigned, and added `server/hallstat_pypowerwall_proxy.py`.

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
