#include <Arduino.h>
#include <WiFi.h>
#include <WebServer.h>
#include <DNSServer.h>
#include <ESPmDNS.h>
#include <HTTPClient.h>
#include <NetworkClientSecure.h>
#include <Preferences.h>
#include <Wire.h>
#include <time.h>
#include <ArduinoJson.h>
#include <Arduino_GFX_Library.h>

#include "hallstat_config.h"
#include "web_portal.h"

// ---------------- Hardware Pins: ESP32-4848S040 86-Box ----------------
static const int PIN_LCD_BL = 38;
static const int PIN_TP_SDA = 19;
static const int PIN_TP_SCL = 45;

Arduino_DataBus *bus = new Arduino_SWSPI(
    GFX_NOT_DEFINED /* DC */, 39 /* CS */,
    48 /* SCK */, 47 /* MOSI */, GFX_NOT_DEFINED /* MISO */);

Arduino_ESP32RGBPanel *rgbpanel = new Arduino_ESP32RGBPanel(
    18 /* DE */, 17 /* VSYNC */, 16 /* HSYNC */, 21 /* PCLK */,
    11 /* R0 */, 12 /* R1 */, 13 /* R2 */, 14 /* R3 */, 0 /* R4 */,
    8 /* G0 */, 20 /* G1 */, 3 /* G2 */, 46 /* G3 */, 9 /* G4 */, 10 /* G5 */,
    4 /* B0 */, 5 /* B1 */, 6 /* B2 */, 7 /* B3 */, 15 /* B4 */,
    1 /* hsync_polarity */, 10 /* hsync_front_porch */, 8 /* hsync_pulse_width */, 50 /* hsync_back_porch */,
    1 /* vsync_polarity */, 10 /* vsync_front_porch */, 8 /* vsync_pulse_width */, 20 /* vsync_back_porch */,
    0 /* pclk_active_neg */, 12000000 /* prefer_speed */, false /* useBigEndian */,
    0 /* de_idle_high */, 0 /* pclk_idle_high */, 480 * 10 /* bounce_buffer_size_px */);

Arduino_RGB_Display *gfx = new Arduino_RGB_Display(
    480 /* width */, 480 /* height */, rgbpanel, 0 /* rotation */, true /* auto_flush */,
    bus, GFX_NOT_DEFINED /* RST */, st7701_type9_init_operations, sizeof(st7701_type9_init_operations));

// ---------------- RGB565 Palette (Medusko Hallstat Design System) ----------------
static const uint16_t C_WHITE    = 0xFFFF;
static const uint16_t C_MUTED    = 0x9CF3; // Slate 400
static const uint16_t C_SKY      = 0x3DFF; // #38BDF8
static const uint16_t C_GREEN    = 0x366D; // #34D399 Hallstat Emerald
static const uint16_t C_GREEN_BG = 0x0A26; // Dark emerald pill bg
static const uint16_t C_AMBER    = 0xFD60; // #FBBF24 Hallstat Solar Amber
static const uint16_t C_AMBER_BG = 0x2941; // Dark amber pill bg
static const uint16_t C_PURPLE   = 0xC43F; // #C084FC Hallstat Grid Purple
static const uint16_t C_RED      = 0xF986; // #F87171 Alert Red
static const uint16_t C_RED_BG   = 0x3082;

struct ThemePalette {
  uint16_t bg;
  uint16_t topBar;
  uint16_t wxCard;
  uint16_t wxBorder;
  uint16_t pwCard;
  uint16_t pwBorder;
  uint16_t tileBg;
};

// ---------------- Shared State & Synchronization ----------------
SemaphoreHandle_t stateMutex = nullptr;
Preferences prefs;
WebServer server(80);
DNSServer dnsServer;

AppSettings gSettings;
WeatherSnapshot gWeather;
EnergySnapshot gEnergy;

WifiScanItem gScanList[10];
int gScanCount = 0;
unsigned long gLastScanMs = 0;

volatile bool gUiDirty = true;
volatile bool gForceRefresh = true;
volatile bool gWifiReconnectReq = false;
volatile bool gScanReq = false;
volatile bool gManualApEnabled = false;
volatile bool gApActive = false;
volatile bool gWifiConnected = false;
volatile bool gWifiConnecting = false;
volatile uint8_t gLastWifiReason = 0;
char gWifiStatusMsg[48] = "Not connected";
char gLanIp[24] = "0.0.0.0";
char gConnectedSsid[40] = "";

// Host-bound Gateway token + 5-minute login backoff after HTTP 401/403/429
char gGwToken[256] = "";
char gGwTokenHost[48] = "";
unsigned long gGwLoginBlockedUntilMs = 0;

// ---------------- UI View & Touch State (Core 1 only) ----------------
ScreenView currentView = VIEW_DASHBOARD;
uint8_t gt911Addr = 0x5D;
bool touchReady = false;
bool wasTouching = false;
unsigned long lastTapMs = 0;
int lastRenderedMinute = -1;

// On-screen Wi-Fi setup state
char pendingSsid[64] = "";
char typedPass[64] = "";
uint8_t kbLayer = 0; // 0 = lower, 1 = upper, 2 = symbols

static const char KB_LAYOUT[3][4][10] = {
  {
    {'1','2','3','4','5','6','7','8','9','0'},
    {'q','w','e','r','t','y','u','i','o','p'},
    {'a','s','d','f','g','h','j','k','l','-'},
    {'z','x','c','v','b','n','m','.','_','@'}
  },
  {
    {'!','@','#','$','%','^','&','*','(',')'},
    {'Q','W','E','R','T','Y','U','I','O','P'},
    {'A','S','D','F','G','H','J','K','L','+'},
    {'Z','X','C','V','B','N','M','?','/',':'}
  },
  {
    {'1','2','3','4','5','6','7','8','9','0'},
    {'~','`','|','\\','{','}','[',']','<','>'},
    {';','\'','"',',','.','/','?','!','=','+'},
    {'-','_','@','#','$','%','^','&','*','='}
  }
};

// ---------------- LAN Host & URL Security Validators (SECURITY.md) ----------------
bool hasUnsafeHostChars(const String &s) {
  for (size_t i = 0; i < s.length(); i++) {
    char c = s[i];
    if (c <= ' ' || c == '@' || c == '\\' || c == '?' || c == '#' || c == '/') {
      return true;
    }
  }
  return false;
}

bool isAllowedPrivateLanHost(const String &rawHostPort) {
  if (rawHostPort.length() == 0 || hasUnsafeHostChars(rawHostPort)) return false;
  String host = rawHostPort;
  host.toLowerCase();
  int colon = host.indexOf(':');
  if (colon >= 0) {
    String portStr = host.substring(colon + 1);
    if (portStr.length() == 0) return false;
    for (size_t i = 0; i < portStr.length(); i++) {
      if (!isDigit(portStr[i])) return false;
    }
    long port = portStr.toInt();
    if (port < 1 || port > 65535) return false;
    host = host.substring(0, colon);
  }
  if (host.length() == 0) return false;
  if (host == "localhost") return true;
  if (host.endsWith(".local") && host.length() > 6) {
    for (size_t i = 0; i < host.length(); i++) {
      char c = host[i];
      if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '.')) {
        return false;
      }
    }
    return true;
  }

  IPAddress ip;
  if (!ip.fromString(host)) return false;
  uint8_t a = ip[0], b = ip[1];
  if (a == 127 || a == 10) return true;
  if (a == 192 && b == 168) return true;
  if (a == 172 && b >= 16 && b <= 31) return true;
  return false;
}

bool validateProxyBaseUrl(const char* rawUrl, String &outCleanBase, bool &outIsHttps) {
  if (!rawUrl || rawUrl[0] == '\0') return false;
  String u = String(rawUrl);
  u.trim();
  while (u.endsWith("/")) u.remove(u.length() - 1);
  if (u.length() == 0) return false;

  // Reject embedded credentials, query strings, fragments, or whitespace
  for (size_t i = 0; i < u.length(); i++) {
    char c = u[i];
    if (c <= ' ' || c == '@' || c == '\\' || c == '?' || c == '#') return false;
  }

  String lower = u;
  lower.toLowerCase();
  int schemeEnd = 0;
  if (lower.startsWith("https://")) {
    outIsHttps = true;
    schemeEnd = 8;
  } else if (lower.startsWith("http://")) {
    outIsHttps = false;
    schemeEnd = 7;
  } else {
    return false;
  }

  String rest = u.substring(schemeEnd);
  int slash = rest.indexOf('/');
  String hostPort = (slash >= 0) ? rest.substring(0, slash) : rest;
  if (hostPort.length() == 0) return false;

  // Plain http:// is restricted strictly to private LAN / .local hosts
  if (!outIsHttps && !isAllowedPrivateLanHost(hostPort)) {
    return false;
  }
  outCleanBase = u;
  return true;
}

// ---------------- Persistent Settings (NVS) ----------------
void loadSettings() {
  prefs.begin("hallstat", true);
  String ssid  = prefs.getString("ssid", "");
  String pass  = prefs.getString("pass", "");
  String city  = prefs.getString("city", "San Francisco");
  gSettings.latitude      = prefs.getFloat("lat", 37.77f);
  gSettings.longitude     = prefs.getFloat("lon", -122.42f);
  gSettings.useFahrenheit = prefs.getBool("unitF", true);
  gSettings.theme         = prefs.getUChar("theme", THEME_FEELS_LIKE);
  gSettings.rotation      = prefs.getUChar("rot", 0) % 4;
  String proxy = prefs.getString("proxy", "");
  String token = prefs.getString("token", "");
  String gwH   = prefs.getString("gwHost", "");
  String gwP   = prefs.getString("gwPass", "");
  String wcH   = prefs.getString("wcHost", "");
  prefs.end();

  strlcpy(gSettings.wifiSsid, ssid.c_str(),  sizeof(gSettings.wifiSsid));
  strlcpy(gSettings.wifiPass, pass.c_str(),  sizeof(gSettings.wifiPass));
  strlcpy(gSettings.cityName, city.c_str(),  sizeof(gSettings.cityName));
  strlcpy(gSettings.proxyUrl, proxy.c_str(), sizeof(gSettings.proxyUrl));
  strlcpy(gSettings.apiToken, token.c_str(), sizeof(gSettings.apiToken));
  strlcpy(gSettings.gwHost,   gwH.c_str(),   sizeof(gSettings.gwHost));
  strlcpy(gSettings.gwPass,   gwP.c_str(),   sizeof(gSettings.gwPass));
  strlcpy(gSettings.wcHost,   wcH.c_str(),   sizeof(gSettings.wcHost));
}

