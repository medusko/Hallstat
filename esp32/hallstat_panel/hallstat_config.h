#pragma once
#include <Arduino.h>

#define HALLSTAT_PANEL_VERSION "1.0.0-rc.6"

enum ThemeStyle : uint8_t {
  THEME_FEELS_LIKE = 0,
  THEME_OBSIDIAN   = 1,
  THEME_OLED_BLACK = 2
};

enum ScreenView : uint8_t {
  VIEW_DASHBOARD     = 0,
  VIEW_SETUP_MENU    = 1,
  VIEW_WIFI_LIST     = 2,
  VIEW_WIFI_KEYBOARD = 3
};

struct AppSettings {
  char wifiSsid[64];
  char wifiPass[64];
  char cityName[40];
  float latitude;
  float longitude;
  bool useFahrenheit;
  uint8_t theme;       // ThemeStyle
  uint8_t rotation;    // 0..3
  char proxyUrl[96];   // e.g. http://192.168.0.10:8675 or :8787
  char apiToken[64];   // optional X-Hallstat-Token
  char gwHost[48];     // optional direct Powerwall Gateway IP
  char gwPass[64];     // optional direct Powerwall customer password
  char wcHost[48];     // optional Wall Connector IP
};

struct WeatherSnapshot {
  bool valid;
  float temp;
  float feelsLike;
  float highTemp;
  float lowTemp;
  int humidity;
  int weatherCode;
  bool isDay;
  float windSpeed;
  int windDirDeg;
  float solarWm2;
  float uvMax;
  int usAqi;
  char sunrise[8];     // "07:20"
  char sunset[8];      // "16:56"
  int32_t utcOffsetSec;
  unsigned long updatedMs;
};

struct EnergySnapshot {
  bool live;           // true = real Powerwall/proxy telemetry, false = demo preview
  float batteryPct;    // 0..100
  float reservePct;    // 0..100
  float solarKw;       // >= 0
  float batteryKw;     // negative = charging, positive = discharging (Tesla convention)
  float houseKw;       // >= 0
  float gridKw;        // negative = exporting, positive = importing
  float evKw;          // >= 0
  int selfPoweredPct;  // 0..100
  bool gridConnected;
  char summary[56];
  char sourceLabel[24];
  unsigned long updatedMs;
};

struct WifiScanItem {
  char ssid[36];
  int32_t rssi;
  bool open;
};
