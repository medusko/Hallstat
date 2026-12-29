#pragma once
#include <Arduino.h>

#define HALLSTAT_PANEL_VERSION "1.0.2"

static const int MAP_W = 456;
static const int MAP_H = 364;
static const int MAX_TIDE_EXTREMA = 16;
static const int MAX_NWS_ALERTS   = 4;
static const int FORECAST_REST_COUNT = 5;
static const int FORECAST_DAYS_COUNT = 6;

enum ThemeStyle : uint8_t {
  THEME_FEELS_LIKE = 0,
  THEME_OBSIDIAN   = 1,
  THEME_OLED_BLACK = 2,
  THEME_LIGHT      = 3
};

enum ScreenView : uint8_t {
  VIEW_DASHBOARD     = 0,
  VIEW_FORECAST      = 1,
  VIEW_MAP           = 2,
  VIEW_TIDECAST      = 3,
  VIEW_ALERTS        = 4,
  VIEW_SETUP_MENU    = 5,
  VIEW_WIFI_LIST     = 6,
  VIEW_WIFI_KEYBOARD = 7
};

struct AppSettings {
  char wifiSsid[64];
  char wifiPass[64];
  char cityName[40];
  float latitude;
  float longitude;
  bool useFahrenheit;
  bool use24Hour;           // false = 12-hour default, true = 24-hour
  uint8_t theme;            // ThemeStyle
  uint8_t rotation;         // 0..3
  uint8_t mapZoom;          // 5..11 (default 10)
  uint8_t brightness;       // 15..255 PWM (default 255)
  uint16_t sleepMinutes;    // 0 = Always On, else idle sleep minutes
  char proxyUrl[96];        // e.g. http://192.168.0.10:8675
  char apiToken[64];        // optional X-Hallstat-Token
  char gwHost[48];          // optional direct Powerwall Gateway IP
  char gwPass[64];          // optional direct Powerwall customer password
  char wcHost[48];          // optional Wall Connector IP
  char tideStationId[16];   // empty = auto-nearest NOAA station, or 7-digit ID (e.g. 9414131)
  float poolThresholdFt;    // Tidecast tidepooling threshold in ft (default 1.5)
  bool bleWakeEnabled;      // Wake sleeping display when bonded phone approaches
  int8_t bleWakeRssi;       // RSSI threshold in dBm (e.g. -68)
  bool alertAutoWake;       // Auto-wake sleeping display on grid outage or Severe/Extreme alert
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
  char sunrise[8];          // "07:20"
  char sunset[8];           // "16:56"
  int32_t utcOffsetSec;
  unsigned long updatedMs;
};

struct HourlyForecastPoint {
  bool isNow;
  uint8_t hour;
  float temp;
  uint8_t prob;
  float precipMm;
  int16_t weatherCode;
  bool isDay;
};

struct DailyForecastPoint {
  char dayName[6];          // e.g. "Sat", "Sun", "Mon"
  int16_t weatherCode;
  uint8_t prob;
  float lowTemp;
  float highTemp;
  float precipSumMm;
};

struct ForecastSnapshot {
  bool valid;
  bool showPrecipGraph;
  bool activeNow;
  uint8_t fetchedHour;
  float todayTotalMm;
  uint8_t todayMaxProb;
  float peakMm;
  uint8_t peakHour;
  uint8_t peakProbHour;
  HourlyForecastPoint today24[24];
  HourlyForecastPoint restOfDay[FORECAST_REST_COUNT];
  int restCount;
  DailyForecastPoint nextDays[FORECAST_DAYS_COUNT];
  int daysCount;
  unsigned long updatedMs;
};

struct EnergySnapshot {
  bool live;
  float batteryPct;
  float reservePct;
  float solarKw;
  float batteryKw;          // negative = charging, positive = discharging
  float houseKw;
  float gridKw;             // negative = exporting, positive = importing
  float evKw;
  int selfPoweredPct;
  bool gridConnected;
  char summary[56];
  char sourceLabel[24];
  unsigned long updatedMs;
};

struct MapSnapshot {
  bool ready;
  bool loading;
  uint8_t zoom;
  float centerLat;
  float centerLon;
  bool hasEchoes;
  char radarTimeStr[16];
  unsigned long updatedMs;
};

struct TideExtremum {
  int64_t epochUtc;
  float heightFt;
  bool isHigh;
};

struct TideSnapshot {
  bool valid;
  char stationId[12];
  char stationName[32];
  int count;
  TideExtremum pts[MAX_TIDE_EXTREMA];
  float currentHeightFt;
  bool rising;
  bool hasPoolWindow;
  char poolWindowStr[44];   // e.g. "Pool 18:45-20:15 (-0.7ft)"
  unsigned long updatedMs;
};

enum AlertSeverity : uint8_t {
  SEV_NONE     = 0,
  SEV_ADVISORY = 1,
  SEV_MODERATE = 2,
  SEV_SEVERE   = 3,
  SEV_EXTREME  = 4
};

struct HazardItem {
  uint8_t severity;         // AlertSeverity
  char event[36];           // e.g. "Flood Watch"
  char headline[96];        // Compact NWS headline
};

struct AlertSnapshot {
  int nwsCount;
  uint8_t maxSeverity;
  HazardItem items[MAX_NWS_ALERTS];
  bool gridOutage;
  bool testSimActive;
  unsigned long testSimExpiresMs;
  bool borderDismissed;
  uint32_t alertSignature;  // Hash of active alerts to detect brand-new severe alerts
  unsigned long updatedMs;
};

struct WifiScanItem {
  char ssid[36];
  int32_t rssi;
  bool open;
};