void saveSettings(const AppSettings &s) {
  prefs.begin("hallstat", false);
  prefs.putString("ssid",  s.wifiSsid);
  prefs.putString("pass",  s.wifiPass);
  prefs.putString("city",  s.cityName);
  prefs.putFloat("lat",    s.latitude);
  prefs.putFloat("lon",    s.longitude);
  prefs.putBool("unitF",   s.useFahrenheit);
  prefs.putUChar("theme",  s.theme);
  prefs.putUChar("rot",    s.rotation);
  prefs.putString("proxy", s.proxyUrl);
  prefs.putString("token", s.apiToken);
  prefs.putString("gwHost",s.gwHost);
  prefs.putString("gwPass",s.gwPass);
  prefs.putString("wcHost",s.wcHost);
  prefs.end();
}

void initDefaultSnapshots() {
  memset(&gWeather, 0, sizeof(gWeather));
  gWeather.valid = false;
  gWeather.temp = 58.0f;
  gWeather.feelsLike = 56.0f;
  gWeather.highTemp = 62.0f;
  gWeather.lowTemp = 46.0f;
  gWeather.humidity = 68;
  gWeather.weatherCode = 1;
  gWeather.isDay = true;
  gWeather.windSpeed = 5.0f;
  gWeather.windDirDeg = 315;
  gWeather.solarWm2 = 420.0f;
  gWeather.uvMax = 3.0f;
  gWeather.usAqi = 36;
  strlcpy(gWeather.sunrise, "07:20", sizeof(gWeather.sunrise));
  strlcpy(gWeather.sunset,  "16:56", sizeof(gWeather.sunset));
  gWeather.utcOffsetSec = -28800;

  memset(&gEnergy, 0, sizeof(gEnergy));
  gEnergy.live = false;
  gEnergy.batteryPct = 88.0f;
  gEnergy.reservePct = 20.0f;
  gEnergy.solarKw = 4.18f;
  gEnergy.batteryKw = -1.24f;
  gEnergy.houseKw = 2.43f;
  gEnergy.gridKw = -0.51f;
  gEnergy.evKw = 0.0f;
  gEnergy.selfPoweredPct = 100;
  gEnergy.gridConnected = true;
  strlcpy(gEnergy.summary, "Solar charging +1.24kW", sizeof(gEnergy.summary));
  strlcpy(gEnergy.sourceLabel, "DEMO", sizeof(gEnergy.sourceLabel));
}

// ---------------- GT911 Touch Driver ----------------
bool gt911Read(uint8_t addr, uint16_t reg, uint8_t *buf, size_t len) {
  Wire.beginTransmission(addr);
  Wire.write((uint8_t)(reg >> 8));
  Wire.write((uint8_t)(reg & 0xFF));
  if (Wire.endTransmission(true) != 0) return false;
  if (Wire.requestFrom((int)addr, (int)len) != len) return false;
  for (size_t i = 0; i < len; i++) buf[i] = Wire.read();
  return true;
}

void gt911WriteByte(uint8_t addr, uint16_t reg, uint8_t val) {
  Wire.beginTransmission(addr);
  Wire.write((uint8_t)(reg >> 8));
  Wire.write((uint8_t)(reg & 0xFF));
  Wire.write(val);
  Wire.endTransmission(true);
}

void initTouch() {
  Wire.begin(PIN_TP_SDA, PIN_TP_SCL, 400000);
  delay(25);
  const uint8_t addrs[2] = {0x5D, 0x14};
  uint8_t pid[4] = {0};
  for (int i = 0; i < 2; i++) {
    if (gt911Read(addrs[i], 0x8140, pid, 4)) {
      if (pid[0] == '9' && pid[1] == '1' && pid[2] == '1') {
        gt911Addr = addrs[i];
        touchReady = true;
        break;
      }
      if (!touchReady) {
        gt911Addr = addrs[i];
        touchReady = true;
      }
    }
  }
  if (touchReady) {
    gt911WriteByte(gt911Addr, 0x814E, 0x00);
    Serial.printf("[Touch] GT911 ready at 0x%02X\n", gt911Addr);
  }
}

bool pollTouch(int16_t &xOut, int16_t &yOut, uint8_t rot) {
  if (!touchReady) return false;
  uint8_t st = 0;
  if (!gt911Read(gt911Addr, 0x814E, &st, 1) || ((st & 0x80) == 0)) return false;
  uint8_t pts = st & 0x0F;
  uint8_t d[4] = {0};
  bool ok = (pts > 0 && pts <= 5) && gt911Read(gt911Addr, 0x8150, d, 4);
  gt911WriteByte(gt911Addr, 0x814E, 0x00);
  if (!ok) return false;

  int16_t rx = constrain((int16_t)(d[0] | ((uint16_t)d[1] << 8)), 0, 479);
  int16_t ry = constrain((int16_t)(d[2] | ((uint16_t)d[3] << 8)), 0, 479);
  switch (rot % 4) {
    case 0: xOut = rx;       yOut = ry;       break;
    case 1: xOut = ry;       yOut = 479 - rx; break;
    case 2: xOut = 479 - rx; yOut = 479 - ry; break;
    case 3: xOut = 479 - ry; yOut = rx;       break;
  }
  return true;
}

// ---------------- Weather & Energy Formatting Helpers ----------------
const char* weatherCodeLabel(int code, bool isDay) {
  switch (code) {
    case 0:  return isDay ? "Clear Sky" : "Clear Night";
    case 1:  return "Mostly Clear";
    case 2:  return "Partly Cloudy";
    case 3:  return "Overcast";
    case 45:
    case 48: return "Foggy";
    case 51:
    case 53:
    case 55: return "Drizzle";
    case 61:
    case 63: return "Rain";
    case 65: return "Heavy Rain";
    case 71:
    case 73:
    case 75:
    case 77: return "Snow";
    case 80:
    case 81:
    case 82: return "Showers";
    case 95:
    case 96:
    case 99: return "Thunderstorm";
    default: return "Cloudy";
  }
}

const char* windCardinal(int deg) {
  static const char* DIRS[8] = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
  int idx = ((deg % 360 + 360) % 360 + 22) / 45;
  return DIRS[idx % 8];
}

ThemePalette getPalette(uint8_t theme, int wxCode, bool isDay) {
  if (theme == THEME_OLED_BLACK) {
    return {0x0000, 0x0000, 0x0841, 0x2124, 0x0841, 0x2124, 0x1082};
  }
  if (theme == THEME_OBSIDIAN) {
    return {0x0862, 0x10A3, 0x10E4, 0x2987, 0x10C3, 0x2987, 0x1925};
  }
  uint16_t wxBg = 0x1945;
  uint16_t wxBd = 0x3A6A;
  if (!isDay) {
    wxBg = 0x10C5; wxBd = 0x39CE;
  } else if (wxCode <= 1) {
    wxBg = 0x2123; wxBd = 0x7B65;
  } else if (wxCode >= 95) {
    wxBg = 0x20C5; wxBd = 0x5A0D;
  } else if ((wxCode >= 51 && wxCode <= 67) || (wxCode >= 80 && wxCode <= 82)) {
    wxBg = 0x1146; wxBd = 0x2B50;
  } else if (wxCode >= 71 && wxCode <= 86) {
    wxBg = 0x19A7; wxBd = 0x4C53;
  }
  return {0x0862, wxBg, wxBg, wxBd, 0x10C3, 0x2987, 0x1925};
}

void computeEnergySummary(EnergySnapshot &e) {
  if (!e.gridConnected) {
    strlcpy(e.summary, "Off-grid backup active", sizeof(e.summary));
  } else if (e.batteryKw < -0.10f && e.solarKw > 0.20f) {
    snprintf(e.summary, sizeof(e.summary), "Solar charging +%.2fkW", fabsf(e.batteryKw));
  } else if (e.batteryKw < -0.10f) {
    snprintf(e.summary, sizeof(e.summary), "Grid charging +%.2fkW", fabsf(e.batteryKw));
  } else if (e.batteryKw > 0.10f) {
    snprintf(e.summary, sizeof(e.summary), "Powering home %.2fkW", e.batteryKw);
  } else if (e.gridKw < -0.10f) {
    snprintf(e.summary, sizeof(e.summary), "Exporting solar %.2fkW", fabsf(e.gridKw));
  } else if (e.solarKw > 0.20f) {
    snprintf(e.summary, sizeof(e.summary), "Solar powering %.2fkW", e.solarKw);
  } else {
    strlcpy(e.summary, "Holding backup reserve", sizeof(e.summary));
  }

  if (e.houseKw > 0.05f) {
    float imp = (e.gridKw > 0.0f) ? e.gridKw : 0.0f;
    int sp = (int)roundf((1.0f - (imp / e.houseKw)) * 100.0f);
    e.selfPoweredPct = constrain(sp, 0, 100);
  } else {
    e.selfPoweredPct = 100;
  }
}

// ---------------- Network Fetching (Core 0 Only) ----------------
bool fetchOpenMeteo(const AppSettings &cfg, WeatherSnapshot &outWx) {
  // Hallstat Approximate Location Privacy (~1 km): round to 2 decimal places
  float lat = roundf(cfg.latitude * 100.0f) / 100.0f;
  float lon = roundf(cfg.longitude * 100.0f) / 100.0f;
  const char* tUnit = cfg.useFahrenheit ? "fahrenheit" : "celsius";
  const char* wUnit = cfg.useFahrenheit ? "mph" : "kmh";

  char url[380];
  snprintf(url, sizeof(url),
           "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
           "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m,wind_direction_10m,shortwave_radiation"
           "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max"
           "&temperature_unit=%s&wind_speed_unit=%s&timezone=auto&forecast_days=1",
           lat, lon, tUnit, wUnit);

  NetworkClientSecure client;
  client.setInsecure();
  HTTPClient http;
  http.setTimeout(7000);
  http.setFollowRedirects(HTTPC_DISABLE_FOLLOW_REDIRECTS);
  http.setUserAgent("Hallstat-ESP32S3/1.0");

  if (!http.begin(client, url)) return false;
  int code = http.GET();
  if (code != 200) {
    http.end();
    return false;
  }
  String payload = http.getString();
  http.end();

  JsonDocument doc;
  if (deserializeJson(doc, payload)) return false;

  JsonObject cur = doc["current"];
  JsonObject dly = doc["daily"];
  if (cur.isNull()) return false;

  outWx.valid        = true;
  outWx.temp         = cur["temperature_2m"] | 0.0f;
  outWx.feelsLike    = cur["apparent_temperature"] | outWx.temp;
  outWx.humidity     = cur["relative_humidity_2m"] | 0;
  outWx.isDay        = (cur["is_day"] | 1) == 1;
  outWx.weatherCode  = cur["weather_code"] | 0;
  outWx.windSpeed    = cur["wind_speed_10m"] | 0.0f;
  outWx.windDirDeg   = cur["wind_direction_10m"] | 0;
  outWx.solarWm2     = cur["shortwave_radiation"] | 0.0f;
  outWx.utcOffsetSec = doc["utc_offset_seconds"] | -28800;

  if (!dly.isNull()) {
    outWx.highTemp = dly["temperature_2m_max"][0] | outWx.temp;
    outWx.lowTemp  = dly["temperature_2m_min"][0] | outWx.temp;
    outWx.uvMax    = dly["uv_index_max"][0] | 0.0f;
    const char* sr = dly["sunrise"][0] | "";
    const char* ss = dly["sunset"][0]  | "";
    const char* tSr = strchr(sr, 'T');
    const char* tSs = strchr(ss, 'T');
    if (tSr && strlen(tSr + 1) >= 5) strlcpy(outWx.sunrise, tSr + 1, 6);
    if (tSs && strlen(tSs + 1) >= 5) strlcpy(outWx.sunset,  tSs + 1, 6);
  }

  char aqiUrl[200];
  snprintf(aqiUrl, sizeof(aqiUrl),
           "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.2f&longitude=%.2f&current=us_aqi&timezone=auto",
           lat, lon);
  HTTPClient aqiHttp;
  aqiHttp.setTimeout(5000);
  aqiHttp.setFollowRedirects(HTTPC_DISABLE_FOLLOW_REDIRECTS);
  if (aqiHttp.begin(client, aqiUrl)) {
    if (aqiHttp.GET() == 200) {
      JsonDocument aqiDoc;
      if (!deserializeJson(aqiDoc, aqiHttp.getString())) {
        outWx.usAqi = aqiDoc["current"]["us_aqi"] | -1;
      }
    }
    aqiHttp.end();
  }
  outWx.updatedMs = millis();
  return true;
}

