# Hallstat ESP32-S3 86-Box Wall Panel

Compact **Highlights + Tidecast Edition** of **Hallstat** built for 4-inch `480x480` square [Espressif ESP32-S3](https://www.espressif.com/en/products/socs/esp32-s3) smart wall-switch panels (`ESP32-4848S040` / Guition 86-Box).

## Live Device Screenshots (`480x480`)

| Screen 1: Weather & Powerwall Highlights | Screen 2: Keyless `z11` Radar Map | Screen 3: Tidecast Tides & Tidepooling |
| :---: | :---: | :---: |
| ![Hallstat ESP32-S3 Highlights](../screenshots/esp32-highlights.png) | ![Hallstat ESP32-S3 Radar Map](../screenshots/esp32-radar-map.png) | ![Hallstat ESP32-S3 Tidecast](../screenshots/esp32-tidecast.png) |

*(Captured directly from the panel's `480x480` RGB565 PSRAM framebuffer; you can also grab a live screenshot anytime from `http://hallstat-panel.local/api/screenshot.bmp`.)*

## Supported Hardware
- **Board:** `ESP32-4848S040` 4.0-inch 86-Box development panel (16 MB Quad SPI Flash, 8 MB Octal PSRAM)
- **Display:** `480x480` ST7701 16-bit RGB IPS panel (3-wire SPI init on `CS=39, SCK=48, MOSI=47`, backlight on `GPIO38`, internal SRAM DMA bounce buffer for tear-free Wi-Fi and BLE operation)
- **Touchscreen:** GT911 capacitive touch on I2C `SDA=GPIO19`, `SCL=GPIO45` (`0x5D` / `0x14`)
- **USB-to-UART:** [WCH CH340](https://www.wch-ic.com/products/CH340.html) (`115200` baud upload profile for macOS `AppleUSBCHCOM` reliability)

## Four Swipeable Screens + Critical Alerts

- **Top Bar & Pull-Down Settings Shade:** Clean top bar with location-synced clock in **12-hour (`AM / PM`, default)** or **24-hour** format and date (NTP + [Open-Meteo](https://open-meteo.com/) `utc_offset_seconds`), subtle top pull-down handle, 4-page indicator dots, one-tap screen cycle button (`FCST` / `MAP` / `TIDE` / `HOME`), and refresh button (no Wi-Fi button cluttering the main display). **Swipe down from the top** of any main screen to pull down **Settings** (choose between **Feels**, **Dark**, **OLED**, and **Light** themes, toggle **`12-HR` / `24-HR`** clock format, **Set Up Wi-Fi**, **Rotate** the display `0 / 90 / 180 / 270` degrees, toggle `F / C`, pair Bluetooth, adjust brightness, or sleep the screen), and swipe up or tap **`DONE`** to dismiss.
- **Screen 1 (Current Weather & Solar / Powerwall Highlights):**
  - City name, custom vector weather icon, large temperature readout, condition label, `H / L` and `Feels` temperature, color-coded **US AQI** pill, live **solar irradiance (`W/m2`)** pill, and a 4-column `WIND`, `HUMID`, `UV MAX`, and `SUNSET` / `SUNRISE` strip. Supports **Feels Like**, **Dark Obsidian**, **Pure Black (OLED)**, and **Warm Linen Light** themes.
  - `LIVE` vs `DEMO` status badge, `Grid OK` / `Off-Grid`, backup reserve percentage, battery capacity gauge with reserve tick mark, plain-English energy flow summary, and Hallstat's 2x2 balanced `SOLAR`, `BATTERY`, `HOUSE` (`Self %`), and `GRID` (with EV charging `kW`) tiles.
- **Screen 2 (Forecast & Conditional Precipitation Timeline):**
  - **Conditional `PRECIPITATION TIMELINE` Graph:** Automatically appears at the top of the Forecast screen whenever precipitation is active or forecast (`in` / `in/h` or `mm` / `mm/h` today total and `% max` pills, dynamic status and peak-intensity summary, 24-hour probability background bars, foreground intensity bars, smooth interpolated intensity curve, and amber `Now` marker). Automatically hides on dry days so the hourly and multi-day sections expand cleanly across the `480x480` display.
  - **`REST OF DAY` Hourly Strip:** 5 horizontal tiles starting with a highlighted `Now` card followed by the next 4 hours, displaying local time (`12-hour` or `24-hour`), vector weather icon, temperature, and precipitation probability.
  - **`NEXT DAYS` Multi-Day Outlook:** Up to 6 upcoming daily forecast rows showing 3-letter weekday, vector weather icon, conditional precipitation percentage (when `> 0%`), daily low, proportional weekly temperature range bar with a smooth sky-to-amber horizontal gradient, and daily high.
- **Screen 3 (Swipeable Static Precipitation Radar Map):**
  - Swipe horizontally anywhere across the screen (or tap the top-bar view button) to flip instantaneously to a `456x364` keyless [OpenStreetMap](https://www.openstreetmap.org/) WebMercator basemap (dark-filtered in dark themes, natural light in Warm Linen Light mode) composited in 8 MB Octal PSRAM via [PNGdec](https://github.com/bitbank2/PNGdec) with live alpha-blended [RainViewer](https://www.rainviewer.com/) Doppler precipitation radar echoes, center city pin, radar timestamp, centered `Updating...` zoom overlay, and on-screen **`[-]` / `z5..z11` (default `z10`) / `[+]`** zoom controls.
- **Screen 4 ([Tidecast](https://gettidecast.com) Coastal Tides & Tidepooling):**
  - Fetches live 72-hour High/Low tide predictions (`interval=hilo`, MLLW datum) from the keyless [NOAA CO-OPS Data API](https://api.tidesandcurrents.noaa.gov/api/dev/), automatically picking the nearest US coastal reference station (such as Pillar Point Harbor, Half Moon Bay `9414131` or San Francisco `9414290`), with optional custom 7-digit station ID override in the web portal.
  - Renders a 24-hour filled ocean wave curve interpolated with [Tidecast](https://gettidecast.com)'s `smoothStep` (`p * p * (3 - 2 * p)`), live `NOW` vertical marker, current interpolated tide height (`ft` or `m`), `Rising` / `Falling` trend badge, **Tidepooling Window** banner (`+-45 min` centered on low tides at or below your configurable threshold, default `<= 1.5 ft`), next 3 High/Low tide cards, and active coastal hazard strip.
- **Grid Outage Warnings & Critical [NOAA / NWS](https://www.weather.gov/) Weather Alerts:**
  - Monitors live Powerwall grid status (`!gridConnected`) and active [NOAA / NWS](https://www.weather.gov/) CAP alerts (`status == "Actual"` for your saved `2`-decimal coordinates).
  - Automatically wakes a sleeping display when utility power drops (`GRID OUTAGE`) or when a new `Severe` / `Extreme` weather alert arrives, illuminates a red or amber perimeter alert border, and surfaces a tappable alert banner that opens the full-screen **Alerts & Outage Detail** view (including Powerwall battery percentage, house load, and estimated backup runtime hours during an outage).
- **Bluetooth Phone Pairing & Proximity Auto-Wake ([NimBLE-Arduino](https://github.com/h2zero/NimBLE-Arduino)):**
  - Exposes a pairable BLE peripheral (`"Hallstat Panel"`) with LE Secure Connections bonding, 128-bit Identity Resolving Key (`IRK`) storage, GATT remote-control characteristics, and passive AES-128 Resolvable Private Address (`RPA`) proximity scanning while the display is asleep so walking near the dark wall panel with your paired iPhone or Android phone wakes the screen hands-free.
- **PWM Dimming, Screen Sleep, Wake-on-LAN & Wireless OTA:**
  - Smooth 5 kHz PWM backlight brightness (`15%` to `100%`), optional idle auto-sleep timer, instant tap-to-wake on the dark touchscreen, `/api/sleep` and `/api/wake` LAN endpoints, a **UDP Port 9 Wake-on-LAN Magic Packet** listener, and wireless firmware updates (`POST /api/ota`).

## Quick Flash From Prebuilt GitHub Release Binary

Download `Hallstat-ESP32S3-86Box-v1.0.1.bin` from [GitHub Releases](https://github.com/medusko/Hallstat/releases/tag/v1.0.1) and flash directly at offset `0x0` with [esptool](https://github.com/espressif/esptool) (no Arduino libraries or compiler needed):

```bash
esptool --chip esp32s3 --port /dev/cu.usbserial-210 --baud 115200 write-flash 0x0 Hallstat-ESP32S3-86Box-v1.0.1.bin
```

## Build From Source Prerequisites ([Arduino CLI](https://github.com/arduino/arduino-cli))

```bash
brew install arduino-cli esptool
arduino-cli config init
arduino-cli config add board_manager.additional_urls https://espressif.github.io/arduino-esp32/package_esp32_index.json
arduino-cli core update-index
arduino-cli core install esp32:esp32
arduino-cli lib install "GFX Library for Arduino" "ArduinoJson" "PNGdec" "NimBLE-Arduino"
```

## Compile & Flash

### First Flash Over USB-C
```bash
arduino-cli compile --export-binaries esp32/hallstat_panel
arduino-cli upload -p /dev/cu.usbserial-210 esp32/hallstat_panel
```

*(Replace `/dev/cu.usbserial-210` with your detected serial port from `arduino-cli board list`.)*

### Wireless Over-the-Air (OTA) Update Over Wi-Fi
Once this firmware is running on the panel, you can push future builds (or the `Hallstat-ESP32S3-86Box-OTA-v1.0.1.bin` release asset) over Wi-Fi without unplugging it from the wall or touching saved NVS settings:
1. Open `http://hallstat-panel.local` and upload `esp32/hallstat_panel/build/esp32.esp32.esp32s3/hallstat_panel.ino.bin` under **6. Wireless Firmware Update (OTA)**; **or**
2. Push from a terminal on the same LAN:
   ```bash
   curl -F "firmware=@esp32/hallstat_panel/build/esp32.esp32.esp32s3/hallstat_panel.ino.bin" \
     http://hallstat-panel.local/api/ota
   ```

## Setting Up Bluetooth Phone Pairing & Hands-Free Proximity Wake

Modern iPhones and Android phones rotate their Bluetooth MAC address every ~15 minutes using a cryptographic Resolvable Private Address (`RPA`). Bonding your phone once shares its 128-bit Identity Resolving Key (`IRK`) with the panel's non-volatile flash so the panel can recognize your phone across address rotations without needing an app running in the foreground:

1. **Pair Directly From iPhone or Android System Bluetooth Settings (No App Required):**
   - Open **Settings -> Bluetooth** on your iPhone (or **Settings -> Connected devices -> Pair new device** on Android).
   - Optionally swipe down from the top of the 4-inch panel and tap **`PAIR PHONE`** (or click **`Start 2-Min BLE Pairing`** at `http://hallstat-panel.local`) to refresh BLE advertising.
   - Tap **`Hallstat Panel`** under **Other Devices** on your phone and tap **`Pair`** when prompted (`"Bluetooth Pairing Request: Hallstat Panel would like to pair with your phone"`).
   - The panel exposes a passive Consumer-Control BLE HID profile (`0x1812`) so iOS and Android list it natively in system Bluetooth Settings, complete LE Secure Connections bonding, exchange your phone's 128-bit `IRK`, and auto-reconnect in the background without hiding your phone's on-screen keyboard.
2. **Optional BLE Utility App Inspection:**
   - Advanced users can also inspect or write the custom GATT characteristics below using [nRF Connect for Mobile on iOS](https://apps.apple.com/us/app/nrf-connect-for-mobile/id1054362403) or [nRF Connect for Android](https://github.com/NordicSemiconductor/Android-nRF-Connect).
3. **Tune Proximity Distance (RSSI Threshold):**
   - At `http://hallstat-panel.local` under **4. Bluetooth Phone Proximity & Alert Settings**, enable **BLE Proximity Auto-Wake** and set **BLE Wake RSSI Threshold** (default `-68 dBm`, roughly `1.5 to 3 meters`; use `-60 dBm` for close walk-up only, or `-75 dBm` for whole-hallway range).
   - Once paired, you can close the BLE app. Whenever the panel screen is asleep (via its idle sleep timer, **`SLEEP SCREEN`**, or `POST /api/sleep`), it performs short passive BLE listens every ~3.2 seconds, resolves your phone's rotating `RPA` against its stored `IRK` in hardware AES-128, and wakes the display automatically when you walk within range.
4. **Optional BLE GATT Remote Control Characteristics:**
   - **Service UUID:** `48414c4c-5354-4154-0001-000000000001`
   - **Command Characteristic (`Write`):** `48414c4c-5354-4154-0002-000000000001`
     - Write ASCII `'0'` (`0x30`) to sleep the screen, `'1'` (`0x31`) to wake, `'2'` for Highlights, `'3'` for Radar Map, `'4'` for Tidecast, `'5'` for Alerts, or `'6'` for Forecast.
   - **Live Summary Characteristic (`Read` / `Notify`):** `48414c4c-5354-4154-0003-000000000001`
     - Returns a compact text snapshot (for example, `Half Moon Bay 58F | Tide 2.4ft Rising | Solar 3.40kW | PW 88%`).

## Accessing the Panel Locally & Changing Location (Microclimates & Tides)

### 1. Opening the Local Setup Page
- **On Your Home Wi-Fi (mDNS):** Open `http://hallstat-panel.local` from any phone, tablet, or computer browser on the same local network.
- **By LAN IP Address:** **Swipe down from the top** of the 4-inch touchscreen to open **Settings** and read the panel's exact `Web: http://<panel-ip>` address, then open that URL in a browser.
- **Before Wi-Fi Is Connected (or Hotspot Mode):** Join the **`Hallstat-Panel`** Wi-Fi hotspot (or toggle **`HOTSPOT`** to `ON` from the pull-down **Settings** screen) and open `http://192.168.4.1`.

### 2. Setting Your City, Microclimate Coordinates & NOAA Tide Station
Because an [Espressif ESP32-S3](https://www.espressif.com/en/products/socs/esp32-s3) has no onboard GPS receiver and Hallstat neither uploads nearby Wi-Fi MAC addresses (BSSIDs) nor relies on ISP IP geolocation (which frequently maps coastal neighborhoods to inland regional hubs), the panel uses the saved coordinates stored in non-volatile flash:

1. Open `http://hallstat-panel.local` (or `http://<panel-ip>`).
2. Under **2. Weather Location (Open-Meteo)**:
   - Type any city, town, or coastal community (for example, `Half Moon Bay`, `El Granada`, or `Montara`) into **Search any city**, click **Find**, and tap the matching chip to populate **Display City Name**, **Latitude**, and **Longitude** automatically; **or**
   - Enter a custom **Display City Name** along with exact **Latitude** and **Longitude** values manually.
3. Under **3. Tidecast NOAA Station & Tidepooling**, leave **NOAA CO-OPS Station ID** blank to auto-select the closest US coastal reference station (for Half Moon Bay, `9414131` Pillar Point Harbor) or enter any 7-digit [NOAA CO-OPS](https://api.tidesandcurrents.noaa.gov/api/dev/) station ID, and set your preferred **Tidepooling Low-Tide Threshold (`ft`)** (default `1.5`).
4. Click **Save Settings & Refresh Panel**. The 480x480 display refreshes weather, radar, tides, and [NOAA / NWS](https://www.weather.gov/) alerts immediately without rebooting.

> **Microclimate Precision Note:** Outgoing requests to [Open-Meteo](https://open-meteo.com/) and [NOAA / NWS](https://www.weather.gov/) round coordinates to `2` decimal places (`~1.1 km`, matching Hallstat's **Approximate Location Privacy** rule), which is finer than `3 km` high-resolution coastal forecast grids such as NOAA HRRR.

You can also update settings or test alerts headlessly from a terminal on the same LAN:
```bash
# Update city, coordinates, and optional NOAA station override
curl -X POST http://hallstat-panel.local/api/save \
  --data-urlencode "cityName=Half Moon Bay" \
  -d "latitude=37.46&longitude=-122.43&tideStationId=9414131&poolThresholdFt=1.5"

# Trigger or clear a simulated Severe Weather + Outage alert test on the display
curl -X POST http://hallstat-panel.local/api/test-alert
```

## Connecting Wi-Fi & Solar / Powerwall Telemetry

1. **Directly on the 4-Inch Touchscreen:**
   **Swipe down from the top** to open **Settings** -> tap **`SET UP WI-FI`** -> select your 2.4 GHz network -> enter the password on the touch keyboard -> tap **`CONNECT`**.
2. **Captive Web Portal (Phone or Laptop Browser):**
   Join the **`Hallstat-Panel`** hotspot on first boot and open `http://192.168.4.1` (or open `http://hallstat-panel.local` once connected to your home Wi-Fi) to select Wi-Fi, configure your city or microclimate coordinates, and set your `server/hallstat_pypowerwall_proxy.py` (`:8675`) or `server/hallstat_server.py` (`:8787`) URL.
3. **USB Serial Helper Script (Hidden Password Prompt):**
   ```bash
   python3 esp32/set_wifi.py --ssid "Your_2.4GHz_SSID" --prompt-password --proxy "http://192.168.0.10:8675"
   ```
