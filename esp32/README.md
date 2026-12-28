# Hallstat ESP32-S3 86-Box Wall Panel

Compact **Highlights Edition** of **Hallstat** built for 4-inch `480x480` square [Espressif ESP32-S3](https://www.espressif.com/en/products/socs/esp32-s3) smart wall-switch panels (`ESP32-4848S040` / Guition 86-Box).

## Supported Hardware
- **Board:** `ESP32-4848S040` 4.0-inch 86-Box development panel (16 MB Quad SPI Flash, 8 MB Octal PSRAM)
- **Display:** `480x480` ST7701 16-bit RGB IPS panel (3-wire SPI init on `CS=39, SCK=48, MOSI=47`, backlight on `GPIO38`, internal SRAM DMA bounce buffer for tear-free Wi-Fi operation)
- **Touchscreen:** GT911 capacitive touch on I2C `SDA=GPIO19`, `SCL=GPIO45` (`0x5D` / `0x14`)
- **USB-to-UART:** [WCH CH340](https://www.wch-ic.com/products/CH340.html) (`115200` baud upload profile for macOS `AppleUSBCHCOM` reliability)

## What It Displays
- **Top Bar:** Location-synced clock and date (NTP + [Open-Meteo](https://open-meteo.com/) `utc_offset_seconds`), one-tap refresh button, and Wi-Fi / Setup indicator.
- **Current Weather Highlights Card:** City name, custom vector weather icon, large temperature readout, condition label, `H / L` and `Feels` temperature, color-coded **US AQI** pill, live **solar irradiance (`W/m2`)** pill, and a 4-column `WIND`, `HUMID`, `UV MAX`, and `SUNSET` / `SUNRISE` strip. Supports **Feels Like**, **Dark Obsidian**, and **Pure Black (OLED)** themes.
- **Solar & Powerwall Highlights Card:** `LIVE` vs `DEMO` status badge, `Grid OK` / `Off-Grid`, backup reserve percentage, battery capacity gauge with reserve tick mark, plain-English energy flow summary, and Hallstat's 2x2 balanced `SOLAR`, `BATTERY`, `HOUSE` (`Self %`), and `GRID` (with EV charging `kW`) tiles.

## Quick Flash From Prebuilt GitHub Release Binary

Download `Hallstat-ESP32S3-86Box-v1.0.0-rc.6.bin` from [GitHub Releases](https://github.com/medusko/Hallstat/releases) and flash directly at offset `0x0` with [esptool](https://github.com/espressif/esptool) (no Arduino libraries or compiler needed):

```bash
esptool --chip esp32s3 --port /dev/cu.usbserial-210 --baud 115200 write-flash 0x0 Hallstat-ESP32S3-86Box-v1.0.0-rc.6.bin
```

## Build From Source Prerequisites ([Arduino CLI](https://github.com/arduino/arduino-cli))

```bash
brew install arduino-cli esptool
arduino-cli config init
arduino-cli config add board_manager.additional_urls https://espressif.github.io/arduino-esp32/package_esp32_index.json
arduino-cli core update-index
arduino-cli core install esp32:esp32
arduino-cli lib install "GFX Library for Arduino" "ArduinoJson"
```

## Compile & Flash

```bash
arduino-cli compile esp32/hallstat_panel
arduino-cli upload -p /dev/cu.usbserial-210 esp32/hallstat_panel
```

*(Replace `/dev/cu.usbserial-210` with your detected serial port from `arduino-cli board list`.)*

## Accessing the Panel Locally & Changing Location (Microclimates)

### 1. Opening the Local Setup Page
- **On Your Home Wi-Fi (mDNS):** Open `http://hallstat-panel.local` from any phone, tablet, or computer browser on the same local network.
- **By LAN IP Address:** Tap **`WIFI`** in the top-right corner of the 4-inch touchscreen to read the panel's exact `Web UI: http://<panel-ip>` address, then open that URL in a browser.
- **Before Wi-Fi Is Connected (or Hotspot Mode):** Join the **`Hallstat-Panel`** Wi-Fi hotspot (or toggle **`SETUP HOTSPOT`** to `ON` from the touchscreen `SETUP` menu) and open `http://192.168.4.1`.

### 2. Setting Your City or Microclimate Coordinates
Because an [Espressif ESP32-S3](https://www.espressif.com/en/products/socs/esp32-s3) has no onboard GPS receiver and Hallstat neither uploads nearby Wi-Fi MAC addresses (BSSIDs) nor relies on ISP IP geolocation (which frequently maps coastal neighborhoods to inland regional hubs), the panel uses the saved coordinates stored in non-volatile flash:

1. Open `http://hallstat-panel.local` (or `http://<panel-ip>`).
2. Under **2. Weather Location (Open-Meteo)**:
   - Type any city, town, or coastal community (for example, `Half Moon Bay`, `El Granada`, or `Montara`) into **Search any city**, click **Find**, and tap the matching chip to populate **Display City Name**, **Latitude**, and **Longitude** automatically; **or**
   - Enter a custom **Display City Name** along with exact **Latitude** and **Longitude** values manually.
3. Choose **Fahrenheit** or **Celsius** and your preferred **Theme** (`Feels Like Sky`, `Dark Obsidian`, or `Pure Black OLED`), then click **Save Settings & Refresh Panel**. The 480x480 display refreshes immediately without rebooting.

> **Microclimate Precision Note:** Outgoing requests to [Open-Meteo](https://open-meteo.com/) round coordinates to `2` decimal places (`~1.1 km`, matching Hallstat's **Approximate Location Privacy** rule), which is finer than `3 km` high-resolution coastal forecast grids such as NOAA HRRR.

You can also update the location headlessly from a terminal on the same LAN:
```bash
curl -X POST http://hallstat-panel.local/api/save \
  --data-urlencode "cityName=Half Moon Bay" \
  -d "latitude=37.46&longitude=-122.43"
```

## Connecting Wi-Fi & Solar / Powerwall Telemetry

1. **Directly on the 4-Inch Touchscreen:**
   Tap **`SETUP`** (top right) -> **`CONNECT WI-FI ON SCREEN`** -> select your 2.4 GHz network -> enter the password on the touch keyboard -> tap **`CONNECT`**.
2. **Captive Web Portal (Phone or Laptop Browser):**
   Join the **`Hallstat-Panel`** hotspot on first boot and open `http://192.168.4.1` (or open `http://hallstat-panel.local` once connected to your home Wi-Fi) to select Wi-Fi, configure your city or microclimate coordinates, and set your `server/hallstat_pypowerwall_proxy.py` (`:8675`) or `server/hallstat_server.py` (`:8787`) URL.
3. **USB Serial Helper Script (Hidden Password Prompt):**
   ```bash
   python3 esp32/set_wifi.py --ssid "Your_2.4GHz_SSID" --prompt-password --proxy "http://192.168.0.10:8675"
   ```