bool parsePowerwallSnapshotJson(const JsonDocument &doc, EnergySnapshot &outE, const char* srcLabel) {
  JsonVariantConst soe = doc["soe"];
  JsonVariantConst agg = doc["aggregates"];
  if (soe.isNull() || agg.isNull()) return false;

  outE.live = true;
  outE.batteryPct = constrain((float)(soe["percentage"] | 0.0f), 0.0f, 100.0f);
  outE.gridKw     = ((float)(agg["site"]["instant_power"] | 0.0f)) / 1000.0f;
  outE.batteryKw  = ((float)(agg["battery"]["instant_power"] | 0.0f)) / 1000.0f;
  outE.houseKw    = max(0.0f, ((float)(agg["load"]["instant_power"] | 0.0f)) / 1000.0f);
  outE.solarKw    = max(0.0f, ((float)(agg["solar"]["instant_power"] | 0.0f)) / 1000.0f);

  const char* gs = doc["grid_status"]["grid_status"] | "SystemGridConnected";
  String gsLower = String(gs);
  gsLower.toLowerCase();
  outE.gridConnected = (gsLower.indexOf("island") < 0);

  outE.reservePct = constrain((float)(doc["operation"]["backup_reserve_percent"] | 20.0f), 0.0f, 100.0f);
  strlcpy(outE.sourceLabel, srcLabel, sizeof(outE.sourceLabel));
  computeEnergySummary(outE);
  outE.updatedMs = millis();
  return true;
}

void fetchWallConnectorPower(const char* wcHost, EnergySnapshot &outE) {
  if (!wcHost || wcHost[0] == '\0') return;
  String hostStr = String(wcHost);
  hostStr.trim();
  if (!isAllowedPrivateLanHost(hostStr)) return;

  HTTPClient http;
  http.setTimeout(3000);
  http.setFollowRedirects(HTTPC_DISABLE_FOLLOW_REDIRECTS);
  String url = "http://" + hostStr + "/api/1/vitals";
  if (!http.begin(url)) return;
  if (http.GET() == 200) {
    JsonDocument doc;
    if (!deserializeJson(doc, http.getString())) {
      float amps = doc["vehicle_current_a"] | 0.0f;
      float volts = doc["grid_v"] | 240.0f;
      bool conn = doc["vehicle_connected"] | false;
      outE.evKw = (conn && amps > 0.4f) ? (amps * volts / 1000.0f) : 0.0f;
    }
  }
  http.end();
}

bool fetchEnergyFromProxy(const AppSettings &cfg, EnergySnapshot &outE) {
  String base;
  bool isHttps = false;
  if (!validateProxyBaseUrl(cfg.proxyUrl, base, isHttps)) return false;

  String statusUrl = base + "/api/powerwall/status";
  HTTPClient http;
  http.setTimeout(5000);
  http.setFollowRedirects(HTTPC_DISABLE_FOLLOW_REDIRECTS);

  NetworkClientSecure secClient;
  bool begun = false;
  if (isHttps) {
    secClient.setInsecure();
    begun = http.begin(secClient, statusUrl);
  } else {
    begun = http.begin(statusUrl);
  }
  if (!begun) return false;

  http.addHeader("X-Hallstat", "1");
  if (cfg.apiToken[0] != '\0') {
    http.addHeader("X-Hallstat-Token", cfg.apiToken);
  }
  if (cfg.gwHost[0] != '\0' && isAllowedPrivateLanHost(String(cfg.gwHost))) {
    http.addHeader("X-Powerwall-Host", cfg.gwHost);
  }

  int code = http.GET();
  if (code != 200) {
    http.end();
    return false;
  }
  String body = http.getString();
  http.end();

  JsonDocument doc;
  if (deserializeJson(doc, body)) return false;
  if (!parsePowerwallSnapshotJson(doc, outE, "LIVE")) return false;

  fetchWallConnectorPower(cfg.wcHost, outE);
  return true;
}

bool fetchEnergyDirectGateway(const AppSettings &cfg, EnergySnapshot &outE) {
  if (cfg.gwHost[0] == '\0') return false;
  String hostStr = String(cfg.gwHost);
  hostStr.trim();
  if (!isAllowedPrivateLanHost(hostStr)) return false;

  // Enforce host-bound token isolation
  if (strcmp(gGwTokenHost, hostStr.c_str()) != 0) {
    gGwToken[0] = '\0';
    strlcpy(gGwTokenHost, hostStr.c_str(), sizeof(gGwTokenHost));
  }

  NetworkClientSecure client;
  client.setInsecure();

  if (gGwToken[0] == '\0' && cfg.gwPass[0] != '\0') {
    if (gGwLoginBlockedUntilMs != 0 && (long)(millis() - gGwLoginBlockedUntilMs) < 0) {
      return false; // 5-minute backoff active after rejected password
    }
    HTTPClient loginHttp;
    loginHttp.setTimeout(5000);
    loginHttp.setFollowRedirects(HTTPC_DISABLE_FOLLOW_REDIRECTS);
    String loginUrl = "https://" + hostStr + "/api/login/Basic";
    if (loginHttp.begin(client, loginUrl)) {
      loginHttp.addHeader("Content-Type", "application/json");
      JsonDocument reqDoc;
      reqDoc["username"] = "customer";
      reqDoc["email"] = "owner@local";
      reqDoc["password"] = cfg.gwPass;
      String reqBody;
      serializeJson(reqDoc, reqBody);
      int lc = loginHttp.POST(reqBody);
      if (lc == 200) {
        JsonDocument respDoc;
        if (!deserializeJson(respDoc, loginHttp.getString())) {
          const char* tok = respDoc["token"] | "";
          strlcpy(gGwToken, tok, sizeof(gGwToken));
          gGwLoginBlockedUntilMs = 0;
        }
      } else if (lc == 401 || lc == 403 || lc == 429) {
        gGwLoginBlockedUntilMs = millis() + 300000UL;
      }
      loginHttp.end();
    }
  }

  auto gwGet = [&](const char* path, JsonDocument &outDoc) -> bool {
    HTTPClient h;
    h.setTimeout(4500);
    h.setFollowRedirects(HTTPC_DISABLE_FOLLOW_REDIRECTS);
    String u = "https://" + hostStr + String(path);
    if (!h.begin(client, u)) return false;
    if (gGwToken[0] != '\0') {
      h.addHeader("Authorization", String("Bearer ") + gGwToken);
      h.addHeader("Cookie", String("AuthCookie=") + gGwToken);
    }
    int c = h.GET();
    if (c == 401 || c == 403) {
      gGwToken[0] = '\0';
      h.end();
      return false;
    }
    if (c != 200) {
      h.end();
      return false;
    }
    bool ok = !deserializeJson(outDoc, h.getString());
    h.end();
    return ok;
  };

  JsonDocument soeDoc, aggDoc, gridDoc, opDoc;
  if (!gwGet("/api/system_status/soe", soeDoc)) return false;
  if (!gwGet("/api/meters/aggregates", aggDoc)) return false;
  gwGet("/api/system_status/grid_status", gridDoc);
  gwGet("/api/operation", opDoc);

  JsonDocument combined;
  combined["soe"] = soeDoc;
  combined["aggregates"] = aggDoc;
  combined["grid_status"] = gridDoc;
  combined["operation"] = opDoc;
  if (!parsePowerwallSnapshotJson(combined, outE, "LIVE LAN")) return false;

  fetchWallConnectorPower(cfg.wcHost, outE);
  return true;
}

const char* wifiReasonText(uint8_t r) {
  switch (r) {
    case 0:   return "Idle";
    case 2:
    case 15:
    case 202:
    case 203:
    case 204: return "Auth failed (check password)";
    case 201: return "Network out of range";
    case 205: return "Association failed";
    default:  return "Connection retry needed";
  }
}

void onWifiEvent(WiFiEvent_t event, WiFiEventInfo_t info) {
  if (event == ARDUINO_EVENT_WIFI_STA_DISCONNECTED) {
    uint8_t r = info.wifi_sta_disconnected.reason;
    gLastWifiReason = r;
    Serial.printf("[Wi-Fi Event] STA disconnected, reason=%u (%s)\n", r, wifiReasonText(r));
  }
}

void runWifiScanOnCore0() {
  if (WiFi.status() != WL_CONNECTED) {
    WiFi.setAutoReconnect(false);
    WiFi.disconnect(false, false);
    vTaskDelay(pdMS_TO_TICKS(150));
  }

  int n = WiFi.scanNetworks(false, false);
  if (n < 0) {
    if (WiFi.status() != WL_CONNECTED) {
      WiFi.disconnect(false, false);
    }
    vTaskDelay(pdMS_TO_TICKS(250));
    n = WiFi.scanNetworks(false, false);
  }

  Serial.printf("[Wi-Fi] Scan finished: %d networks raw\n", n);
  if (n > 0) {
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    gScanCount = 0;
    for (int i = 0; i < n && gScanCount < 10; i++) {
      String s = WiFi.SSID(i);
      if (s.length() == 0) continue;
      bool dup = false;
      for (int k = 0; k < gScanCount; k++) {
        if (s.equals(gScanList[k].ssid)) { dup = true; break; }
      }
      if (dup) continue;
      strlcpy(gScanList[gScanCount].ssid, s.c_str(), sizeof(gScanList[0].ssid));
      gScanList[gScanCount].rssi = WiFi.RSSI(i);
      gScanList[gScanCount].open = (WiFi.encryptionType(i) == WIFI_AUTH_OPEN);
      gScanCount++;
    }
    gLastScanMs = millis();
    xSemaphoreGive(stateMutex);
  }
  WiFi.scanDelete();
  gUiDirty = true;
}

void ensureSoftApState(bool wantAp) {
  if (wantAp && !gApActive) {
    WiFi.mode(WIFI_AP_STA);
    WiFi.setSleep(false);
    WiFi.setTxPower(WIFI_POWER_15dBm);
    WiFi.softAP("Hallstat-Panel");
    vTaskDelay(pdMS_TO_TICKS(100));
    dnsServer.start(53, "*", WiFi.softAPIP());
    gApActive = true;
    Serial.printf("[Wi-Fi] Setup Hotspot 'Hallstat-Panel' active at http://%s\n",
                  WiFi.softAPIP().toString().c_str());
    gUiDirty = true;
  } else if (!wantAp && gApActive) {
    dnsServer.stop();
    WiFi.softAPdisconnect(true);
    WiFi.mode(WIFI_STA);
    WiFi.setSleep(false);
    WiFi.setTxPower(WIFI_POWER_15dBm);
    gApActive = false;
    Serial.println("[Wi-Fi] Setup Hotspot stopped (dedicated STA radio).");
    gUiDirty = true;
  }
}

void networkTask(void *param) {
  unsigned long lastWxFetch = 0;
  unsigned long lastEnergyFetch = 0;
  unsigned long lastAutoRetryMs = 0;
  bool ntpConfigured = false;

  runWifiScanOnCore0();
  gWifiReconnectReq = true;

  for (;;) {
    AppSettings cfg;
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    cfg = gSettings;
    xSemaphoreGive(stateMutex);

    if (gScanReq) {
      gScanReq = false;
      runWifiScanOnCore0();
    }

    if (gWifiReconnectReq) {
      gWifiReconnectReq = false;
      lastAutoRetryMs = millis();

      if (cfg.wifiSsid[0] != '\0') {
        gWifiConnecting = true;
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        snprintf(gWifiStatusMsg, sizeof(gWifiStatusMsg), "Connecting: %s", cfg.wifiSsid);
        xSemaphoreGive(stateMutex);
        gUiDirty = true;

        vTaskDelay(pdMS_TO_TICKS(350));
        ensureSoftApState(false);

        WiFi.mode(WIFI_STA);
        WiFi.setSleep(false);
        WiFi.setTxPower(WIFI_POWER_15dBm);
        WiFi.setScanMethod(WIFI_ALL_CHANNEL_SCAN);
        WiFi.setSortMethod(WIFI_CONNECT_AP_BY_SIGNAL);
        WiFi.setMinSecurity(WIFI_AUTH_WPA_PSK);
        WiFi.setAutoReconnect(false);
        WiFi.disconnect(false, false);
        vTaskDelay(pdMS_TO_TICKS(150));

        gLastWifiReason = 0;
        Serial.printf("[Wi-Fi] Connecting to '%s' (15dBm, strongest-AP)...\n", cfg.wifiSsid);
        WiFi.begin(cfg.wifiSsid, cfg.wifiPass);

        unsigned long t0 = millis();
        while (WiFi.status() != WL_CONNECTED && (millis() - t0) < 12000) {
          vTaskDelay(pdMS_TO_TICKS(250));
          if ((millis() - t0) > 5000 && (gLastWifiReason == 15 || gLastWifiReason == 202 || gLastWifiReason == 204)) {
            break;
          }
        }

        if (WiFi.status() != WL_CONNECTED && gLastWifiReason != 15 && gLastWifiReason != 202 && gLastWifiReason != 204) {
          Serial.println("[Wi-Fi] Retrying handshake at 11dBm TX power...");
          WiFi.disconnect(false, false);
          vTaskDelay(pdMS_TO_TICKS(150));
          WiFi.setTxPower(WIFI_POWER_11dBm);
          WiFi.begin(cfg.wifiSsid, cfg.wifiPass);
          unsigned long t1 = millis();
          while (WiFi.status() != WL_CONNECTED && (millis() - t1) < 10000) {
            vTaskDelay(pdMS_TO_TICKS(250));
          }
        }
        gWifiConnecting = false;
      }

      if (WiFi.status() == WL_CONNECTED) {
        WiFi.setAutoReconnect(true);
        gWifiConnected = true;
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        strlcpy(gLanIp, WiFi.localIP().toString().c_str(), sizeof(gLanIp));
        strlcpy(gConnectedSsid, WiFi.SSID().c_str(), sizeof(gConnectedSsid));
        snprintf(gWifiStatusMsg, sizeof(gWifiStatusMsg), "Connected (%s)", gLanIp);
        xSemaphoreGive(stateMutex);

        if (!gManualApEnabled) {
          ensureSoftApState(false);
        }
        if (!ntpConfigured) {
          configTime(0, 0, "pool.ntp.org", "time.cloudflare.com");
          MDNS.begin("hallstat-panel");
          ntpConfigured = true;
        }
        Serial.printf("[Wi-Fi] Connected! SSID='%s' IP=%s RSSI=%ddBm (http://hallstat-panel.local)\n",
                      gConnectedSsid, gLanIp, WiFi.RSSI());
        gForceRefresh = true;
        gUiDirty = true;
      } else {
        WiFi.setAutoReconnect(false);
        WiFi.disconnect(false, false);
        vTaskDelay(pdMS_TO_TICKS(100));
        gWifiConnected = false;
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        if (cfg.wifiSsid[0] == '\0') {
          strlcpy(gWifiStatusMsg, "No Wi-Fi configured yet", sizeof(gWifiStatusMsg));
        } else {
          snprintf(gWifiStatusMsg, sizeof(gWifiStatusMsg), "Failed: %s", wifiReasonText(gLastWifiReason));
        }
        xSemaphoreGive(stateMutex);
        Serial.printf("[Wi-Fi] Connection failed (%s). Stopping STA loop so scan stays active.\n",
                      wifiReasonText(gLastWifiReason));
        ensureSoftApState(true);
        gUiDirty = true;
      }
    }

    if (!gWifiConnected && !gWifiConnecting && cfg.wifiSsid[0] != '\0' &&
        currentView == VIEW_DASHBOARD &&
        gLastWifiReason != 15 && gLastWifiReason != 202 && gLastWifiReason != 204 &&
        (millis() - lastAutoRetryMs > 90000UL)) {
      gWifiReconnectReq = true;
    }

    if (gManualApEnabled && !gApActive) {
      ensureSoftApState(true);
    } else if (!gManualApEnabled && gApActive && (WiFi.status() == WL_CONNECTED)) {
      ensureSoftApState(false);
    }

    bool nowConn = (WiFi.status() == WL_CONNECTED);
    if (nowConn != gWifiConnected) {
      gWifiConnected = nowConn;
      if (nowConn) {
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        strlcpy(gLanIp, WiFi.localIP().toString().c_str(), sizeof(gLanIp));
        strlcpy(gConnectedSsid, WiFi.SSID().c_str(), sizeof(gConnectedSsid));
        xSemaphoreGive(stateMutex);
        if (!ntpConfigured) {
          configTime(0, 0, "pool.ntp.org", "time.cloudflare.com");
          MDNS.begin("hallstat-panel");
          ntpConfigured = true;
        }
        gForceRefresh = true;
      }
      gUiDirty = true;
    }

    if (nowConn) {
      unsigned long now = millis();
      bool doWx = gForceRefresh || (lastWxFetch == 0) || (now - lastWxFetch >= 300000UL);
      bool doEn = gForceRefresh || (lastEnergyFetch == 0) || (now - lastEnergyFetch >= 15000UL);
      gForceRefresh = false;

      if (doWx) {
        WeatherSnapshot tmpWx;
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        tmpWx = gWeather;
        xSemaphoreGive(stateMutex);

        if (fetchOpenMeteo(cfg, tmpWx)) {
          xSemaphoreTake(stateMutex, portMAX_DELAY);
          gWeather = tmpWx;
          xSemaphoreGive(stateMutex);
          lastWxFetch = millis();
          Serial.printf("[Weather] %s: %.1f deg, %s, Solar %.0f W/m2, AQI %d\n",
                        cfg.cityName, tmpWx.temp,
                        weatherCodeLabel(tmpWx.weatherCode, tmpWx.isDay),
                        tmpWx.solarWm2, tmpWx.usAqi);
          gUiDirty = true;
        } else {
          lastWxFetch = millis() - 270000UL;
        }
      }

      if (doEn) {
        EnergySnapshot tmpEn;
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        tmpEn = gEnergy;
        xSemaphoreGive(stateMutex);

        bool gotLive = fetchEnergyFromProxy(cfg, tmpEn);
        if (!gotLive) {
          gotLive = fetchEnergyDirectGateway(cfg, tmpEn);
        }
        if (gotLive) {
          xSemaphoreTake(stateMutex, portMAX_DELAY);
          gEnergy = tmpEn;
          xSemaphoreGive(stateMutex);
          Serial.printf("[Energy] LIVE Battery %.0f%% | Solar %.2fkW | Home %.2fkW | Grid %.2fkW\n",
                        tmpEn.batteryPct, tmpEn.solarKw, tmpEn.houseKw, tmpEn.gridKw);
          gUiDirty = true;
        } else {
          xSemaphoreTake(stateMutex, portMAX_DELAY);
          if (gEnergy.live) {
            gEnergy.live = false;
            strlcpy(gEnergy.sourceLabel, "OFFLINE", sizeof(gEnergy.sourceLabel));
            gUiDirty = true;
          }
          xSemaphoreGive(stateMutex);
        }
        lastEnergyFetch = millis();
      }
    }

    vTaskDelay(pdMS_TO_TICKS(200));
  }
}

// ---------------- Web Configuration Portal (Core 1) ----------------
void addSecurityHeaders() {
  server.sendHeader("Cache-Control", "no-store");
  server.sendHeader("X-Content-Type-Options", "nosniff");
  server.sendHeader("Referrer-Policy", "no-referrer");
}

void setupWebServer() {
  auto sendPortal = []() {
    addSecurityHeaders();
    server.send_P(200, "text/html", HALLSTAT_PORTAL_HTML);
  };

  server.on("/", HTTP_GET, sendPortal);
  server.on("/generate_204", HTTP_GET, sendPortal);
  server.on("/hotspot-detect.html", HTTP_GET, sendPortal);
  server.on("/ncsi.txt", HTTP_GET, sendPortal);

  server.on("/api/status", HTTP_GET, []() {
    addSecurityHeaders();
    JsonDocument doc;
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    doc["wifiConnected"] = (bool)gWifiConnected;
    doc["connectedSsid"] = gConnectedSsid;
    doc["ip"]            = gLanIp;
    doc["wifiSsid"]      = gSettings.wifiSsid;
    doc["cityName"]      = gSettings.cityName;
    doc["latitude"]      = gSettings.latitude;
    doc["longitude"]     = gSettings.longitude;
    doc["useFahrenheit"] = gSettings.useFahrenheit;
    doc["theme"]         = gSettings.theme;
    doc["proxyUrl"]      = gSettings.proxyUrl;
    doc["gwHost"]        = gSettings.gwHost;
    doc["wcHost"]        = gSettings.wcHost;
    doc["energySource"]  = gEnergy.sourceLabel;
    xSemaphoreGive(stateMutex);
    String out;
    serializeJson(doc, out);
    server.send(200, "application/json", out);
  });

  server.on("/api/scan", HTTP_GET, []() {
    addSecurityHeaders();
    if (gScanCount == 0 || (millis() - gLastScanMs > 20000UL)) {
      gScanReq = true;
      unsigned long t0 = millis();
      while (gScanReq && (millis() - t0 < 4500)) {
        delay(40);
      }
    }
    JsonDocument doc;
    JsonArray arr = doc.to<JsonArray>();
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    for (int i = 0; i < gScanCount; i++) {
      JsonObject o = arr.add<JsonObject>();
      o["ssid"] = gScanList[i].ssid;
      o["rssi"] = gScanList[i].rssi;
      o["open"] = gScanList[i].open;
    }
    xSemaphoreGive(stateMutex);
    String out;
    serializeJson(doc, out);
    server.send(200, "application/json", out);
  });

  server.on("/api/save", HTTP_POST, []() {
    addSecurityHeaders();
    AppSettings updated;
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    updated = gSettings;
    xSemaphoreGive(stateMutex);

    bool wifiChanged = false;
    if (server.hasArg("wifiSsid")) {
      String s = server.arg("wifiSsid");
      s.trim();
      if (!s.equals(updated.wifiSsid)) wifiChanged = true;
      strlcpy(updated.wifiSsid, s.c_str(), sizeof(updated.wifiSsid));
    }
    if (server.hasArg("wifiPass")) {
      String p = server.arg("wifiPass");
      if (p.length() > 0) {
        strlcpy(updated.wifiPass, p.c_str(), sizeof(updated.wifiPass));
        wifiChanged = true;
      }
    }
    if (server.hasArg("cityName")) {
      String c = server.arg("cityName");
      c.trim();
      if (c.length() > 0) strlcpy(updated.cityName, c.c_str(), sizeof(updated.cityName));
    }
    if (server.hasArg("latitude") && server.arg("latitude").length() > 0) {
      updated.latitude = constrain(server.arg("latitude").toFloat(), -90.0f, 90.0f);
    }
    if (server.hasArg("longitude") && server.arg("longitude").length() > 0) {
      updated.longitude = constrain(server.arg("longitude").toFloat(), -180.0f, 180.0f);
    }
    if (server.hasArg("unit")) {
      updated.useFahrenheit = !server.arg("unit").equalsIgnoreCase("C");
    }
    if (server.hasArg("theme")) {
      updated.theme = constrain(server.arg("theme").toInt(), 0, 2);
    }
    if (server.hasArg("proxyUrl")) {
      String u = server.arg("proxyUrl");
      u.trim();
      if (u.length() == 0) {
        updated.proxyUrl[0] = '\0';
      } else {
        String cleanBase;
        bool isHttps = false;
        if (!validateProxyBaseUrl(u.c_str(), cleanBase, isHttps)) {
          server.send(400, "application/json",
                      "{\"ok\":false,\"message\":\"Invalid Proxy URL (http:// is allowed for private LAN hosts only).\"}");
          return;
        }
        strlcpy(updated.proxyUrl, cleanBase.c_str(), sizeof(updated.proxyUrl));
      }
    }
    if (server.hasArg("apiToken") && server.arg("apiToken").length() > 0) {
      strlcpy(updated.apiToken, server.arg("apiToken").c_str(), sizeof(updated.apiToken));
    }
    if (server.hasArg("gwHost")) {
      String h = server.arg("gwHost");
      h.trim();
      if (h.length() > 0 && !isAllowedPrivateLanHost(h)) {
        server.send(400, "application/json",
                    "{\"ok\":false,\"message\":\"Gateway IP must be a private RFC 1918 LAN address or .local host.\"}");
        return;
      }
      strlcpy(updated.gwHost, h.c_str(), sizeof(updated.gwHost));
      gGwToken[0] = '\0';
      gGwLoginBlockedUntilMs = 0;
    }
    if (server.hasArg("gwPass") && server.arg("gwPass").length() > 0) {
      strlcpy(updated.gwPass, server.arg("gwPass").c_str(), sizeof(updated.gwPass));
      gGwToken[0] = '\0';
      gGwLoginBlockedUntilMs = 0;
    }
    if (server.hasArg("wcHost")) {
      String w = server.arg("wcHost");
      w.trim();
      if (w.length() > 0 && !isAllowedPrivateLanHost(w)) {
        server.send(400, "application/json",
                    "{\"ok\":false,\"message\":\"Wall Connector IP must be a private RFC 1918 LAN address or .local host.\"}");
        return;
      }
      strlcpy(updated.wcHost, w.c_str(), sizeof(updated.wcHost));
    }

    saveSettings(updated);
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    gSettings = updated;
    xSemaphoreGive(stateMutex);

    if (wifiChanged) {
      gManualApEnabled = false;
      gWifiReconnectReq = true;
    } else {
      gForceRefresh = true;
    }
    currentView = VIEW_DASHBOARD;
    gUiDirty = true;

    server.send(200, "application/json",
                "{\"ok\":true,\"message\":\"Settings saved! Refreshing Hallstat display...\"}");
  });

  server.onNotFound(sendPortal);
  server.begin();
}

// ---------------- Vector Icons & UI Primitives (Core 1) ----------------
void drawBtn(int x, int y, int w, int h, uint16_t fill, uint16_t border, const char* label, uint16_t textCol = C_WHITE, uint8_t textSz = 2) {
  gfx->fillRoundRect(x, y, w, h, 8, fill);
  gfx->drawRoundRect(x, y, w, h, 8, border);
  gfx->setTextSize(textSz);
  gfx->setTextColor(textCol);
  int charW = 6 * textSz;
  int charH = 8 * textSz;
  int tx = x + (w - (int)strlen(label) * charW) / 2;
  int ty = y + (h - charH) / 2;
  gfx->setCursor(max(x + 4, tx), ty);
  gfx->print(label);
}

void drawSunIcon(int cx, int cy, int r, uint16_t col) {
  gfx->fillCircle(cx, cy, r, col);
  for (int a = 0; a < 8; a++) {
    static const int8_t dx[8] = { 0,  7, 10,  7,  0, -7,-10, -7};
    static const int8_t dy[8] = {-10,-7,  0,  7, 10,  7,  0, -7};
    int x0 = cx + dx[a] * (r + 3) / 10;
    int y0 = cy + dy[a] * (r + 3) / 10;
    int x1 = cx + dx[a] * (r + 8) / 10;
    int y1 = cy + dy[a] * (r + 8) / 10;
    gfx->drawLine(x0, y0, x1, y1, col);
  }
}

void drawCloudShape(int cx, int cy, uint16_t col) {
  gfx->fillCircle(cx - 10, cy + 3, 9, col);
  gfx->fillCircle(cx + 1,  cy - 3, 12, col);
  gfx->fillCircle(cx + 13, cy + 4, 8, col);
  gfx->fillRoundRect(cx - 16, cy + 3, 36, 10, 4, col);
}

void drawWeatherIcon(int cx, int cy, int code, bool isDay, uint16_t cardBg) {
  if (code <= 1) {
    if (isDay) {
      drawSunIcon(cx, cy, 12, C_AMBER);
    } else {
      gfx->fillCircle(cx, cy, 13, 0xCE7F);
      gfx->fillCircle(cx + 6, cy - 4, 11, cardBg);
    }
  } else if (code == 2) {
    drawSunIcon(cx - 8, cy - 6, 8, C_AMBER);
    drawCloudShape(cx + 3, cy + 3, 0xDEFB);
  } else if (code <= 48) {
    drawCloudShape(cx, cy, 0xBDF7);
  } else if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) {
    drawCloudShape(cx, cy - 4, 0x9CF3);
    for (int i = -1; i <= 1; i++) {
      gfx->drawLine(cx + i * 9, cy + 12, cx + i * 9 - 3, cy + 19, C_SKY);
      gfx->drawLine(cx + i * 9 + 1, cy + 12, cx + i * 9 - 2, cy + 19, C_SKY);
    }
  } else if (code >= 95) {
    drawCloudShape(cx, cy - 5, 0x8430);
    gfx->fillTriangle(cx + 2, cy + 8, cx - 5, cy + 16, cx + 1, cy + 16, C_AMBER);
    gfx->fillTriangle(cx - 1, cy + 15, cx + 5, cy + 15, cx - 3, cy + 23, C_AMBER);
  } else {
    drawCloudShape(cx, cy - 4, 0xE73C);
    gfx->fillCircle(cx - 8, cy + 15, 2, C_WHITE);
    gfx->fillCircle(cx,     cy + 17, 2, C_WHITE);
    gfx->fillCircle(cx + 8, cy + 15, 2, C_WHITE);
  }
}

void drawBoltIcon(int x, int y, uint16_t col) {
  gfx->fillTriangle(x + 8, y, x + 1, y + 9, x + 7, y + 9, col);
  gfx->fillTriangle(x + 5, y + 8, x + 11, y + 8, x + 3, y + 17, col);
}

void drawBatteryIcon(int x, int y, float pct, uint16_t col) {
  gfx->fillRect(x + 5, y, 8, 3, C_MUTED);
  gfx->drawRoundRect(x, y + 3, 18, 24, 3, C_WHITE);
  int fillH = (int)roundf(constrain(pct, 0.0f, 100.0f) * 18.0f / 100.0f);
  if (fillH > 0) {
    gfx->fillRect(x + 3, y + 24 - fillH, 12, fillH, col);
  }
}

void drawDegreeSymbol(int x, int y, int r, uint16_t col) {
  gfx->drawCircle(x, y, r, col);
  if (r >= 4) gfx->drawCircle(x, y, r - 1, col);
}

bool getLocationClock(int32_t utcOffsetSec, char* timeBuf, size_t timeLen, char* dateBuf, size_t dateLen, int &minuteOut) {
  time_t nowUtc = time(nullptr);
  if (nowUtc < 1700000000L) {
    strlcpy(timeBuf, "--:--", timeLen);
    strlcpy(dateBuf, "Syncing clock", dateLen);
    minuteOut = -1;
    return false;
  }
  time_t localTs = nowUtc + utcOffsetSec;
  struct tm lt;
  gmtime_r(&localTs, &lt);
  static const char* WDAYS[7] = {"Sun","Mon","Tue","Wed","Thu","Fri","Sat"};
  static const char* MONS[12] = {"Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"};
  snprintf(timeBuf, timeLen, "%02d:%02d", lt.tm_hour, lt.tm_min);
  snprintf(dateBuf, dateLen, "%s, %s %d", WDAYS[lt.tm_wday % 7], MONS[lt.tm_mon % 12], lt.tm_mday);
  minuteOut = lt.tm_min;
  return true;
}

// ---------------- Render View 0: Hallstat Highlights Dashboard ----------------
void renderDashboard(const AppSettings &cfg, const WeatherSnapshot &wx, const EnergySnapshot &en) {
  ThemePalette pal = getPalette(cfg.theme, wx.weatherCode, wx.isDay);
  gfx->fillScreen(pal.bg);

  // 1. Top Bar (0..46)
  gfx->fillRect(0, 0, 480, 46, pal.topBar);
  gfx->drawFastHLine(0, 46, 480, pal.wxBorder);

  char timeStr[12], dateStr[24];
  int curMin = -1;
  bool clockOk = getLocationClock(wx.utcOffsetSec, timeStr, sizeof(timeStr), dateStr, sizeof(dateStr), curMin);
  lastRenderedMinute = curMin;

  gfx->setTextSize(3);
  gfx->setTextColor(C_WHITE);
  gfx->setCursor(12, 11);
  gfx->print(timeStr);

  gfx->setTextSize(2);
  if (!gWifiConnected) {
    gfx->setTextColor(C_AMBER);
    gfx->setCursor(112, 15);
    gfx->print("Tap SETUP -> Wi-Fi");
  } else {
    gfx->setTextColor(C_MUTED);
    gfx->setCursor(114, 15);
    gfx->print(clockOk ? dateStr : gConnectedSsid);
  }

  drawBtn(336, 6, 44, 34, pal.tileBg, pal.wxBorder, "R", C_SKY, 2);
  if (gWifiConnected) {
    drawBtn(386, 6, 84, 34, C_GREEN_BG, C_GREEN, "WIFI", C_GREEN, 2);
  } else {
    drawBtn(386, 6, 84, 34, C_AMBER_BG, C_AMBER, "SETUP", C_AMBER, 2);
  }

  // 2. Weather Highlights Card (10, 52, 460, 174)
  gfx->fillRoundRect(10, 52, 460, 174, 12, pal.wxCard);
  gfx->drawRoundRect(10, 52, 460, 174, 12, pal.wxBorder);

  size_t cityLen = strlen(cfg.cityName);
  uint8_t citySz = (cityLen <= 11) ? 3 : 2;
  gfx->setTextSize(citySz);
  gfx->setTextColor(C_WHITE);
  gfx->setCursor(24, (citySz == 3) ? 64 : 68);
  char cityTrim[18];
  strlcpy(cityTrim, cfg.cityName, sizeof(cityTrim));
  gfx->print(cityTrim);

  gfx->setTextSize(2);
  gfx->setTextColor(C_MUTED);
  gfx->setCursor(24, 96);
  char hlBuf[32];
  snprintf(hlBuf, sizeof(hlBuf), "H:%d L:%d  Feels %d",
           (int)roundf(wx.highTemp), (int)roundf(wx.lowTemp), (int)roundf(wx.feelsLike));
  gfx->print(hlBuf);

  int aqi = wx.usAqi;
  uint16_t aqiCol = (aqi <= 50) ? C_GREEN : (aqi <= 100) ? C_AMBER : C_RED;
  uint16_t aqiBg  = (aqi <= 50) ? C_GREEN_BG : (aqi <= 100) ? C_AMBER_BG : C_RED_BG;
  char aqiLbl[16];
  if (aqi >= 0 && wx.valid) snprintf(aqiLbl, sizeof(aqiLbl), "AQI %d", aqi);
  else strlcpy(aqiLbl, "AQI --", sizeof(aqiLbl));
  gfx->fillRoundRect(24, 124, 92, 26, 12, aqiBg);
  gfx->drawRoundRect(24, 124, 92, 26, 12, aqiCol);
  gfx->setTextSize(2);
  gfx->setTextColor(aqiCol);
  gfx->setCursor(34, 130);
  gfx->print(aqiLbl);

  gfx->fillRoundRect(124, 124, 134, 26, 12, C_AMBER_BG);
  gfx->drawRoundRect(124, 124, 134, 26, 12, C_AMBER);
  gfx->fillCircle(138, 137, 5, C_AMBER);
  gfx->setTextSize(2);
  gfx->setTextColor(C_AMBER);
  gfx->setCursor(150, 130);
  char radBuf[16];
  snprintf(radBuf, sizeof(radBuf), "%dW/m2", (int)roundf(wx.solarWm2));
  gfx->print(radBuf);

  drawWeatherIcon(300, 92, wx.weatherCode, wx.isDay, pal.wxCard);

  char tempDigits[10];
  snprintf(tempDigits, sizeof(tempDigits), "%d", (int)roundf(wx.temp));
  int tDigitsLen = strlen(tempDigits);
  int tempW = tDigitsLen * 30;
  int tempX = 444 - tempW;
  gfx->setTextSize(5);
  gfx->setTextColor(C_WHITE);
  gfx->setCursor(tempX, 66);
  gfx->print(tempDigits);
  drawDegreeSymbol(tempX + tempW + 7, 73, 5, C_WHITE);

  const char* condStr = wx.valid ? weatherCodeLabel(wx.weatherCode, wx.isDay)
                                 : (gWifiConnected ? "Fetching live..." : "Preview (No WiFi)");
  int condW = strlen(condStr) * 12;
  gfx->setTextSize(2);
  gfx->setTextColor(wx.valid ? C_WHITE : C_AMBER);
  gfx->setCursor(max(264, 454 - condW), 130);
  gfx->print(condStr);

  gfx->drawFastHLine(24, 160, 432, pal.wxBorder);

  auto drawMetricCol = [&](int x, const char* title, const char* val) {
    gfx->setTextSize(1);
    gfx->setTextColor(C_MUTED);
    gfx->setCursor(x, 168);
    gfx->print(title);
    gfx->setTextSize(2);
    gfx->setTextColor(C_WHITE);
    gfx->setCursor(x, 182);
    gfx->print(val);
  };

  char windVal[20], humVal[12], uvVal[12];
  snprintf(windVal, sizeof(windVal), "%d%s %s",
           (int)roundf(wx.windSpeed), cfg.useFahrenheit ? "mph" : "kmh", windCardinal(wx.windDirDeg));
  snprintf(humVal, sizeof(humVal), "%d%%", wx.humidity);
  snprintf(uvVal, sizeof(uvVal), "%.1f", wx.uvMax);

  drawMetricCol(24,  "WIND",   windVal);
  drawMetricCol(162, "HUMID",  humVal);
  drawMetricCol(258, "UV MAX", uvVal);
  drawMetricCol(356, wx.isDay ? "SUNSET" : "SUNRISE", wx.isDay ? wx.sunset : wx.sunrise);

  // 3. Solar & Powerwall Highlights Card (10, 234, 460, 236)
  gfx->fillRoundRect(10, 234, 460, 236, 12, pal.pwCard);
  gfx->drawRoundRect(10, 234, 460, 236, 12, pal.pwBorder);

  drawBoltIcon(22, 243, C_GREEN);
  gfx->setTextSize(2);
  gfx->setTextColor(C_GREEN);
  gfx->setCursor(40, 244);
  gfx->print("SOLAR & POWERWALL");

  uint16_t srcCol = en.live ? C_GREEN : C_AMBER;
  uint16_t srcBg  = en.live ? C_GREEN_BG : C_AMBER_BG;
  const char* srcTxt = en.live ? "LIVE" : "DEMO";
  gfx->fillRoundRect(256, 242, 54, 20, 8, srcBg);
  gfx->drawRoundRect(256, 242, 54, 20, 8, srcCol);
  gfx->setTextSize(1);
  gfx->setTextColor(srcCol);
  gfx->setCursor(271, 248);
  gfx->print(srcTxt);

  gfx->setTextSize(1);
  gfx->setTextColor(en.gridConnected ? C_GREEN : C_RED);
  gfx->setCursor(320, 248);
  gfx->print(en.gridConnected ? "Grid OK" : "Off-Grid");

  gfx->setTextColor(C_MUTED);
  gfx->setCursor(386, 248);
  gfx->printf("Res %d%%", (int)roundf(en.reservePct));

  uint16_t batCol = (en.batteryPct <= en.reservePct) ? C_AMBER : C_GREEN;
  drawBatteryIcon(24, 268, en.batteryPct, batCol);

  gfx->setTextSize(3);
  gfx->setTextColor(C_WHITE);
  gfx->setCursor(50, 271);
  gfx->printf("%d%%", (int)roundf(en.batteryPct));

  gfx->setTextSize(2);
  gfx->setTextColor(C_MUTED);
  gfx->setCursor(134, 275);
  char sumTrim[28];
  strlcpy(sumTrim, en.summary, sizeof(sumTrim));
  gfx->print(sumTrim);

  const int barX = 22, barY = 302, barW = 436, barH = 10;
  gfx->fillRoundRect(barX, barY, barW, barH, 5, pal.tileBg);
  int fillW = (int)roundf(constrain(en.batteryPct, 0.0f, 100.0f) * barW / 100.0f);
  if (fillW > 4) {
    gfx->fillRoundRect(barX, barY, fillW, barH, 5, batCol);
  }
  int resX = barX + (int)roundf(constrain(en.reservePct, 0.0f, 100.0f) * barW / 100.0f);
  gfx->fillRect(resX, barY - 2, 2, barH + 4, C_WHITE);

  auto drawPowerTile = [&](int x, int y, const char* title, uint16_t titleCol,
                           const char* stateTxt, uint16_t stateCol, const char* kwStr) {
    gfx->fillRoundRect(x, y, 214, 66, 10, pal.tileBg);
    gfx->drawRoundRect(x, y, 214, 66, 10, pal.pwBorder);

    gfx->setTextSize(1);
    gfx->setTextColor(titleCol);
    gfx->setCursor(x + 12, y + 10);
    gfx->print(title);

    int stW = strlen(stateTxt) * 6;
    gfx->setTextColor(stateCol);
    gfx->setCursor(x + 202 - stW, y + 10);
    gfx->print(stateTxt);

    gfx->setTextSize(3);
    gfx->setTextColor(C_WHITE);
    gfx->setCursor(x + 12, y + 29);
    gfx->print(kwStr);

    int kwX = x + 16 + strlen(kwStr) * 18;
    gfx->setTextSize(2);
    gfx->setTextColor(C_MUTED);
    gfx->setCursor(min(x + 174, kwX), y + 36);
    gfx->print("kW");
  };

  char solVal[16], batVal[16], hseVal[16], grdVal[16], selfTxt[20], grdState[20];
  snprintf(solVal, sizeof(solVal), "%.2f", en.solarKw);

  float uiBatKw = -en.batteryKw;
  if (fabsf(uiBatKw) < 0.05f) strlcpy(batVal, "0.00", sizeof(batVal));
  else snprintf(batVal, sizeof(batVal), "%+.2f", uiBatKw);
  const char* batState = (en.batteryKw < -0.08f) ? "Charging"
                       : (en.batteryKw >  0.08f) ? "Powering" : "Standby";

  snprintf(hseVal, sizeof(hseVal), "%.2f", en.houseKw);
  snprintf(selfTxt, sizeof(selfTxt), "Self %d%%", en.selfPoweredPct);

  snprintf(grdVal, sizeof(grdVal), "%.2f", fabsf(en.gridKw));
  if (en.evKw > 0.1f) {
    snprintf(grdState, sizeof(grdState), "EV %.1fkW", en.evKw);
  } else if (en.gridKw < -0.08f) {
    strlcpy(grdState, "Exporting", sizeof(grdState));
  } else if (en.gridKw > 0.08f) {
    strlcpy(grdState, "Importing", sizeof(grdState));
  } else {
    strlcpy(grdState, "Idle", sizeof(grdState));
  }

  drawPowerTile(20,  320, "SOLAR",   C_AMBER,  (en.solarKw > 0.08f) ? "Generating" : "Idle", C_MUTED, solVal);
  drawPowerTile(246, 320, "BATTERY", C_GREEN,  batState, C_MUTED, batVal);
  drawPowerTile(20,  394, "HOUSE",   C_SKY,    selfTxt,  C_GREEN, hseVal);
  drawPowerTile(246, 394, "GRID",    C_PURPLE, grdState, (en.evKw > 0.1f) ? C_GREEN : C_MUTED, grdVal);
}

// ---------------- Render View 1: On-Screen Setup Menu ----------------
void renderSetupMenu(const AppSettings &cfg) {
  gfx->fillScreen(0x0862);
  gfx->fillRect(0, 0, 480, 48, 0x10C3);
  gfx->drawFastHLine(0, 48, 480, 0x2987);

  gfx->setTextSize(2);
  gfx->setTextColor(C_WHITE);
  gfx->setCursor(16, 16);
  gfx->print("Hallstat Wi-Fi & Setup");
  drawBtn(378, 7, 90, 34, 0x1925, 0x2987, "CLOSE", C_WHITE, 2);

  gfx->fillRoundRect(16, 58, 448, 114, 10, 0x10C3);
  gfx->drawRoundRect(16, 58, 448, 114, 10, 0x2987);

  gfx->setTextSize(2);
  if (gWifiConnected) {
    gfx->setTextColor(C_GREEN);
    gfx->setCursor(28, 68);
    gfx->printf("Wi-Fi: %s", gConnectedSsid);
    gfx->setTextColor(C_WHITE);
    gfx->setCursor(28, 94);
    gfx->printf("Web UI: http://%s", gLanIp);
  } else {
    char stCopy[48];
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    strlcpy(stCopy, gWifiStatusMsg, sizeof(stCopy));
    xSemaphoreGive(stateMutex);

    gfx->setTextColor(gWifiConnecting ? C_SKY : C_AMBER);
    gfx->setCursor(28, 68);
    char trimSt[34];
    strlcpy(trimSt, stCopy, sizeof(trimSt));
    gfx->print(trimSt);
    gfx->setTextColor(C_WHITE);
    gfx->setCursor(28, 94);
    gfx->print("Phone Setup AP: Hallstat-Panel");
  }

  gfx->setTextSize(1);
  gfx->setTextColor(C_MUTED);
  gfx->setCursor(28, 122);
  if (gApActive) {
    gfx->print("Phone/Laptop Portal Active: http://192.168.4.1");
  } else {
    gfx->print("Also reachable at http://hallstat-panel.local");
  }
  gfx->setCursor(28, 140);
  gfx->printf("City: %s (%.2f, %.2f) | Proxy: %s",
              cfg.cityName, cfg.latitude, cfg.longitude,
              cfg.proxyUrl[0] ? cfg.proxyUrl : "not set");

  drawBtn(16, 184, 448, 56, 0x0A68, C_GREEN, "CONNECT WI-FI ON SCREEN", C_WHITE, 2);

  char apLbl[40];
  snprintf(apLbl, sizeof(apLbl), "SETUP HOTSPOT (192.168.4.1): %s", gApActive ? "ON" : "OFF");
  drawBtn(16, 250, 448, 48, 0x1925, gApActive ? C_AMBER : 0x2987, apLbl, gApActive ? C_AMBER : C_WHITE, 2);

  const char* thName = (cfg.theme == THEME_FEELS_LIKE) ? "FEELS" : (cfg.theme == THEME_OBSIDIAN) ? "DARK" : "OLED";
  char thLbl[20], unLbl[20], rotLbl[20];
  snprintf(thLbl,  sizeof(thLbl),  "THM:%s", thName);
  snprintf(unLbl,  sizeof(unLbl),  "UNIT:%s", cfg.useFahrenheit ? "F" : "C");
  snprintf(rotLbl, sizeof(rotLbl), "ROT:%d", cfg.rotation * 90);

  drawBtn(16,  310, 142, 48, 0x1925, 0x2987, thLbl,  C_SKY,   2);
  drawBtn(169, 310, 142, 48, 0x1925, 0x2987, unLbl,  C_AMBER, 2);
  drawBtn(322, 310, 142, 48, 0x1925, 0x2987, rotLbl, C_WHITE, 2);

  drawBtn(16, 408, 448, 54, 0x1925, C_SKY, "BACK TO HALLSTAT", C_WHITE, 2);
}

// ---------------- Render View 2: On-Screen Wi-Fi Network Picker ----------------
void renderWifiList() {
  gfx->fillScreen(0x0862);
  gfx->fillRect(0, 0, 480, 48, 0x10C3);
  gfx->drawFastHLine(0, 48, 480, 0x2987);

  gfx->setTextSize(2);
  gfx->setTextColor(C_WHITE);
  gfx->setCursor(16, 16);
  gfx->print("Select 2.4 GHz Wi-Fi");

  xSemaphoreTake(stateMutex, portMAX_DELAY);
  int count = min(gScanCount, 6);
  WifiScanItem items[6];
  for (int i = 0; i < count; i++) items[i] = gScanList[i];
  xSemaphoreGive(stateMutex);

  if (count == 0) {
    gfx->setTextSize(2);
    gfx->setTextColor(C_AMBER);
    gfx->setCursor(24, 120);
    gfx->print(gScanReq ? "Scanning 2.4 GHz networks..." : "No networks found. Tap RESCAN.");
  } else {
    for (int i = 0; i < count; i++) {
      int ry = 58 + i * 56;
      gfx->fillRoundRect(16, ry, 448, 48, 8, 0x10C3);
      gfx->drawRoundRect(16, ry, 448, 48, 8, 0x2987);

      uint16_t sigCol = (items[i].rssi >= -65) ? C_GREEN : (items[i].rssi >= -78) ? C_AMBER : C_RED;
      gfx->fillCircle(32, ry + 24, 5, sigCol);

      gfx->setTextSize(2);
      gfx->setTextColor(C_WHITE);
      gfx->setCursor(48, ry + 16);
      char sTrim[24];
      strlcpy(sTrim, items[i].ssid, sizeof(sTrim));
      gfx->print(sTrim);

      gfx->setTextSize(1);
      gfx->setTextColor(C_MUTED);
      gfx->setCursor(360, ry + 20);
      gfx->printf("%lddBm %s", (long)items[i].rssi, items[i].open ? "OPEN" : "LOCK");
    }
  }

  drawBtn(16,  410, 216, 54, 0x1925, C_SKY,  "RESCAN", C_SKY,   2);
  drawBtn(248, 410, 216, 54, 0x1925, 0x2987, "BACK",   C_WHITE, 2);
}

// ---------------- Render View 3: On-Screen Touch QWERTY Keyboard ----------------
void updatePasswordBoxOnly() {
  gfx->fillRoundRect(12, 56, 374, 48, 8, 0x10C3);
  gfx->drawRoundRect(12, 56, 374, 48, 8, C_SKY);
  gfx->setTextSize(2);
  gfx->setTextColor(typedPass[0] ? C_WHITE : C_MUTED);
  gfx->setCursor(22, 72);
  if (typedPass[0] == '\0') {
    gfx->print("Tap keys to enter password");
  } else {
    int len = strlen(typedPass);
    const char* disp = (len > 28) ? (typedPass + len - 28) : typedPass;
    gfx->print(disp);
  }
}

void renderWifiKeyboard() {
  gfx->fillScreen(0x0862);
  gfx->fillRect(0, 0, 480, 48, 0x10C3);
  gfx->drawFastHLine(0, 48, 480, 0x2987);

  gfx->setTextSize(2);
  gfx->setTextColor(C_GREEN);
  gfx->setCursor(12, 16);
  char hdr[28];
  snprintf(hdr, sizeof(hdr), "SSID: %s", pendingSsid);
  gfx->print(hdr);
  drawBtn(384, 7, 86, 34, 0x1925, 0x2987, "BACK", C_WHITE, 2);

  updatePasswordBoxOnly();
  drawBtn(394, 56, 74, 48, 0x28A5, C_RED, "CLR", C_WHITE, 2);

  for (int r = 0; r < 4; r++) {
    int ky = 116 + r * 68;
    for (int c = 0; c < 10; c++) {
      int kx = 6 + c * 47;
      char ch[2] = {KB_LAYOUT[kbLayer][r][c], '\0'};
      drawBtn(kx, ky, 44, 62, 0x1925, 0x2987, ch, C_WHITE, 2);
    }
  }

  const char* modeLbl = (kbLayer == 0) ? "ABC" : (kbLayer == 1) ? "#+=" : "abc";
  drawBtn(6,   400, 104, 66, 0x1925, C_SKY,   modeLbl,   C_SKY,   2);
  drawBtn(116, 400, 114, 66, 0x1925, 0x2987,  "SPACE",   C_WHITE, 2);
  drawBtn(236, 400, 106, 66, 0x28A5, 0x2987,  "DEL",     C_AMBER, 2);
  drawBtn(348, 400, 126, 66, 0x0A68, C_GREEN, "CONNECT", C_WHITE, 2);
}

void renderCurrentView() {
  AppSettings cfg;
  WeatherSnapshot wx;
  EnergySnapshot en;
  xSemaphoreTake(stateMutex, portMAX_DELAY);
  cfg = gSettings;
  wx  = gWeather;
  en  = gEnergy;
  xSemaphoreGive(stateMutex);

  switch (currentView) {
    case VIEW_DASHBOARD:     renderDashboard(cfg, wx, en); break;
    case VIEW_SETUP_MENU:    renderSetupMenu(cfg);         break;
    case VIEW_WIFI_LIST:     renderWifiList();             break;
    case VIEW_WIFI_KEYBOARD: renderWifiKeyboard();         break;
  }
}

// ---------------- Touch Dispatch (Core 1) ----------------
void handleTap(int16_t tx, int16_t ty) {
  if (currentView == VIEW_DASHBOARD) {
    if (ty <= 48 && tx >= 332 && tx <= 382) {
      drawBtn(336, 6, 44, 34, C_SKY, C_WHITE, "..", 0x0862, 2);
      gForceRefresh = true;
      return;
    }
    if (ty <= 48 && tx >= 384) {
      currentView = VIEW_SETUP_MENU;
      gUiDirty = true;
      return;
    }
    if (ty >= 54 && ty <= 115 && tx >= 12 && tx <= 250) {
      xSemaphoreTake(stateMutex, portMAX_DELAY);
      gSettings.theme = (gSettings.theme + 1) % 3;
      AppSettings cp = gSettings;
      xSemaphoreGive(stateMutex);
      saveSettings(cp);
      gUiDirty = true;
      return;
    }
    return;
  }

  if (currentView == VIEW_SETUP_MENU) {
    if ((ty <= 48 && tx >= 374) || (ty >= 404 && ty <= 468)) {
      currentView = VIEW_DASHBOARD;
      gUiDirty = true;
      return;
    }
    if (ty >= 184 && ty <= 242) {
      if (gScanCount == 0 || (millis() - gLastScanMs > 25000UL)) {
        gScanReq = true;
      }
      currentView = VIEW_WIFI_LIST;
      gUiDirty = true;
      return;
    }
    if (ty >= 250 && ty <= 300) {
      gManualApEnabled = !gApActive;
      delay(50);
      gUiDirty = true;
      return;
    }
    if (ty >= 310 && ty <= 362) {
      xSemaphoreTake(stateMutex, portMAX_DELAY);
      if (tx < 164) {
        gSettings.theme = (gSettings.theme + 1) % 3;
      } else if (tx < 316) {
        gSettings.useFahrenheit = !gSettings.useFahrenheit;
        gForceRefresh = true;
      } else {
        gSettings.rotation = (gSettings.rotation + 1) % 4;
        gfx->setRotation(gSettings.rotation);
      }
      AppSettings cp = gSettings;
      xSemaphoreGive(stateMutex);
      saveSettings(cp);
      gUiDirty = true;
      return;
    }
    return;
  }

  if (currentView == VIEW_WIFI_LIST) {
    if (ty >= 408 && tx < 240) {
      gScanReq = true;
      gUiDirty = true;
      return;
    }
    if (ty >= 408 && tx >= 240) {
      currentView = VIEW_SETUP_MENU;
      gUiDirty = true;
      return;
    }
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    int count = min(gScanCount, 6);
    for (int i = 0; i < count; i++) {
      int ry = 58 + i * 56;
      if (ty >= ry && ty <= (ry + 48)) {
        strlcpy(pendingSsid, gScanList[i].ssid, sizeof(pendingSsid));
        bool isOpen = gScanList[i].open;
        xSemaphoreGive(stateMutex);

        if (isOpen) {
          xSemaphoreTake(stateMutex, portMAX_DELAY);
          strlcpy(gSettings.wifiSsid, pendingSsid, sizeof(gSettings.wifiSsid));
          gSettings.wifiPass[0] = '\0';
          AppSettings cp = gSettings;
          xSemaphoreGive(stateMutex);
          saveSettings(cp);
          gWifiReconnectReq = true;
          currentView = VIEW_DASHBOARD;
          gUiDirty = true;
        } else {
          typedPass[0] = '\0';
          kbLayer = 0;
          currentView = VIEW_WIFI_KEYBOARD;
          gUiDirty = true;
        }
        return;
      }
    }
    xSemaphoreGive(stateMutex);
    return;
  }

  if (currentView == VIEW_WIFI_KEYBOARD) {
    if (ty <= 48 && tx >= 380) {
      currentView = VIEW_WIFI_LIST;
      gUiDirty = true;
      return;
    }
    if (ty >= 54 && ty <= 106 && tx >= 390) {
      typedPass[0] = '\0';
      updatePasswordBoxOnly();
      return;
    }
    if (ty >= 116 && ty < 388) {
      int row = (ty - 116) / 68;
      int col = (tx - 6) / 47;
      if (row >= 0 && row < 4 && col >= 0 && col < 10) {
        char picked = KB_LAYOUT[kbLayer][row][col];
        int kx = 6 + col * 47;
        int ky = 116 + row * 68;
        char chStr[2] = {picked, '\0'};
        drawBtn(kx, ky, 44, 62, C_SKY, C_WHITE, chStr, 0x0862, 2);
        size_t len = strlen(typedPass);
        if (len + 1 < sizeof(typedPass)) {
          typedPass[len] = picked;
          typedPass[len + 1] = '\0';
          updatePasswordBoxOnly();
        }
        delay(55);
        drawBtn(kx, ky, 44, 62, 0x1925, 0x2987, chStr, C_WHITE, 2);
      }
      return;
    }
    if (ty >= 398) {
      if (tx < 112) {
        kbLayer = (kbLayer + 1) % 3;
        renderWifiKeyboard();
      } else if (tx < 232) {
        size_t len = strlen(typedPass);
        if (len + 1 < sizeof(typedPass)) {
          typedPass[len] = ' ';
          typedPass[len + 1] = '\0';
          updatePasswordBoxOnly();
        }
      } else if (tx < 344) {
        size_t len = strlen(typedPass);
        if (len > 0) {
          typedPass[len - 1] = '\0';
          updatePasswordBoxOnly();
        }
      } else {
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        strlcpy(gSettings.wifiSsid, pendingSsid, sizeof(gSettings.wifiSsid));
        strlcpy(gSettings.wifiPass, typedPass, sizeof(gSettings.wifiPass));
        AppSettings cp = gSettings;
        xSemaphoreGive(stateMutex);
        saveSettings(cp);
        gManualApEnabled = false;
        gWifiReconnectReq = true;
        currentView = VIEW_DASHBOARD;
        gUiDirty = true;
        Serial.printf("[UI] Saved Wi-Fi '%s' from touchscreen; connecting...\n", pendingSsid);
      }
      return;
    }
  }
}

// ---------------- Serial Quick-Config Commands ----------------
void handleSerialCommands() {
  if (!Serial.available()) return;
  String line = Serial.readStringUntil('\n');
  line.trim();
  if (line.length() == 0) return;

  if (line.startsWith("WIFI:")) {
    String rest = line.substring(5);
    int sep = rest.indexOf('|');
    if (sep > 0) {
      xSemaphoreTake(stateMutex, portMAX_DELAY);
      strlcpy(gSettings.wifiSsid, rest.substring(0, sep).c_str(), sizeof(gSettings.wifiSsid));
      strlcpy(gSettings.wifiPass, rest.substring(sep + 1).c_str(), sizeof(gSettings.wifiPass));
      AppSettings cp = gSettings;
      xSemaphoreGive(stateMutex);
      saveSettings(cp);
      gManualApEnabled = false;
      gWifiReconnectReq = true;
      Serial.printf("[Serial] Saved Wi-Fi SSID '%s', connecting...\n", cp.wifiSsid);
    }
  } else if (line.startsWith("PROXY:")) {
    String u = line.substring(6);
    u.trim();
    String cleanBase;
    bool isHttps = false;
    if (u.length() == 0 || validateProxyBaseUrl(u.c_str(), cleanBase, isHttps)) {
      xSemaphoreTake(stateMutex, portMAX_DELAY);
      strlcpy(gSettings.proxyUrl, cleanBase.c_str(), sizeof(gSettings.proxyUrl));
      AppSettings cp = gSettings;
      xSemaphoreGive(stateMutex);
      saveSettings(cp);
      gForceRefresh = true;
      Serial.printf("[Serial] Saved Proxy URL '%s'\n", cp.proxyUrl);
    } else {
      Serial.println("[Serial] Rejected Proxy URL (http:// is allowed for private LAN hosts only).");
    }
  } else if (line.equalsIgnoreCase("REFRESH")) {
    gForceRefresh = true;
    Serial.println("[Serial] Triggered immediate refresh.");
  }
}

// ---------------- Arduino Entrypoints ----------------
void setup() {
  Serial.begin(115200);
  delay(400);
  Serial.println("\n=== Hallstat 86-Box Panel v" HALLSTAT_PANEL_VERSION " (ESP32-S3 480x480) ===");

  stateMutex = xSemaphoreCreateMutex();
  loadSettings();
  initDefaultSnapshots();

  if (!gfx->begin()) {
    Serial.println("[Display] ERROR: gfx->begin() failed!");
  } else {
    gfx->setRotation(gSettings.rotation);
    Serial.printf("[Display] 480x480 ST7701 RGB panel initialized (R%d).\n", gSettings.rotation);
  }

  pinMode(PIN_LCD_BL, OUTPUT);
  digitalWrite(PIN_LCD_BL, HIGH);

  initTouch();
  renderCurrentView();
  gUiDirty = false;

  Network.begin();
  WiFi.onEvent(onWifiEvent);
  WiFi.mode(WIFI_STA);
  WiFi.setSleep(false);
  WiFi.setTxPower(WIFI_POWER_15dBm);
  delay(50);
  setupWebServer();

  xTaskCreatePinnedToCore(networkTask, "hallstat_net", 16384, nullptr, 1, nullptr, 0);

  Serial.println("[Hallstat] Ready! Tap SETUP on screen, join 'Hallstat-Panel' (http://192.168.4.1), or send WIFI:ssid|pass over Serial.");
}

void loop() {
  if (gApActive) {
    dnsServer.processNextRequest();
  }
  server.handleClient();
  handleSerialCommands();

  uint8_t rot = 0;
  int32_t utcOff = -28800;
  xSemaphoreTake(stateMutex, portMAX_DELAY);
  rot = gSettings.rotation;
  utcOff = gWeather.utcOffsetSec;
  xSemaphoreGive(stateMutex);

  int16_t tx = 0, ty = 0;
  if (pollTouch(tx, ty, rot)) {
    unsigned long now = millis();
    if (!wasTouching && (now - lastTapMs > 160)) {
      lastTapMs = now;
      handleTap(tx, ty);
    }
    wasTouching = true;
  } else {
    wasTouching = false;
  }

  if (currentView == VIEW_DASHBOARD && !gUiDirty) {
    time_t nowUtc = time(nullptr);
    if (nowUtc > 1700000000L) {
      int nowMin = (int)(((nowUtc + utcOff) / 60) % 60);
      if (nowMin != lastRenderedMinute) {
        gUiDirty = true;
      }
    }
  }

  if (gUiDirty) {
    gUiDirty = false;
    renderCurrentView();
  }

  delay(12);
}
