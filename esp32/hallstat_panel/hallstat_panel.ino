#include <Arduino.h>
#include <new>
#include <math.h>
#include <WiFi.h>
#include <esp_wifi.h>
#include <WiFiUdp.h>
#include <WebServer.h>
#include <DNSServer.h>
#include <ESPmDNS.h>
#include <HTTPClient.h>
#include <NetworkClientSecure.h>
#include <Preferences.h>
#include <Update.h>
#include <Wire.h>
#include <time.h>
#include <NimBLEDevice.h>
#include <NimBLEHIDDevice.h>
#include "nimble/nimble/host/include/host/ble_store.h"
#include "nimble/ext/tinycrypt/include/tinycrypt/aes.h"
#include <ArduinoJson.h>
#include <PNGdec.h>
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

// ---------------- RGB565 Palette (Medusko Hallstat + Tidecast) ----------------
static const uint16_t C_WHITE     = 0xFFFF;
static const uint16_t C_MUTED     = 0x9CF3; // Slate 400
static const uint16_t C_SKY       = 0x3DFF; // #38BDF8 Ocean Cyan
static const uint16_t C_OCEAN_FILL= 0x0A30; // Deep Tidecast Ocean Fill
static const uint16_t C_TEAL      = 0x2695; // Tidecast Seafoam Teal
static const uint16_t C_GREEN     = 0x366D; // #34D399 Emerald
static const uint16_t C_GREEN_BG  = 0x0A26; // Dark emerald pill bg
static const uint16_t C_AMBER     = 0xFD60; // #FBBF24 Solar Amber
static const uint16_t C_AMBER_BG  = 0x2941; // Dark amber pill bg
static const uint16_t C_PURPLE    = 0xC43F; // #C084FC Grid / BLE Purple
static const uint16_t C_PURPLE_BG = 0x20E6;
static const uint16_t C_RED       = 0xF986; // #F87171 Alert Red
static const uint16_t C_RED_BG    = 0x3082;

#define RGB565(r, g, b) ((uint16_t)((((r) & 0xF8) << 8) | (((g) & 0xFC) << 3) | ((b) >> 3)))

struct ThemePalette {
  bool isLight;
  uint16_t bg;
  uint16_t topBar;
  uint16_t wxCard;
  uint16_t wxBorder;
  uint16_t pwCard;
  uint16_t pwBorder;
  uint16_t tileBg;
  uint16_t textPri;
  uint16_t textMuted;
  uint16_t sky;
  uint16_t teal;
  uint16_t oceanFill;
  uint16_t green;
  uint16_t greenBg;
  uint16_t amber;
  uint16_t amberBg;
  uint16_t red;
  uint16_t redBg;
  uint16_t purple;
  uint16_t purpleBg;
};

// ---------------- Built-In US Coast NOAA CO-OPS Reference Stations ----------------
struct NoaaStationRef {
  const char* id;
  const char* name;
  float lat;
  float lon;
};

static const NoaaStationRef US_TIDE_STATIONS[] = {
  {"9414131", "Pillar Point, HMB",   37.50f, -122.48f},
  {"9414290", "San Francisco, CA",   37.81f, -122.47f},
  {"9413450", "Monterey, CA",        36.61f, -121.89f},
  {"9415020", "Point Reyes, CA",     38.00f, -122.98f},
  {"9416841", "Arena Cove, CA",      38.91f, -123.71f},
  {"9411340", "Santa Barbara, CA",   34.40f, -119.69f},
  {"9410840", "Santa Monica, CA",    34.01f, -118.50f},
  {"9410230", "La Jolla, CA",        32.87f, -117.26f},
  {"9439040", "Astoria, OR",         46.21f, -123.77f},
  {"9447130", "Seattle, WA",         47.60f, -122.34f},
  {"1612340", "Honolulu, HI",        21.31f, -157.87f},
  {"8443970", "Boston, MA",          42.36f,  -71.05f},
  {"8518750", "The Battery, NYC",    40.70f,  -74.01f},
  {"8665530", "Charleston, SC",      32.78f,  -79.92f},
  {"8724580", "Key West, FL",        24.55f,  -81.81f},
  {"8771450", "Galveston, TX",       29.31f,  -94.79f}
};
static const int NUM_US_STATIONS = sizeof(US_TIDE_STATIONS) / sizeof(US_TIDE_STATIONS[0]);

// ---------------- Shared State & PSRAM Buffers ----------------
SemaphoreHandle_t stateMutex = nullptr;
Preferences prefs;
WebServer server(80);
DNSServer dnsServer;
WiFiUDP wolUdp;

AppSettings gSettings;
WeatherSnapshot gWeather;
ForecastSnapshot gForecast;
EnergySnapshot gEnergy;
MapSnapshot gMapInfo;
TideSnapshot gTides;
AlertSnapshot gAlerts;

static const size_t TILE_DL_MAX = 65536;
uint16_t *gMapCanvas  = nullptr;
uint16_t *gMapWorkBuf = nullptr;
uint8_t  *gTileDlBuf  = nullptr;
PNG      *gPng        = nullptr;

WifiScanItem gScanList[10];
int gScanCount = 0;
unsigned long gLastScanMs = 0;

volatile bool gUiDirty = true;
volatile bool gForceRefresh = true;
volatile bool gMapRefreshReq = true;
volatile uint32_t gMapReqSeq = 1;
volatile bool gTideRefreshReq = true;
volatile bool gWifiReconnectReq = false;
volatile bool gScanReq = false;
volatile bool gManualApEnabled = false;
volatile bool gApActive = false;
volatile bool gWifiConnected = false;
volatile bool gWifiConnecting = false;
volatile bool gScreenSleeping = false;
volatile uint8_t gLastWifiReason = 0;
unsigned long gLastInteractionMs = 0;

char gWifiStatusMsg[48] = "Not connected";
char gLanIp[24] = "0.0.0.0";
char gConnectedSsid[40] = "";
uint8_t gStationMac[6] = {0};
char gMacStr[20] = "";
bool gWolListening = false;

char gGwToken[256] = "";
char gGwTokenHost[48] = "";
unsigned long gGwLoginBlockedUntilMs = 0;

// ---------------- BLE Phone Pairing & IRK Proximity State ----------------
static const char* BLE_SVC_UUID  = "48414c4c-5354-4154-0001-000000000001";
static const char* BLE_CMD_UUID  = "48414c4c-5354-4154-0002-000000000001";
static const char* BLE_STAT_UUID = "48414c4c-5354-4154-0003-000000000001";

NimBLEServer         *gBleServer   = nullptr;
NimBLEHIDDevice      *gBleHid      = nullptr;
NimBLECharacteristic *gBleStatChar = nullptr;
NimBLECharacteristic *gBleHidInput = nullptr;
uint8_t gBondedIrks[8][16];
volatile int gBondedIrkCount = 0;
volatile int gBleBondCount = 0;
volatile bool gBlePhoneConnected = false;
volatile unsigned long gBlePairingUntilMs = 0;
volatile uint16_t gPendingSecConnHandle = BLE_HS_CONN_HANDLE_NONE;
volatile unsigned long gPendingSecDueMs = 0;
volatile int gLastBondedRssi = -100;
unsigned long gLastBleScanMs = 0;

// Minimal Consumer Control (0x0C, 0x01) HID descriptor: makes "Hallstat Panel" appear
// directly in iPhone & Android Settings -> Bluetooth and trigger native OS bonding + IRK
// exchange without hiding the phone's on-screen virtual keyboard.
static const uint8_t HALLSTAT_HID_REPORT_MAP[] = {
  0x05, 0x0C,        // Usage Page (Consumer)
  0x09, 0x01,        // Usage (Consumer Control)
  0xA1, 0x01,        // Collection (Application)
  0x85, 0x01,        //   Report ID (1)
  0x15, 0x00,        //   Logical Minimum (0)
  0x25, 0x01,        //   Logical Maximum (1)
  0x75, 0x01,        //   Report Size (1)
  0x95, 0x02,        //   Report Count (2)
  0x09, 0xE9,        //   Usage (Volume Increment)
  0x09, 0xEA,        //   Usage (Volume Decrement)
  0x81, 0x02,        //   Input (Data,Var,Abs)
  0x75, 0x06,        //   Report Size (6)
  0x95, 0x01,        //   Report Count (1)
  0x81, 0x03,        //   Input (Const,Var,Abs)
  0xC0               // End Collection
};

// ---------------- UI View & Touch Gesture State (Core 1 only) ----------------
ScreenView currentView = VIEW_DASHBOARD;
ScreenView previousMainView = VIEW_DASHBOARD;
uint8_t gt911Addr = 0x5D;
bool touchReady = false;
bool wasTouching = false;
bool swipeTriggered = false;
bool swallowWakeTouch = false;
int16_t touchStartX = 0, touchStartY = 0;
int16_t touchLastX  = 0, touchLastY  = 0;
unsigned long lastTapMs = 0;
int lastRenderedMinute = -1;

char pendingSsid[64] = "";
char typedPass[64] = "";
uint8_t kbLayer = 0;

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

static inline bool isCarouselView(ScreenView v) {
  return (v == VIEW_DASHBOARD || v == VIEW_FORECAST || v == VIEW_MAP || v == VIEW_TIDECAST);
}

static inline int carouselPageIndex(ScreenView v) {
  switch (v) {
    case VIEW_DASHBOARD: return 0;
    case VIEW_FORECAST:  return 1;
    case VIEW_MAP:       return 2;
    case VIEW_TIDECAST:  return 3;
    default:             return 0;
  }
}

static inline ScreenView carouselViewFromIndex(int idx) {
  switch ((idx % 4 + 4) % 4) {
    case 0:  return VIEW_DASHBOARD;
    case 1:  return VIEW_FORECAST;
    case 2:  return VIEW_MAP;
    default: return VIEW_TIDECAST;
  }
}

static inline uint16_t readLogicalFbPixel(const uint16_t *fb, int16_t x, int16_t y, uint8_t rot) {
  int32_t px = x, py = y;
  switch (rot % 4) {
    case 1: py = x;       px = 479 - y; break;
    case 2: px = 479 - x; py = 479 - y; break;
    case 3: py = 479 - x; px = y;       break;
  }
  return fb[py * 480 + px];
}

void streamSerialScreenshotRleB64() {
  uint16_t *fb = gfx ? gfx->getFramebuffer() : nullptr;
  if (!fb) {
    Serial.println("===ERR_NO_FB===");
    return;
  }
  uint8_t rot = 0;
  xSemaphoreTake(stateMutex, portMAX_DELAY);
  rot = gSettings.rotation;
  xSemaphoreGive(stateMutex);

  static const char B64[] = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
  Serial.println("===BEGIN_HALLSTAT_FB===");

  char lineBuf[76];
  int lineLen = 0;
  int linesFlushed = 0;
  uint32_t totalPx = 0;

  auto emitTriple = [&](uint8_t count, uint16_t col) {
    uint8_t b0 = count;
    uint8_t b1 = (uint8_t)(col & 0xFF);
    uint8_t b2 = (uint8_t)((col >> 8) & 0xFF);
    lineBuf[lineLen++] = B64[b0 >> 2];
    lineBuf[lineLen++] = B64[((b0 & 0x03) << 4) | (b1 >> 4)];
    lineBuf[lineLen++] = B64[((b1 & 0x0F) << 2) | (b2 >> 6)];
    lineBuf[lineLen++] = B64[b2 & 0x3F];
    totalPx += count;
    if (lineLen >= 72) {
      lineBuf[lineLen++] = '\n';
      Serial.write((const uint8_t *)lineBuf, lineLen);
      lineLen = 0;
      if ((++linesFlushed % 10) == 0) {
        Serial.flush();
        delay(2);
      }
    }
  };

  uint16_t runCol = readLogicalFbPixel(fb, 0, 0, rot);
  uint8_t runCnt = 0;
  for (int16_t y = 0; y < 480; y++) {
    for (int16_t x = 0; x < 480; x++) {
      uint16_t c = readLogicalFbPixel(fb, x, y, rot);
      if (c == runCol && runCnt < 255) {
        runCnt++;
      } else {
        if (runCnt > 0) emitTriple(runCnt, runCol);
        runCol = c;
        runCnt = 1;
      }
    }
  }
  if (runCnt > 0) emitTriple(runCnt, runCol);
  if (lineLen > 0) {
    lineBuf[lineLen++] = '\n';
    Serial.write((const uint8_t *)lineBuf, lineLen);
  }
  Serial.flush();
  Serial.printf("===END_HALLSTAT_FB:%lu===\n", (unsigned long)totalPx);
  Serial.flush();
}

// ---------------- Backlight PWM & Screen Sleep Control ----------------
void applyBacklight() {
  if (gScreenSleeping) {
    ledcWrite(PIN_LCD_BL, 0);
  } else {
    uint8_t br = 255;
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    br = gSettings.brightness;
    xSemaphoreGive(stateMutex);
    ledcWrite(PIN_LCD_BL, max((uint8_t)15, br));
  }
}

void setScreenSleep(bool sleepNow, const char* reason) {
  gLastInteractionMs = millis();
  if (gScreenSleeping == sleepNow) return;
  gScreenSleeping = sleepNow;
  applyBacklight();
  Serial.printf("[Power] Screen %s (%s)\n", sleepNow ? "SLEEP" : "WAKE", reason);
  if (!sleepNow) {
    gUiDirty = true;
  }
}

// ---------------- BLE IRK Cache, RPA Resolution & GATT Server ----------------
void refreshBondedIrkCache() {
  gBleBondCount = NimBLEDevice::getNumBonds();
  ble_addr_t peers[8];
  int numPeers = 0;
  int irkCnt = 0;
  if (ble_store_util_bonded_peers(peers, &numPeers, 8) == 0) {
    for (int i = 0; i < numPeers && irkCnt < 8; i++) {
      struct ble_store_key_sec keySec = {};
      struct ble_store_value_sec valSec = {};
      keySec.peer_addr = peers[i];
      if (ble_store_read_peer_sec(&keySec, &valSec) == 0 && valSec.irk_present) {
        memcpy(gBondedIrks[irkCnt], valSec.irk, 16);
        irkCnt++;
      }
    }
  }
  gBondedIrkCount = irkCnt;
  Serial.printf("[BLE] Bonded phones: %d (IRKs cached: %d)\n", (int)gBleBondCount, irkCnt);
}

bool rpaMatchesIrk(const uint8_t *rpaVal, const uint8_t *irk) {
  // NimBLE stores BLE address in little-endian val[0..5] where val[5] is MSB.
  // Resolvable Private Address has top two bits of MSB == 0b01 (0x40).
  if ((rpaVal[5] & 0xC0) != 0x40) return false;

  uint8_t plain[16] = {0};
  plain[13] = rpaVal[5];
  plain[14] = rpaVal[4];
  plain[15] = rpaVal[3];

  uint8_t cipher[16] = {0};
  struct tc_aes_key_sched_struct aesSched;
  bool matched = false;
  if (tc_aes128_set_encrypt_key(&aesSched, irk) != 0) {
    if (tc_aes_encrypt(cipher, plain, &aesSched) != 0) {
      if (cipher[13] == rpaVal[2] && cipher[14] == rpaVal[1] && cipher[15] == rpaVal[0]) {
        matched = true;
      }
    }
  }
  if (!matched) {
    // Also check reversed-key representation for cross-stack compatibility
    uint8_t revKey[16];
    for (int i = 0; i < 16; i++) revKey[i] = irk[15 - i];
    if (tc_aes128_set_encrypt_key(&aesSched, revKey) != 0) {
      if (tc_aes_encrypt(cipher, plain, &aesSched) != 0) {
        if (cipher[13] == rpaVal[2] && cipher[14] == rpaVal[1] && cipher[15] == rpaVal[0]) {
          matched = true;
        }
      }
    }
  }
  return matched;
}

bool isBondedPhoneAddress(const NimBLEAddress &addr) {
  if (NimBLEDevice::isBonded(addr)) return true;
  const uint8_t *val = addr.getVal();
  int cnt = gBondedIrkCount;
  for (int i = 0; i < cnt; i++) {
    if (rpaMatchesIrk(val, gBondedIrks[i])) {
      return true;
    }
  }
  return false;
}

class HallstatBleServerCallbacks : public NimBLEServerCallbacks {
  void onConnect(NimBLEServer* pServer, NimBLEConnInfo& connInfo) override {
    gBlePhoneConnected = true;
    bool pairingOpen = (gBlePairingUntilMs != 0 && (long)(millis() - gBlePairingUntilMs) < 0);
    bool bonded = isBondedPhoneAddress(connInfo.getAddress());
    Serial.printf("[BLE] Client connected (%s), bonded=%d, pairingOpen=%d\n",
                  connInfo.getAddress().toString().c_str(), bonded ? 1 : 0, pairingOpen ? 1 : 0);

    // Defer slave security request by 1.4s so we never collide with iOS/Android
    // GATT service discovery & encrypted HID characteristic read!
    if (!connInfo.isEncrypted()) {
      gPendingSecConnHandle = connInfo.getConnHandle();
      gPendingSecDueMs = millis() + 1400UL;
    }

    bool wakeOn = true;
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    wakeOn = gSettings.bleWakeEnabled;
    xSemaphoreGive(stateMutex);

    if ((bonded && wakeOn) || pairingOpen) {
      setScreenSleep(false, "BLE phone connected");
    }
    NimBLEDevice::startAdvertising();
    gUiDirty = true;
  }

  void onDisconnect(NimBLEServer* pServer, NimBLEConnInfo& connInfo, int reason) override {
    if (connInfo.getConnHandle() == gPendingSecConnHandle) {
      gPendingSecConnHandle = BLE_HS_CONN_HANDLE_NONE;
    }
    gBlePhoneConnected = (pServer->getConnectedCount() > 0);
    NimBLEDevice::startAdvertising();
    gUiDirty = true;
  }

  void onAuthenticationComplete(NimBLEConnInfo& connInfo) override {
    gPendingSecConnHandle = BLE_HS_CONN_HANDLE_NONE;
    if (connInfo.isEncrypted()) {
      gBlePairingUntilMs = 0;
      refreshBondedIrkCache();
      setScreenSleep(false, "BLE phone paired");
      gUiDirty = true;
      Serial.println("[BLE] Phone paired & IRK stored for proximity wake!");
    } else {
      Serial.println("[BLE] Authentication completed without encryption.");
    }
  }

  void onIdentity(NimBLEConnInfo& connInfo) override {
    refreshBondedIrkCache();
  }
};

class HallstatBleCmdCallbacks : public NimBLECharacteristicCallbacks {
  void onWrite(NimBLECharacteristic* pCharacteristic, NimBLEConnInfo& connInfo) override {
    std::string v = pCharacteristic->getValue();
    if (v.empty()) return;
    char c = v[0];
    if (c == '0' || c == 0x00) {
      setScreenSleep(true, "BLE GATT command");
    } else if (c == '1' || c == 0x01) {
      setScreenSleep(false, "BLE GATT command");
    } else if (c == '2' || c == 0x02) {
      setScreenSleep(false, "BLE switch to Highlights");
      currentView = VIEW_DASHBOARD;
      gUiDirty = true;
    } else if (c == '3' || c == 0x03) {
      setScreenSleep(false, "BLE switch to Radar Map");
      currentView = VIEW_MAP;
      gUiDirty = true;
    } else if (c == '4' || c == 0x04) {
      setScreenSleep(false, "BLE switch to Tidecast");
      currentView = VIEW_TIDECAST;
      gUiDirty = true;
    } else if (c == '5' || c == 0x05) {
      setScreenSleep(false, "BLE switch to Alerts");
      currentView = VIEW_ALERTS;
      gUiDirty = true;
    } else if (c == '6' || c == 0x06) {
      setScreenSleep(false, "BLE switch to Forecast");
      currentView = VIEW_FORECAST;
      gUiDirty = true;
    }
  }

  void onRead(NimBLECharacteristic* pCharacteristic, NimBLEConnInfo& connInfo) override {
    char summary[96];
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    snprintf(summary, sizeof(summary), "%s %.0f%s | Tide %.1fft %s | Solar %.2fkW | PW %.0f%%",
             gSettings.cityName,
             gWeather.temp, gSettings.useFahrenheit ? "F" : "C",
             gTides.currentHeightFt, gTides.rising ? "Rising" : "Falling",
             gEnergy.solarKw, gEnergy.batteryPct);
    xSemaphoreGive(stateMutex);
    pCharacteristic->setValue((uint8_t*)summary, strlen(summary));
  }
};

class HallstatBleScanCallbacks : public NimBLEScanCallbacks {
  void onResult(const NimBLEAdvertisedDevice* adv) override {
    if (!gScreenSleeping) return;
    int rssi = adv->getRSSI();
    int8_t thresh = -68;
    bool wakeOn = true;
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    thresh = gSettings.bleWakeRssi;
    wakeOn = gSettings.bleWakeEnabled;
    xSemaphoreGive(stateMutex);

    if (!wakeOn || rssi < (int)thresh) return;
    if (isBondedPhoneAddress(adv->getAddress())) {
      gLastBondedRssi = rssi;
      Serial.printf("[BLE] Bonded phone detected nearby (RSSI %d dBm >= %d dBm) -> Waking screen!\n",
                    rssi, (int)thresh);
      setScreenSleep(false, "BLE phone proximity");
      NimBLEDevice::getScan()->stop();
    }
  }
};

static HallstatBleServerCallbacks gBleSrvCb;
static HallstatBleCmdCallbacks    gBleCmdCb;
static HallstatBleScanCallbacks   gBleScanCb;

void restartBleAdvertisingForPairing() {
  NimBLEAdvertising *adv = NimBLEDevice::getAdvertising();
  if (NimBLEDevice::getScan()->isScanning()) {
    NimBLEDevice::getScan()->stop();
  }
  adv->stop();
  delay(30);
  adv->start();
}

void initBleService() {
  NimBLEDevice::init("Hallstat Panel");
  // NimBLE-Arduino 2.x setPower() takes dBm (-12..+9), NOT esp_power_level_t enum!
  NimBLEDevice::setPower(9);
  NimBLEDevice::setSecurityAuth(true /*bonding*/, false /*mitm*/, true /*sc*/);
  NimBLEDevice::setSecurityIOCap(BLE_HS_IO_NO_INPUT_OUTPUT);
  NimBLEDevice::setSecurityInitKey(BLE_SM_PAIR_KEY_DIST_ENC | BLE_SM_PAIR_KEY_DIST_ID);
  NimBLEDevice::setSecurityRespKey(BLE_SM_PAIR_KEY_DIST_ENC | BLE_SM_PAIR_KEY_DIST_ID);

  refreshBondedIrkCache();

  gBleServer = NimBLEDevice::createServer();
  gBleServer->setCallbacks(&gBleSrvCb);
  gBleServer->advertiseOnDisconnect(true);

  // 1. Standard BLE HID Consumer-Control service (0x1812) so iPhone & Android list
  //    "Hallstat Panel" directly in Settings -> Bluetooth and trigger native OS pairing!
  gBleHid = new NimBLEHIDDevice(gBleServer);
  gBleHid->setManufacturer("Medusko");
  gBleHid->setPnp(0x02, 0xe502, 0xa111, 0x0210);
  gBleHid->setHidInfo(0x00, 0x01);
  gBleHid->setReportMap((uint8_t*)HALLSTAT_HID_REPORT_MAP, sizeof(HALLSTAT_HID_REPORT_MAP));
  gBleHidInput = gBleHid->getInputReport(1);
  uint8_t idleReport[1] = {0x00};
  gBleHidInput->setValue(idleReport, 1);
  gBleHid->setBatteryLevel(100);

  // 2. Custom Hallstat GATT control & live summary service
  NimBLEService *svc = gBleServer->createService(BLE_SVC_UUID);
  NimBLECharacteristic *cmdChar = svc->createCharacteristic(
      BLE_CMD_UUID,
      NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_NR);
  cmdChar->setCallbacks(&gBleCmdCb);

  gBleStatChar = svc->createCharacteristic(
      BLE_STAT_UUID,
      NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::READ_ENC | NIMBLE_PROPERTY::NOTIFY);
  gBleStatChar->setCallbacks(&gBleCmdCb);
  gBleStatChar->setValue("Hallstat + Tidecast Ready");

  // Start GATT server before configuring GAP advertisement payload
  gBleServer->start();

  // Keep primary adv packet strictly <= 31 bytes (Flags 3B + Appearance 4B + 0x1812 4B + Name 16B = 27B)
  NimBLEAdvertisementData advData;
  advData.setFlags(BLE_HS_ADV_F_DISC_GEN | BLE_HS_ADV_F_BREDR_UNSUP);
  advData.setAppearance(GENERIC_HID);
  advData.addServiceUUID(NimBLEUUID((uint16_t)0x1812));
  advData.setName("Hallstat Panel", true);

  // Put 128-bit custom service UUID (18B <= 31B) in Scan Response
  NimBLEAdvertisementData scanData;
  scanData.addServiceUUID(BLE_SVC_UUID);

  NimBLEAdvertising *adv = NimBLEDevice::getAdvertising();
  adv->setConnectableMode(BLE_GAP_CONN_MODE_UND);
  adv->setDiscoverableMode(BLE_GAP_DISC_MODE_GEN);
  // Fast 20ms..40ms Apple/Android discovery interval (in 0.625ms units)
  adv->setMinInterval(0x20);
  adv->setMaxInterval(0x40);
  adv->enableScanResponse(true);
  adv->setAdvertisementData(advData);
  adv->setScanResponseData(scanData);
  bool advOk = adv->start(0);

  NimBLEScan *scan = NimBLEDevice::getScan();
  scan->setScanCallbacks(&gBleScanCb, true);
  scan->setActiveScan(false);
  scan->setInterval(90);
  scan->setWindow(45);

  Serial.printf("[BLE] Advertising 'Hallstat Panel' (HID 0x1812 + IRK wake, advOk=%d, active=%d)\n",
                advOk ? 1 : 0, adv->isAdvertising() ? 1 : 0);
}

void pollBleSecurityAndProximity() {
  if (gPendingSecConnHandle != BLE_HS_CONN_HANDLE_NONE &&
      (long)(millis() - gPendingSecDueMs) >= 0) {
    uint16_t h = gPendingSecConnHandle;
    gPendingSecConnHandle = BLE_HS_CONN_HANDLE_NONE;
    if (gBleServer) {
      NimBLEConnInfo info = gBleServer->getPeerInfoByHandle(h);
      if (!info.isEncrypted()) {
        Serial.println("[BLE] Initiating deferred LE Secure Connections pairing...");
        NimBLEDevice::startSecurity(h);
      }
    }
  }

  // Keep BLE advertising alive whenever awake and no phone is holding the sole link
  if (!gScreenSleeping && gBleServer && gBleServer->getConnectedCount() == 0) {
    NimBLEAdvertising *adv = NimBLEDevice::getAdvertising();
    if (adv && !adv->isAdvertising()) {
      adv->start(0);
    }
  }

  if (!gScreenSleeping) return;
  bool wakeOn = true;
  xSemaphoreTake(stateMutex, portMAX_DELAY);
  wakeOn = gSettings.bleWakeEnabled;
  xSemaphoreGive(stateMutex);

  if (!wakeOn || gBleBondCount <= 0) return;
  unsigned long now = millis();
  if (now - gLastBleScanMs < 3200UL) return;
  gLastBleScanMs = now;

  NimBLEScan *scan = NimBLEDevice::getScan();
  if (!scan->isScanning()) {
    scan->clearResults();
    scan->start(850, false, true); // Non-blocking 850 ms passive proximity listen
  }
}

// ---------------- LAN Host & URL Security Validators (SECURITY.md) ----------------
bool hasUnsafeHostChars(const String &s) {
  for (size_t i = 0; i < s.length(); i++) {
    char c = s[i];
    if (c <= ' ' || c == '@' || c == '\\' || c == '?' || c == '#' || c == '/') return true;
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
      if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '.')) return false;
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
  if (!outIsHttps && !isAllowedPrivateLanHost(hostPort)) return false;

  outCleanBase = u;
  return true;
}

// ---------------- Persistent Settings (NVS) ----------------
void loadSettings() {
  prefs.begin("hallstat", true);
  String ssid  = prefs.getString("ssid", "");
  String pass  = prefs.getString("pass", "");
  String city  = prefs.getString("city", "Half Moon Bay");
  gSettings.latitude        = prefs.getFloat("lat", 37.46f);
  gSettings.longitude       = prefs.getFloat("lon", -122.43f);
  gSettings.useFahrenheit   = prefs.getBool("unitF", true);
  gSettings.use24Hour       = prefs.getBool("clk24", false);
  gSettings.theme           = prefs.getUChar("theme", THEME_FEELS_LIKE);
  gSettings.rotation        = prefs.getUChar("rot", 0) % 4;
  bool mz10Mig              = prefs.getBool("mz10Mig", false);
  gSettings.mapZoom         = mz10Mig ? constrain((int)prefs.getUChar("mzoom", 10), 5, 11) : 10;
  gSettings.brightness      = max((uint8_t)15, prefs.getUChar("bright", 255));
  gSettings.sleepMinutes    = prefs.getUShort("slpMin", 0);
  String proxy = prefs.getString("proxy", "");
  String token = prefs.getString("token", "");
  String gwH   = prefs.getString("gwHost", "");
  String gwP   = prefs.getString("gwPass", "");
  String wcH   = prefs.getString("wcHost", "");
  String tideS = prefs.getString("tideSt", "");
  gSettings.poolThresholdFt = prefs.getFloat("poolFt", 1.5f);
  gSettings.bleWakeEnabled  = prefs.getBool("bleWk", true);
  gSettings.bleWakeRssi     = (int8_t)constrain((int)prefs.getChar("bleRssi", -68), -90, -40);
  gSettings.alertAutoWake   = prefs.getBool("alrtWk", true);
  prefs.end();

  strlcpy(gSettings.wifiSsid,      ssid.c_str(),  sizeof(gSettings.wifiSsid));
  strlcpy(gSettings.wifiPass,      pass.c_str(),  sizeof(gSettings.wifiPass));
  strlcpy(gSettings.cityName,      city.c_str(),  sizeof(gSettings.cityName));
  strlcpy(gSettings.proxyUrl,      proxy.c_str(), sizeof(gSettings.proxyUrl));
  strlcpy(gSettings.apiToken,      token.c_str(), sizeof(gSettings.apiToken));
  strlcpy(gSettings.gwHost,        gwH.c_str(),   sizeof(gSettings.gwHost));
  strlcpy(gSettings.gwPass,        gwP.c_str(),   sizeof(gSettings.gwPass));
  strlcpy(gSettings.wcHost,        wcH.c_str(),   sizeof(gSettings.wcHost));
  strlcpy(gSettings.tideStationId, tideS.c_str(), sizeof(gSettings.tideStationId));

  if (!mz10Mig) {
    prefs.begin("hallstat", false);
    prefs.putUChar("mzoom", 10);
    prefs.putBool("mz10Mig", true);
    prefs.end();
  }
}

void saveSettings(const AppSettings &s) {
  prefs.begin("hallstat", false);
  prefs.putString("ssid",    s.wifiSsid);
  prefs.putString("pass",    s.wifiPass);
  prefs.putString("city",    s.cityName);
  prefs.putFloat("lat",      s.latitude);
  prefs.putFloat("lon",      s.longitude);
  prefs.putBool("unitF",     s.useFahrenheit);
  prefs.putBool("clk24",     s.use24Hour);
  prefs.putUChar("theme",    s.theme);
  prefs.putUChar("rot",      s.rotation);
  prefs.putUChar("mzoom",    s.mapZoom);
  prefs.putUChar("bright",   s.brightness);
  prefs.putUShort("slpMin",  s.sleepMinutes);
  prefs.putString("proxy",   s.proxyUrl);
  prefs.putString("token",   s.apiToken);
  prefs.putString("gwHost",  s.gwHost);
  prefs.putString("gwPass",  s.gwPass);
  prefs.putString("wcHost",  s.wcHost);
  prefs.putString("tideSt",  s.tideStationId);
  prefs.putFloat("poolFt",   s.poolThresholdFt);
  prefs.putBool("bleWk",     s.bleWakeEnabled);
  prefs.putChar("bleRssi",   (char)s.bleWakeRssi);
  prefs.putBool("alrtWk",    s.alertAutoWake);
  prefs.end();
  Serial.printf("[NVS] Saved settings (SSID='%s', hasWifiPass=%d, city='%s', theme=%u)\n",
                s.wifiSsid, (s.wifiPass[0] != '\0') ? 1 : 0, s.cityName, s.theme);
}

// Recover Wi-Fi credentials from ESP-IDF radio NVS (nvs.net80211) if Hallstat NVS pass was ever cleared
void recoverWifiFromEspIdfIfNeeded() {
  if (gSettings.wifiSsid[0] != '\0' && gSettings.wifiPass[0] != '\0') return;
  wifi_config_t conf = {};
  if (esp_wifi_get_config(WIFI_IF_STA, &conf) != ESP_OK) return;
  const char* idfSsid = (const char*)conf.sta.ssid;
  const char* idfPass = (const char*)conf.sta.password;
  if (idfSsid[0] == '\0') return;

  bool changed = false;
  if (gSettings.wifiSsid[0] == '\0') {
    strlcpy(gSettings.wifiSsid, idfSsid, sizeof(gSettings.wifiSsid));
    changed = true;
  }
  if (gSettings.wifiPass[0] == '\0' && idfPass[0] != '\0' &&
      strcmp(gSettings.wifiSsid, idfSsid) == 0) {
    strlcpy(gSettings.wifiPass, idfPass, sizeof(gSettings.wifiPass));
    changed = true;
  }
  if (changed) {
    saveSettings(gSettings);
    Serial.printf("[Wi-Fi] Restored saved credentials for '%s' from ESP-IDF radio NVS!\n", gSettings.wifiSsid);
  }
}

void initDefaultSnapshots() {
  memset(&gWeather, 0, sizeof(gWeather));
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

  memset(&gForecast, 0, sizeof(gForecast));
  gForecast.fetchedHour = 13;
  gForecast.restCount = FORECAST_REST_COUNT;
  static const float DEF_HTEMP[5] = {58.0f, 59.0f, 58.0f, 56.0f, 54.0f};
  static const int16_t DEF_HCODE[5] = {1, 1, 2, 2, 3};
  for (int i = 0; i < FORECAST_REST_COUNT; i++) {
    gForecast.restOfDay[i].isNow = (i == 0);
    gForecast.restOfDay[i].hour = (uint8_t)((13 + i) % 24);
    gForecast.restOfDay[i].temp = DEF_HTEMP[i];
    gForecast.restOfDay[i].prob = 0;
    gForecast.restOfDay[i].precipMm = 0.0f;
    gForecast.restOfDay[i].weatherCode = DEF_HCODE[i];
    gForecast.restOfDay[i].isDay = (i < 4);
  }
  static const char* DEF_DAYS[6] = {"Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
  static const float DEF_LOW[6]  = {46.0f, 45.0f, 47.0f, 44.0f, 46.0f, 47.0f};
  static const float DEF_HIGH[6] = {61.0f, 60.0f, 58.0f, 59.0f, 62.0f, 63.0f};
  static const int16_t DEF_DCODE[6] = {1, 2, 3, 2, 1, 0};
  gForecast.daysCount = FORECAST_DAYS_COUNT;
  for (int i = 0; i < FORECAST_DAYS_COUNT; i++) {
    strlcpy(gForecast.nextDays[i].dayName, DEF_DAYS[i], sizeof(gForecast.nextDays[i].dayName));
    gForecast.nextDays[i].lowTemp = DEF_LOW[i];
    gForecast.nextDays[i].highTemp = DEF_HIGH[i];
    gForecast.nextDays[i].weatherCode = DEF_DCODE[i];
    gForecast.nextDays[i].prob = 0;
  }

  memset(&gEnergy, 0, sizeof(gEnergy));
  gEnergy.batteryPct = 88.0f;
  gEnergy.reservePct = 20.0f;
  gEnergy.solarKw = 4.18f;
  gEnergy.batteryKw = -1.24f;
  gEnergy.houseKw = 2.43f;
  gEnergy.gridKw = -0.51f;
  gEnergy.selfPoweredPct = 100;
  gEnergy.gridConnected = true;
  strlcpy(gEnergy.summary, "Solar charging +1.24kW", sizeof(gEnergy.summary));
  strlcpy(gEnergy.sourceLabel, "DEMO", sizeof(gEnergy.sourceLabel));

  memset(&gMapInfo, 0, sizeof(gMapInfo));
  gMapInfo.loading = true;
  gMapInfo.zoom = gSettings.mapZoom;
  strlcpy(gMapInfo.radarTimeStr, "--:--", sizeof(gMapInfo.radarTimeStr));

  memset(&gTides, 0, sizeof(gTides));
  strlcpy(gTides.stationId, "9414131", sizeof(gTides.stationId));
  strlcpy(gTides.stationName, "Pillar Point, HMB", sizeof(gTides.stationName));

  memset(&gAlerts, 0, sizeof(gAlerts));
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

// ---------------- Weather, Tidecast & Alert Helpers ----------------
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
  if (theme == THEME_LIGHT) {
    // Medusko Warm Linen Light
    return {
      true,
      RGB565(244, 241, 234), // bg (#F4F1EA Warm Linen)
      RGB565(250, 248, 243), // topBar (#FAF8F3)
      RGB565(255, 255, 255), // wxCard (#FFFFFF)
      RGB565(203, 213, 225), // wxBorder (#CBD5E1)
      RGB565(255, 255, 255), // pwCard (#FFFFFF)
      RGB565(203, 213, 225), // pwBorder (#CBD5E1)
      RGB565(241, 245, 249), // tileBg (#F1F5F9)
      RGB565(15,  23,  42),  // textPri (#0F172A)
      RGB565(82,  96,  117), // textMuted (#526075)
      RGB565(2,   132, 199), // sky (#0284C7)
      RGB565(13,  148, 136), // teal (#0D9488)
      RGB565(186, 230, 253), // oceanFill (#BAE6FD)
      RGB565(5,   150, 105), // green (#059669)
      RGB565(209, 250, 229), // greenBg (#D1FAE5)
      RGB565(180, 83,  9),   // amber (#B45309)
      RGB565(254, 243, 199), // amberBg (#FEF3C7)
      RGB565(220, 38,  38),  // red (#DC2626)
      RGB565(254, 226, 226), // redBg (#FEE2E2)
      RGB565(124, 58,  237), // purple (#7C3AED)
      RGB565(237, 233, 254)  // purpleBg (#EDE9FE)
    };
  }
  if (theme == THEME_OLED_BLACK) {
    return {
      false, 0x0000, 0x0000, 0x0841, 0x2124, 0x0841, 0x2124, 0x1082,
      C_WHITE, C_MUTED, C_SKY, C_TEAL, C_OCEAN_FILL,
      C_GREEN, C_GREEN_BG, C_AMBER, C_AMBER_BG, C_RED, C_RED_BG, C_PURPLE, C_PURPLE_BG
    };
  }
  if (theme == THEME_OBSIDIAN) {
    return {
      false, 0x0862, 0x10A3, 0x10E4, 0x2987, 0x10C3, 0x2987, 0x1925,
      C_WHITE, C_MUTED, C_SKY, C_TEAL, C_OCEAN_FILL,
      C_GREEN, C_GREEN_BG, C_AMBER, C_AMBER_BG, C_RED, C_RED_BG, C_PURPLE, C_PURPLE_BG
    };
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
  return {
    false, 0x0862, wxBg, wxBg, wxBd, 0x10C3, 0x2987, 0x1925,
    C_WHITE, C_MUTED, C_SKY, C_TEAL, C_OCEAN_FILL,
    C_GREEN, C_GREEN_BG, C_AMBER, C_AMBER_BG, C_RED, C_RED_BG, C_PURPLE, C_PURPLE_BG
  };
}

void computeEnergySummary(EnergySnapshot &e) {
  if (!e.gridConnected) {
    strlcpy(e.summary, "OFF-GRID BACKUP ACTIVE", sizeof(e.summary));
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

// Civil UTC "YYYY-MM-DD HH:MM" parser (no TZ env mutation)
int64_t parseUtcYmdHm(const char* s) {
  if (!s || strlen(s) < 16) return 0;
  int y = atoi(s);
  int m = atoi(s + 5);
  int d = atoi(s + 8);
  int hh = atoi(s + 11);
  int mm = atoi(s + 14);
  if (y < 2020 || m < 1 || m > 12 || d < 1 || d > 31) return 0;

  // Howard Hinnant days-from-civil
  y -= (m <= 2) ? 1 : 0;
  const int era = (y >= 0 ? y : y - 399) / 400;
  const unsigned yoe = (unsigned)(y - era * 400);
  const unsigned doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
  const unsigned doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
  int64_t days = (int64_t)era * 146097 + (int64_t)doe - 719468;
  return days * 86400LL + hh * 3600LL + mm * 60LL;
}

// Civil "YYYY-MM-DD" to 3-letter weekday ("Sun".."Sat")
void weekdayShortFromYmd(const char* s, char* out, size_t outLen) {
  static const char* WDAYS[7] = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
  if (!s || strlen(s) < 10) {
    strlcpy(out, "---", outLen);
    return;
  }
  int y = atoi(s);
  int m = atoi(s + 5);
  int d = atoi(s + 8);
  if (y < 2020 || m < 1 || m > 12 || d < 1 || d > 31) {
    strlcpy(out, "---", outLen);
    return;
  }
  y -= (m <= 2) ? 1 : 0;
  const int era = (y >= 0 ? y : y - 399) / 400;
  const unsigned yoe = (unsigned)(y - era * 400);
  const unsigned doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
  const unsigned doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
  int64_t days = (int64_t)era * 146097 + (int64_t)doe - 719468; // 1970-01-01 was Thursday (4)
  int wday = (int)(((days + 4) % 7 + 7) % 7);
  strlcpy(out, WDAYS[wday], outLen);
}

static inline uint16_t lerp565(uint16_t c0, uint16_t c1, uint8_t t) {
  uint32_t r0 = (c0 >> 11) & 0x1F, g0 = (c0 >> 5) & 0x3F, b0 = c0 & 0x1F;
  uint32_t r1 = (c1 >> 11) & 0x1F, g1 = (c1 >> 5) & 0x3F, b1 = c1 & 0x1F;
  uint32_t inv = 255U - t;
  uint32_t r = (r0 * inv + r1 * t + 127U) / 255U;
  uint32_t g = (g0 * inv + g1 * t + 127U) / 255U;
  uint32_t b = (b0 * inv + b1 * t + 127U) / 255U;
  return (uint16_t)((r << 11) | (g << 5) | b);
}

// Tidecast TideHeightInterpolator smoothStep formula: p * p * (3 - 2 * p)
bool interpolateTideAt(int64_t tsUtc, const TideSnapshot &td, float &heightFtOut, bool &risingOut) {
  if (td.count < 2) return false;
  int prevIdx = -1;
  for (int i = 0; i < td.count - 1; i++) {
    if (td.pts[i].epochUtc <= tsUtc && td.pts[i + 1].epochUtc > tsUtc) {
      prevIdx = i;
      break;
    }
  }
  if (prevIdx < 0) return false;
  const TideExtremum &p0 = td.pts[prevIdx];
  const TideExtremum &p1 = td.pts[prevIdx + 1];
  int64_t span = p1.epochUtc - p0.epochUtc;
  if (span <= 0) return false;

  double prog = (double)(tsUtc - p0.epochUtc) / (double)span;
  if (prog < 0.0) prog = 0.0;
  if (prog > 1.0) prog = 1.0;
  double eased = prog * prog * (3.0 - 2.0 * prog);
  heightFtOut = p0.heightFt + (p1.heightFt - p0.heightFt) * (float)eased;
  risingOut = (p1.heightFt > p0.heightFt);
  return true;
}

void resolveTideStation(const AppSettings &cfg, char *idOut, size_t idLen, char *nameOut, size_t nameLen) {
  if (cfg.tideStationId[0] != '\0') {
    strlcpy(idOut, cfg.tideStationId, idLen);
    for (int i = 0; i < NUM_US_STATIONS; i++) {
      if (strcmp(cfg.tideStationId, US_TIDE_STATIONS[i].id) == 0) {
        strlcpy(nameOut, US_TIDE_STATIONS[i].name, nameLen);
        return;
      }
    }
    snprintf(nameOut, nameLen, "NOAA #%s", cfg.tideStationId);
    return;
  }

  float bestDist2 = 1e12f;
  int bestIdx = 0;
  float cosLat = cosf(cfg.latitude * (float)M_PI / 180.0f);
  for (int i = 0; i < NUM_US_STATIONS; i++) {
    float dLat = cfg.latitude - US_TIDE_STATIONS[i].lat;
    float dLon = (cfg.longitude - US_TIDE_STATIONS[i].lon) * cosLat;
    float d2 = dLat * dLat + dLon * dLon;
    if (d2 < bestDist2) {
      bestDist2 = d2;
      bestIdx = i;
    }
  }
  strlcpy(idOut, US_TIDE_STATIONS[bestIdx].id, idLen);
  strlcpy(nameOut, US_TIDE_STATIONS[bestIdx].name, nameLen);
}

void formatTimeHm(int hour24, int minute, bool use24Hour, bool compactAmPm, char *out, size_t outLen) {
  if (use24Hour) {
    snprintf(out, outLen, "%02d:%02d", hour24, minute);
  } else {
    int h12 = hour24 % 12;
    if (h12 == 0) h12 = 12;
    const char *ap = compactAmPm ? ((hour24 >= 12) ? "p" : "a") : ((hour24 >= 12) ? "PM" : "AM");
    snprintf(out, outLen, compactAmPm ? "%d:%02d%s" : "%d:%02d %s", h12, minute, ap);
  }
}

void formatStoredHm24(const char *hm24, bool use24Hour, char *out, size_t outLen) {
  if (!hm24 || strlen(hm24) < 5 || hm24[2] != ':') {
    strlcpy(out, hm24 ? hm24 : "--:--", outLen);
    return;
  }
  if (use24Hour) {
    strlcpy(out, hm24, outLen);
    return;
  }
  int hh = atoi(hm24);
  int mm = atoi(hm24 + 3);
  int h12 = hh % 12;
  if (h12 == 0) h12 = 12;
  snprintf(out, outLen, "%d:%02d%s", h12, mm, (hh >= 12) ? "PM" : "AM");
}

void refreshTideDerivedFields(TideSnapshot &td, float poolThreshFt, int32_t utcOffsetSec, bool use24Hour = false) {
  time_t nowUtc = time(nullptr);
  if (nowUtc < 1700000000L || td.count < 2) return;

  float hFt = 0.0f;
  bool ris = true;
  if (interpolateTideAt((int64_t)nowUtc, td, hFt, ris)) {
    td.currentHeightFt = hFt;
    td.rising = ris;
  }

  // Tidecast TidePoolingVisitWindowPolicy.centeredAroundLowTide (+-45 min around low <= threshold + 0.05ft)
  td.hasPoolWindow = false;
  td.poolWindowStr[0] = '\0';
  for (int i = 0; i < td.count; i++) {
    if (!td.pts[i].isHigh &&
        td.pts[i].epochUtc > ((int64_t)nowUtc - 2700LL) &&
        td.pts[i].heightFt <= (poolThreshFt + 0.05f)) {
      time_t wStart = (time_t)(td.pts[i].epochUtc - 2700LL + utcOffsetSec);
      time_t wEnd   = (time_t)(td.pts[i].epochUtc + 2700LL + utcOffsetSec);
      struct tm sTm, eTm;
      gmtime_r(&wStart, &sTm);
      gmtime_r(&wEnd,   &eTm);
      char sBuf[12], eBuf[12];
      formatTimeHm(sTm.tm_hour, sTm.tm_min, use24Hour, true, sBuf, sizeof(sBuf));
      formatTimeHm(eTm.tm_hour, eTm.tm_min, use24Hour, true, eBuf, sizeof(eBuf));
      snprintf(td.poolWindowStr, sizeof(td.poolWindowStr),
               "Pool %s-%s (%.1fft)",
               sBuf, eBuf, td.pts[i].heightFt);
      td.hasPoolWindow = true;
      break;
    }
  }
}

bool fetchNoaaTides(const AppSettings &cfg, int32_t utcOffsetSec, TideSnapshot &outTd) {
  time_t nowUtc = time(nullptr);
  if (nowUtc < 1700000000L) return false;

  // Start 24h earlier in UTC so current time always has a preceding Hi/Lo point
  time_t startUtc = nowUtc - 86400L;
  struct tm stTm;
  gmtime_r(&startUtc, &stTm);
  char beginDate[12];
  snprintf(beginDate, sizeof(beginDate), "%04d%02d%02d",
           stTm.tm_year + 1900, stTm.tm_mon + 1, stTm.tm_mday);

  char stId[12], stName[32];
  resolveTideStation(cfg, stId, sizeof(stId), stName, sizeof(stName));

  char url[260];
  snprintf(url, sizeof(url),
           "https://api.tidesandcurrents.noaa.gov/api/prod/datagetter?"
           "product=predictions&application=Hallstat_Tidecast&begin_date=%s&range=72"
           "&datum=MLLW&station=%s&time_zone=gmt&units=english&interval=hilo&format=json",
           beginDate, stId);

  NetworkClientSecure client;
  client.setInsecure();
  HTTPClient http;
  http.useHTTP10(true);
  http.setTimeout(7000);
  http.setFollowRedirects(HTTPC_DISABLE_FOLLOW_REDIRECTS);
  http.setUserAgent("Hallstat-Tidecast-ESP32S3/1.0 (+https://gettidecast.com)");

  if (!http.begin(client, url)) return false;
  if (http.GET() != 200) {
    http.end();
    return false;
  }
  String body = http.getString();
  http.end();

  JsonDocument doc;
  if (deserializeJson(doc, body)) return false;
  JsonArray preds = doc["predictions"].as<JsonArray>();
  if (preds.isNull() || preds.size() < 2) return false;

  TideSnapshot parsed = {};
  strlcpy(parsed.stationId, stId, sizeof(parsed.stationId));
  strlcpy(parsed.stationName, stName, sizeof(parsed.stationName));
  parsed.count = 0;

  for (JsonObject p : preds) {
    if (parsed.count >= MAX_TIDE_EXTREMA) break;
    const char* tStr = p["t"] | "";
    const char* vStr = p["v"] | "0";
    const char* tp   = p["type"] | "L";
    int64_t ep = parseUtcYmdHm(tStr);
    if (ep <= 0) continue;
    parsed.pts[parsed.count].epochUtc = ep;
    parsed.pts[parsed.count].heightFt = atof(vStr);
    parsed.pts[parsed.count].isHigh   = (tp[0] == 'H' || tp[0] == 'h');
    parsed.count++;
  }
  if (parsed.count < 2) return false;

  parsed.valid = true;
  parsed.updatedMs = millis();
  refreshTideDerivedFields(parsed, cfg.poolThresholdFt, utcOffsetSec, cfg.use24Hour);
  outTd = parsed;
  return true;
}

// ---------------- NOAA / NWS Critical Weather & Marine Alerts (3.3) ----------------
bool fetchNwsAlerts(const AppSettings &cfg, AlertSnapshot &ioAlerts, bool &outNewSevere) {
  outNewSevere = false;
  float lat = roundf(cfg.latitude * 100.0f) / 100.0f;
  float lon = roundf(cfg.longitude * 100.0f) / 100.0f;

  // NWS active alerts endpoint covers US states, coasts & territories
  if (lat < 17.0f || lat > 72.0f || lon > -64.0f || lon < -179.0f) {
    ioAlerts.nwsCount = 0;
    ioAlerts.maxSeverity = SEV_NONE;
    return true;
  }

  char url[140];
  snprintf(url, sizeof(url), "https://api.weather.gov/alerts/active?point=%.2f,%.2f", lat, lon);

  NetworkClientSecure client;
  client.setInsecure();
  HTTPClient http;
  http.useHTTP10(true);
  http.setTimeout(7000);
  http.setFollowRedirects(HTTPC_DISABLE_FOLLOW_REDIRECTS);
  http.setUserAgent("Hallstat-Tidecast-ESP32S3/1.0 (support@medusko.com)");

  if (!http.begin(client, url)) return false;
  if (http.GET() != 200) {
    http.end();
    return false;
  }

  // Stream filter keeps RAM under 2 KB even when NWS returns multi-zone text descriptions
  JsonDocument filter;
  JsonObject fProps = filter["features"][0]["properties"].to<JsonObject>();
  fProps["status"]   = true;
  fProps["event"]    = true;
  fProps["severity"] = true;
  fProps["headline"] = true;

  JsonDocument doc;
  DeserializationError err = deserializeJson(doc, *http.getStreamPtr(), DeserializationOption::Filter(filter));
  http.end();
  if (err) return false;

  JsonArray feats = doc["features"].as<JsonArray>();
  int cnt = 0;
  uint8_t maxSev = SEV_NONE;
  uint32_t sig = 2166136261u;
  HazardItem tempItems[MAX_NWS_ALERTS] = {};

  if (!feats.isNull()) {
    for (JsonObject f : feats) {
      if (cnt >= MAX_NWS_ALERTS) break;
      JsonObject pr = f["properties"];
      if (pr.isNull()) continue;
      // Tidecast conservative CAP policy: require status == "Actual"
      const char* status = pr["status"] | "";
      if (strcmp(status, "Actual") != 0) continue;

      const char* ev  = pr["event"] | "Weather Alert";
      const char* sev = pr["severity"] | "Moderate";
      const char* hdl = pr["headline"] | ev;

      String sevLow = String(sev);
      sevLow.toLowerCase();
      uint8_t sCode = SEV_ADVISORY;
      if (sevLow.indexOf("extreme") >= 0)     sCode = SEV_EXTREME;
      else if (sevLow.indexOf("severe") >= 0) sCode = SEV_SEVERE;
      else if (sevLow.indexOf("moderate") >= 0) sCode = SEV_MODERATE;

      tempItems[cnt].severity = sCode;
      strlcpy(tempItems[cnt].event, ev, sizeof(tempItems[cnt].event));
      strlcpy(tempItems[cnt].headline, hdl, sizeof(tempItems[cnt].headline));
      if (sCode > maxSev) maxSev = sCode;

      for (const char* c = ev; *c; c++) {
        sig ^= (uint8_t)(*c);
        sig *= 16777619u;
      }
      cnt++;
    }
  }

  // Sort highest severity first
  for (int i = 0; i < cnt - 1; i++) {
    for (int j = i + 1; j < cnt; j++) {
      if (tempItems[j].severity > tempItems[i].severity) {
        HazardItem sw = tempItems[i];
        tempItems[i] = tempItems[j];
        tempItems[j] = sw;
      }
    }
  }

  if (maxSev >= SEV_SEVERE && sig != ioAlerts.alertSignature) {
    outNewSevere = true;
    ioAlerts.borderDismissed = false;
  }
  ioAlerts.nwsCount = cnt;
  ioAlerts.maxSeverity = maxSev;
  ioAlerts.alertSignature = sig;
  memcpy(ioAlerts.items, tempItems, sizeof(tempItems));
  ioAlerts.updatedMs = millis();
  return true;
}

// ---------------- Static Precipitation Radar Map Compositor (Core 0 -> PSRAM) ----------------
struct TileBlitContext {
  int destX;
  int destY;
  int scale;
  bool isRadar;
  bool invertToDark;
  uint32_t echoCount;
};

static inline uint16_t blendRadar565(uint16_t bg, uint16_t fg) {
  uint32_t r = (((bg >> 11) & 0x1F) * 3 + ((fg >> 11) & 0x1F) * 5) >> 3;
  uint32_t g = (((bg >> 5)  & 0x3F) * 3 + ((fg >> 5)  & 0x3F) * 5) >> 3;
  uint32_t b = (( bg        & 0x1F) * 3 + ( fg        & 0x1F) * 5) >> 3;
  return (uint16_t)((r << 11) | (g << 5) | b);
}

static inline uint16_t darkFilterOsm565(uint16_t px) {
  uint8_t r = ((px >> 11) & 0x1F) << 3;
  uint8_t g = ((px >> 5)  & 0x3F) << 2;
  uint8_t b = ( px        & 0x1F) << 3;

  // OpenStreetMap ocean & bay water is light blue ~(170, 211, 223): render as deep midnight ocean
  if (b > r + 18 && g > r + 10) {
    return RGB565(11, 22, 38);
  }
  uint16_t lum = (uint16_t)((r * 77U + g * 150U + b * 29U) >> 8);
  // Dark OSM text labels & borders (lum < 135): invert to crisp silver-slate
  if (lum < 135) {
    uint8_t v = (uint8_t)min(232, 232 - (int)lum + 34);
    return RGB565((v * 9) / 10, (v * 19) / 20, v);
  }
  // Land, parks, and roads: rich Dark Obsidian charcoal with subtle warm highway contrast
  uint8_t inv = (uint8_t)max(18, (255 - (int)lum) + 18);
  if (r > b + 35 && lum < 235) {
    return RGB565(min(96, (int)inv + 36), min(82, (int)inv + 22), min(74, (int)inv + 12));
  }
  return RGB565(((int)inv * 3) / 4 + 10, ((int)inv * 17) / 20 + 14, min(68, (int)inv + 22));
}

int pngTileDrawCallback(PNGDRAW *pDraw) {
  TileBlitContext *ctx = (TileBlitContext *)pDraw->pUser;
  if (!ctx || !gMapWorkBuf || !gPng || pDraw->iWidth > 256) return 0;

  uint16_t line565[256];
  gPng->getLineAsRGB565(pDraw, line565, PNG_RGB565_LITTLE_ENDIAN, 0x00000000);

  if (!ctx->isRadar) {
    int py = ctx->destY + pDraw->y;
    if (py < 0 || py >= MAP_H) return 1;
    uint16_t *rowOut = gMapWorkBuf + py * MAP_W;
    for (int i = 0; i < pDraw->iWidth; i++) {
      int px = ctx->destX + i;
      if (px >= 0 && px < MAP_W) {
        rowOut[px] = ctx->invertToDark ? darkFilterOsm565(line565[i]) : line565[i];
      }
    }
  } else {
    uint8_t mask[36] = {0};
    if (!gPng->getAlphaMask(pDraw, mask, 24)) return 1;
    int sc = ctx->scale;
    int basePy = ctx->destY + pDraw->y * sc;
    if (basePy + sc <= 0 || basePy >= MAP_H) return 1;
    int pyStart = max(0, basePy);
    int pyEnd   = min(MAP_H, basePy + sc);

    for (int i = 0; i < pDraw->iWidth; i++) {
      if ((mask[i >> 3] & (0x80 >> (i & 7))) == 0) continue;
      uint16_t radCol = line565[i];
      int basePx = ctx->destX + i * sc;
      if (basePx + sc <= 0 || basePx >= MAP_W) continue;
      int pxStart = max(0, basePx);
      int pxEnd   = min(MAP_W, basePx + sc);

      for (int py = pyStart; py < pyEnd; py++) {
        uint16_t *rowOut = gMapWorkBuf + py * MAP_W;
        for (int px = pxStart; px < pxEnd; px++) {
          rowOut[px] = blendRadar565(rowOut[px], radCol);
          ctx->echoCount++;
        }
      }
    }
  }
  return 1;
}

int downloadBinaryHttps(NetworkClientSecure &client, const char* url, uint8_t *buf, size_t maxLen) {
  HTTPClient http;
  http.useHTTP10(true);
  http.setTimeout(6000);
  http.setFollowRedirects(HTTPC_DISABLE_FOLLOW_REDIRECTS);
  http.setUserAgent("Hallstat-ESP32S3/1.0 (+https://medusko.com)");
  if (!http.begin(client, url)) return -1;
  if (http.GET() != 200) {
    http.end();
    return -1;
  }
  NetworkClient *stream = http.getStreamPtr();
  size_t total = 0;
  unsigned long t0 = millis();
  while ((http.connected() || stream->available() > 0) && (millis() - t0 < 6000)) {
    int avail = stream->available();
    if (avail > 0) {
      size_t toRead = min((size_t)avail, maxLen - total);
      if (toRead == 0) {
        http.end();
        return -1;
      }
      int got = stream->readBytes(buf + total, toRead);
      if (got > 0) {
        total += (size_t)got;
        t0 = millis();
      }
    } else {
      vTaskDelay(pdMS_TO_TICKS(5));
    }
  }
  http.end();
  return (total > 64) ? (int)total : -1;
}

static int32_t floorDiv256(int32_t v) {
  return (v >= 0) ? (v / 256) : ((v - 255) / 256);
}

static int wrapTileX(int tx, int zoom) {
  int n = 1 << zoom;
  return ((tx % n) + n) % n;
}

bool fetchAndBuildMap(const AppSettings &inCfg, int32_t utcOffsetSec) {
  if (!gMapCanvas || !gMapWorkBuf || !gTileDlBuf || !gPng) return false;

  // Brief 220ms settle window so rapid +/- zoom taps coalesce cleanly onto the final zoom
  uint32_t seqStart = gMapReqSeq;
  vTaskDelay(pdMS_TO_TICKS(220));
  if (gMapReqSeq != seqStart) {
    gMapRefreshReq = true;
    return false;
  }

  AppSettings cfg;
  xSemaphoreTake(stateMutex, portMAX_DELAY);
  cfg = gSettings;
  gMapInfo.loading = true;
  xSemaphoreGive(stateMutex);

  float lat = constrain(roundf(cfg.latitude * 100.0f) / 100.0f, -83.0f, 83.0f);
  float lon = constrain(roundf(cfg.longitude * 100.0f) / 100.0f, -180.0f, 180.0f);
  int zoom = constrain((int)cfg.mapZoom, 5, 11);

  bool lightMap = (cfg.theme == THEME_LIGHT);
  uint16_t mapClear = lightMap ? RGB565(236, 240, 244) : 0x0862;
  for (int row = 0; row < MAP_H; row++) {
    uint16_t *rPtr = gMapWorkBuf + row * MAP_W;
    for (int col = 0; col < MAP_W; col++) rPtr[col] = mapClear;
    if ((row & 31) == 31) vTaskDelay(pdMS_TO_TICKS(1));
  }

  double n = (double)(1 << zoom);
  double worldX = ((lon + 180.0) / 360.0) * n * 256.0;
  double latRad = (double)lat * M_PI / 180.0;
  double worldY = (1.0 - log(tan(latRad) + 1.0 / cos(latRad)) / M_PI) * 0.5 * n * 256.0;

  int32_t vpLeft = (int32_t)llround(worldX) - MAP_W / 2;
  int32_t vpTop  = (int32_t)llround(worldY) - MAP_H / 2;

  int txMin = floorDiv256(vpLeft);
  int txMax = floorDiv256(vpLeft + MAP_W - 1);
  int tyMin = max(0, (int)floorDiv256(vpTop));
  int tyMax = min((1 << zoom) - 1, (int)floorDiv256(vpTop + MAP_H - 1));

  NetworkClientSecure client;
  client.setInsecure();

  int decodedBaseTiles = 0;
  for (int ty = tyMin; ty <= tyMax; ty++) {
    for (int tx = txMin; tx <= txMax; tx++) {
      if (gMapReqSeq != seqStart) {
        gMapRefreshReq = true;
        return false;
      }
      int wrappedTx = wrapTileX(tx, zoom);
      char url[140];
      // 100% keyless OpenStreetMap PNG tiles only (never use API-key tile providers)
      snprintf(url, sizeof(url), "https://tile.openstreetmap.org/%d/%d/%d.png",
               zoom, wrappedTx, ty);
      int len = downloadBinaryHttps(client, url, gTileDlBuf, TILE_DL_MAX);
      if (len > 0) {
        TileBlitContext ctx = {tx * 256 - (int)vpLeft, ty * 256 - (int)vpTop, 1, false, !lightMap, 0};
        if (gPng->openRAM(gTileDlBuf, len, pngTileDrawCallback) == PNG_SUCCESS) {
          gPng->decode(&ctx, 0);
          gPng->close();
          decodedBaseTiles++;
        }
      }
      vTaskDelay(pdMS_TO_TICKS(12));
    }
  }

  if (decodedBaseTiles == 0) {
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    gMapInfo.loading = false;
    xSemaphoreGive(stateMutex);
    return false;
  }

  if (gMapReqSeq != seqStart) {
    gMapRefreshReq = true;
    return false;
  }

  char radarTimeBuf[16] = "Dry";
  uint32_t totalEchoes = 0;
  {
    HTTPClient rvHttp;
    rvHttp.useHTTP10(true);
    rvHttp.setTimeout(5000);
    rvHttp.setFollowRedirects(HTTPC_DISABLE_FOLLOW_REDIRECTS);
    if (rvHttp.begin(client, "https://api.rainviewer.com/public/weather-maps.json")) {
      if (rvHttp.GET() == 200) {
        JsonDocument rvDoc;
        if (!deserializeJson(rvDoc, rvHttp.getString())) {
          const char* host = rvDoc["host"] | "https://tilecache.rainviewer.com";
          JsonArray past = rvDoc["radar"]["past"].as<JsonArray>();
          if (!past.isNull() && past.size() > 0) {
            JsonObject latest = past[past.size() - 1];
            const char* path = latest["path"] | "";
            int64_t epoch = latest["time"] | 0;
            if (epoch > 0) {
              time_t locT = (time_t)epoch + utcOffsetSec;
              struct tm lt;
              gmtime_r(&locT, &lt);
              snprintf(radarTimeBuf, sizeof(radarTimeBuf), "%02d:%02d", lt.tm_hour, lt.tm_min);
            }
            if (path[0] != '\0') {
              int rZoom = min(7, zoom);
              int scale = 1 << (zoom - rZoom);
              int rTilePx = 256 * scale;

              int rTxMin = (vpLeft >= 0) ? (int)(vpLeft / rTilePx) : (int)((vpLeft - rTilePx + 1) / rTilePx);
              int rTxMax = (vpLeft + MAP_W - 1 >= 0) ? (int)((vpLeft + MAP_W - 1) / rTilePx)
                                                     : (int)((vpLeft + MAP_W - rTilePx) / rTilePx);
              int rTyMin = max(0, (vpTop >= 0) ? (int)(vpTop / rTilePx) : (int)((vpTop - rTilePx + 1) / rTilePx));
              int rTyMax = min((1 << rZoom) - 1, (int)((vpTop + MAP_H - 1) / rTilePx));

              for (int rty = rTyMin; rty <= rTyMax; rty++) {
                for (int rtx = rTxMin; rtx <= rTxMax; rtx++) {
                  if (gMapReqSeq != seqStart) {
                    rvHttp.end();
                    gMapRefreshReq = true;
                    return false;
                  }
                  int wRtx = wrapTileX(rtx, rZoom);
                  char rUrl[196];
                  snprintf(rUrl, sizeof(rUrl), "%s%s/256/%d/%d/%d/2/1_1.png",
                           host, path, rZoom, wRtx, rty);
                  int rLen = downloadBinaryHttps(client, rUrl, gTileDlBuf, TILE_DL_MAX);
                  if (rLen > 0) {
                    TileBlitContext rCtx = {rtx * rTilePx - (int)vpLeft, rty * rTilePx - (int)vpTop, scale, true, false, 0};
                    if (gPng->openRAM(gTileDlBuf, rLen, pngTileDrawCallback) == PNG_SUCCESS) {
                      gPng->decode(&rCtx, 0);
                      gPng->close();
                      totalEchoes += rCtx.echoCount;
                    }
                  }
                  vTaskDelay(pdMS_TO_TICKS(12));
                }
              }
            }
          }
        }
      }
      rvHttp.end();
    }
  }

  if (gMapReqSeq != seqStart) {
    gMapRefreshReq = true;
    return false;
  }

  // Pace PSRAM copy in 32-row slices so ST7701 RGB DMA scanout stays tear-free
  for (int row = 0; row < MAP_H; row += 32) {
    int rows = min(32, MAP_H - row);
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    memcpy(gMapCanvas + row * MAP_W, gMapWorkBuf + row * MAP_W, (size_t)rows * MAP_W * sizeof(uint16_t));
    xSemaphoreGive(stateMutex);
    vTaskDelay(pdMS_TO_TICKS(1));
  }

  xSemaphoreTake(stateMutex, portMAX_DELAY);
  gMapInfo.ready = true;
  gMapInfo.loading = false;
  gMapInfo.zoom = (uint8_t)zoom;
  gMapInfo.centerLat = lat;
  gMapInfo.centerLon = lon;
  gMapInfo.hasEchoes = (totalEchoes > 32);
  strlcpy(gMapInfo.radarTimeStr, radarTimeBuf, sizeof(gMapInfo.radarTimeStr));
  gMapInfo.updatedMs = millis();
  xSemaphoreGive(stateMutex);

  Serial.printf("[Map] Composited z%d (%d base tiles, radar %s, echoes=%lu)\n",
                zoom, decodedBaseTiles, radarTimeBuf, (unsigned long)totalEchoes);
  gUiDirty = true;
  return true;
}

// ---------------- Wake-on-LAN UDP Port 9 Magic Packet Check ----------------
void pollWakeOnLanPacket() {
  if (!gWolListening) return;
  int pktSize = wolUdp.parsePacket();
  if (pktSize <= 0) return;

  uint8_t buf[128];
  int len = wolUdp.read(buf, sizeof(buf));
  if (len < 102) return;
  for (int i = 0; i < 6; i++) {
    if (buf[i] != 0xFF) return;
  }

  bool matchOwn = true;
  bool matchBcast = true;
  for (int rep = 0; rep < 16; rep++) {
    for (int b = 0; b < 6; b++) {
      uint8_t v = buf[6 + rep * 6 + b];
      if (v != gStationMac[b]) matchOwn = false;
      if (v != 0xFF) matchBcast = false;
    }
  }
  if (matchOwn || matchBcast) {
    setScreenSleep(false, "UDP Port 9 Wake-on-LAN Magic Packet");
    gForceRefresh = true;
  }
}

// ---------------- Weather, Forecast & Powerwall Polling (Core 0) ----------------
static inline bool isPrecipWeatherCode(int code) {
  return (code >= 51 && code <= 67) || (code >= 71 && code <= 77) ||
         (code >= 80 && code <= 86) || (code >= 95);
}

bool fetchOpenMeteo(const AppSettings &cfg, WeatherSnapshot &outWx, ForecastSnapshot &outFc) {
  float lat = roundf(cfg.latitude * 100.0f) / 100.0f;
  float lon = roundf(cfg.longitude * 100.0f) / 100.0f;
  const char* tUnit = cfg.useFahrenheit ? "fahrenheit" : "celsius";
  const char* wUnit = cfg.useFahrenheit ? "mph" : "kmh";

  char url[640];
  snprintf(url, sizeof(url),
           "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
           "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m,wind_direction_10m,shortwave_radiation,precipitation"
           "&hourly=temperature_2m,precipitation_probability,precipitation,weather_code,is_day"
           "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_sum,precipitation_probability_max"
           "&precipitation_unit=mm&temperature_unit=%s&wind_speed_unit=%s&timezone=auto&forecast_days=7",
           lat, lon, tUnit, wUnit);

  NetworkClientSecure client;
  client.setInsecure();
  HTTPClient http;
  http.setTimeout(8000);
  http.setFollowRedirects(HTTPC_DISABLE_FOLLOW_REDIRECTS);
  http.setUserAgent("Hallstat-ESP32S3/1.0");

  if (!http.begin(client, url)) return false;
  if (http.GET() != 200) {
    http.end();
    return false;
  }
  String payload = http.getString();
  http.end();

  JsonDocument doc;
  if (deserializeJson(doc, payload)) return false;
  JsonObject cur = doc["current"];
  JsonObject hr  = doc["hourly"];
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
  float curPrecipMm  = max(0.0f, (float)(cur["precipitation"] | 0.0f));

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

  // Parse 24-hour today timeline, REST OF DAY hourly cards, and NEXT DAYS multi-day forecast
  if (!hr.isNull()) {
    JsonArray hTime   = hr["time"];
    JsonArray hTemp   = hr["temperature_2m"];
    JsonArray hProb   = hr["precipitation_probability"];
    JsonArray hPrecip = hr["precipitation"];
    JsonArray hCode   = hr["weather_code"];
    JsonArray hIsDay  = hr["is_day"];
    int totalHours = (int)hTime.size();

    const char* curTimeStr = cur["time"] | "";
    const char* tCur = strchr(curTimeStr, 'T');
    int curHour = tCur ? constrain(atoi(tCur + 1), 0, 23) : 12;

    int dayStartIdx = 0;
    if (strlen(curTimeStr) >= 10 && totalHours >= 48) {
      for (int idx = 0; idx <= totalHours - 24; idx += 24) {
        const char* ht = hTime[idx] | "";
        if (strncmp(curTimeStr, ht, 10) == 0) {
          dayStartIdx = idx;
          break;
        }
      }
    }
    int curIdx = constrain(dayStartIdx + curHour, 0, max(0, totalHours - 1));

    ForecastSnapshot parsedFc;
    memset(&parsedFc, 0, sizeof(parsedFc));
    parsedFc.valid = (totalHours >= 24);
    parsedFc.fetchedHour = (uint8_t)curHour;

    float sumMm = 0.0f;
    float bestMm = 0.0f;
    uint8_t bestMmHour = (uint8_t)curHour;
    uint8_t bestProb = 0;
    uint8_t bestProbHour = (uint8_t)curHour;

    for (int h = 0; h < 24; h++) {
      int srcIdx = dayStartIdx + h;
      HourlyForecastPoint &pt = parsedFc.today24[h];
      pt.isNow = (h == curHour);
      pt.hour = (uint8_t)h;
      if (srcIdx < totalHours) {
        pt.temp        = hTemp[srcIdx] | outWx.temp;
        pt.prob        = (uint8_t)constrain((int)(hProb[srcIdx] | 0), 0, 100);
        pt.precipMm    = max(0.0f, (float)(hPrecip[srcIdx] | 0.0f));
        pt.weatherCode = (int16_t)(hCode[srcIdx] | 0);
        pt.isDay       = ((int)(hIsDay[srcIdx] | 1)) == 1;
      } else {
        pt.temp        = outWx.temp;
        pt.weatherCode = (int16_t)outWx.weatherCode;
        pt.isDay       = outWx.isDay;
      }
      if (h == curHour && curPrecipMm > pt.precipMm) {
        pt.precipMm = curPrecipMm;
      }
      sumMm += pt.precipMm;
      if (pt.precipMm > bestMm) {
        bestMm = pt.precipMm;
        bestMmHour = (uint8_t)h;
      }
      if (pt.prob > bestProb) {
        bestProb = pt.prob;
        bestProbHour = (uint8_t)h;
      }
    }

    if (!dly.isNull()) {
      float dlySum = max(0.0f, (float)(dly["precipitation_sum"][0] | 0.0f));
      if (dlySum > sumMm) sumMm = dlySum;
      uint8_t dlyProb = (uint8_t)constrain((int)(dly["precipitation_probability_max"][0] | 0), 0, 100);
      if (dlyProb > bestProb) bestProb = dlyProb;
    }

    parsedFc.todayTotalMm = sumMm;
    parsedFc.todayMaxProb = bestProb;
    parsedFc.peakMm       = bestMm;
    parsedFc.peakHour     = bestMmHour;
    parsedFc.peakProbHour = bestProbHour;

    // REST OF DAY: Now + next 4 hours
    int rCount = 0;
    uint8_t nextHoursMaxProb = 0;
    float nextHoursPeakMm = 0.0f;
    for (int i = 0; i < FORECAST_REST_COUNT && (curIdx + i) < totalHours; i++) {
      int srcIdx = curIdx + i;
      HourlyForecastPoint &rp = parsedFc.restOfDay[i];
      rp.isNow = (i == 0);
      const char* ht = hTime[srcIdx] | "";
      const char* th = strchr(ht, 'T');
      rp.hour = (uint8_t)(th ? constrain(atoi(th + 1), 0, 23) : ((curHour + i) % 24));
      if (i == 0) {
        rp.temp        = outWx.temp;
        rp.weatherCode = (int16_t)outWx.weatherCode;
        rp.isDay       = outWx.isDay;
        rp.prob        = parsedFc.today24[curHour].prob;
        rp.precipMm    = max(curPrecipMm, parsedFc.today24[curHour].precipMm);
      } else {
        rp.temp        = hTemp[srcIdx] | outWx.temp;
        rp.weatherCode = (int16_t)(hCode[srcIdx] | 0);
        rp.isDay       = ((int)(hIsDay[srcIdx] | 1)) == 1;
        rp.prob        = (uint8_t)constrain((int)(hProb[srcIdx] | 0), 0, 100);
        rp.precipMm    = max(0.0f, (float)(hPrecip[srcIdx] | 0.0f));
      }
      if (rp.prob > nextHoursMaxProb) nextHoursMaxProb = rp.prob;
      if (rp.precipMm > nextHoursPeakMm) nextHoursPeakMm = rp.precipMm;
      rCount++;
    }
    parsedFc.restCount = rCount;

    // NEXT DAYS: upcoming 6 days (daily indices 1..6)
    int dCount = 0;
    if (!dly.isNull()) {
      JsonArray dTime = dly["time"];
      JsonArray dCode = dly["weather_code"];
      JsonArray dMax  = dly["temperature_2m_max"];
      JsonArray dMin  = dly["temperature_2m_min"];
      JsonArray dProb = dly["precipitation_probability_max"];
      JsonArray dSum  = dly["precipitation_sum"];
      int totalDays = (int)dTime.size();
      int startDay = (dayStartIdx >= 24) ? 2 : 1;
      for (int d = startDay; d < totalDays && dCount < FORECAST_DAYS_COUNT; d++) {
        DailyForecastPoint &dp = parsedFc.nextDays[dCount];
        weekdayShortFromYmd(dTime[d] | "", dp.dayName, sizeof(dp.dayName));
        dp.weatherCode = (int16_t)(dCode[d] | 0);
        dp.prob        = (uint8_t)constrain((int)(dProb[d] | 0), 0, 100);
        dp.lowTemp     = dMin[d] | outWx.lowTemp;
        dp.highTemp    = dMax[d] | outWx.highTemp;
        dp.precipSumMm = max(0.0f, (float)(dSum[d] | 0.0f));
        dCount++;
      }
    }
    parsedFc.daysCount = dCount;

    parsedFc.activeNow = (curPrecipMm >= 0.05f) ||
                         (parsedFc.today24[curHour].precipMm >= 0.08f) ||
                         isPrecipWeatherCode(outWx.weatherCode);
    parsedFc.showPrecipGraph = parsedFc.activeNow ||
                               (parsedFc.todayTotalMm >= 0.12f) ||
                               (parsedFc.peakMm >= 0.08f) ||
                               (parsedFc.todayMaxProb >= 15) ||
                               (nextHoursPeakMm >= 0.08f) ||
                               (nextHoursMaxProb >= 20);
    parsedFc.updatedMs = millis();
    outFc = parsedFc;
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
  if (cfg.apiToken[0] != '\0') http.addHeader("X-Hallstat-Token", cfg.apiToken);
  if (cfg.gwHost[0] != '\0' && isAllowedPrivateLanHost(String(cfg.gwHost))) {
    http.addHeader("X-Powerwall-Host", cfg.gwHost);
  }

  if (http.GET() != 200) {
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

  if (strcmp(gGwTokenHost, hostStr.c_str()) != 0) {
    gGwToken[0] = '\0';
    strlcpy(gGwTokenHost, hostStr.c_str(), sizeof(gGwTokenHost));
  }

  NetworkClientSecure client;
  client.setInsecure();

  if (gGwToken[0] == '\0' && cfg.gwPass[0] != '\0') {
    if (gGwLoginBlockedUntilMs != 0 && (long)(millis() - gGwLoginBlockedUntilMs) < 0) return false;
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
          strlcpy(gGwToken, respDoc["token"] | "", sizeof(gGwToken));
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
    if (WiFi.status() != WL_CONNECTED) WiFi.disconnect(false, false);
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
    // WIFI_PS_MIN_MODEM is mandatory on ESP32-S3 so Wi-Fi & BLE share the 2.4 GHz radio
    WiFi.setSleep(WIFI_PS_MIN_MODEM);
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
    WiFi.setSleep(WIFI_PS_MIN_MODEM);
    WiFi.setTxPower(WIFI_POWER_15dBm);
    gApActive = false;
    Serial.println("[Wi-Fi] Setup Hotspot stopped (dedicated STA radio + BLE coexistence).");
    gUiDirty = true;
  }
}

void networkTask(void *param) {
  unsigned long lastWxFetch     = 0;
  unsigned long lastEnergyFetch = 0;
  unsigned long lastAlertFetch  = 0;
  unsigned long lastTideFetch   = 0;
  unsigned long lastMapFetch    = 0;
  unsigned long lastAutoRetryMs = 0;
  bool ntpConfigured = false;

  runWifiScanOnCore0();
  gWifiReconnectReq = true;

  for (;;) {
    AppSettings cfg;
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    cfg = gSettings;
    if (gAlerts.testSimActive && (long)(millis() - gAlerts.testSimExpiresMs) >= 0) {
      gAlerts.testSimActive = false;
      gUiDirty = true;
    }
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
        WiFi.setSleep(WIFI_PS_MIN_MODEM);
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
        WiFi.macAddress(gStationMac);
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        strlcpy(gLanIp, WiFi.localIP().toString().c_str(), sizeof(gLanIp));
        strlcpy(gConnectedSsid, WiFi.SSID().c_str(), sizeof(gConnectedSsid));
        strlcpy(gMacStr, WiFi.macAddress().c_str(), sizeof(gMacStr));
        snprintf(gWifiStatusMsg, sizeof(gWifiStatusMsg), "Connected (%s)", gLanIp);
        xSemaphoreGive(stateMutex);

        if (!gManualApEnabled) ensureSoftApState(false);
        if (!ntpConfigured) {
          configTime(0, 0, "pool.ntp.org", "time.cloudflare.com");
          MDNS.begin("hallstat-panel");
          ntpConfigured = true;
        }
        if (!gWolListening) {
          wolUdp.begin(9);
          gWolListening = true;
        }
        Serial.printf("[Wi-Fi] Connected! SSID='%s' IP=%s MAC=%s\n", gConnectedSsid, gLanIp, gMacStr);
        gForceRefresh = true;
        gMapRefreshReq = true;
        gTideRefreshReq = true;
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
        ensureSoftApState(true);
        gUiDirty = true;
      }
    }

    if (!gWifiConnected && !gWifiConnecting && cfg.wifiSsid[0] != '\0' &&
        isCarouselView(currentView) &&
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
        WiFi.macAddress(gStationMac);
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        strlcpy(gLanIp, WiFi.localIP().toString().c_str(), sizeof(gLanIp));
        strlcpy(gConnectedSsid, WiFi.SSID().c_str(), sizeof(gConnectedSsid));
        strlcpy(gMacStr, WiFi.macAddress().c_str(), sizeof(gMacStr));
        xSemaphoreGive(stateMutex);
        if (!ntpConfigured) {
          configTime(0, 0, "pool.ntp.org", "time.cloudflare.com");
          MDNS.begin("hallstat-panel");
          ntpConfigured = true;
        }
        if (!gWolListening) {
          wolUdp.begin(9);
          gWolListening = true;
        }
        gForceRefresh = true;
        gMapRefreshReq = true;
        gTideRefreshReq = true;
      }
      gUiDirty = true;
    }

    if (nowConn) {
      unsigned long now = millis();
      // Critical outage & NWS alerts continue checking lightly every 2 minutes even when screen sleeps
      // if alertAutoWake is enabled, so an emergency outage or storm warning can wake the display!
      bool checkCriticalInSleep = gScreenSleeping && cfg.alertAutoWake;
      bool doEn   = (!gScreenSleeping && (gForceRefresh || lastEnergyFetch == 0 || (now - lastEnergyFetch >= 15000UL)))
                 || (checkCriticalInSleep && (now - lastEnergyFetch >= 45000UL));
      bool doAlrt = (!gScreenSleeping && (gForceRefresh || lastAlertFetch == 0 || (now - lastAlertFetch >= 180000UL)))
                 || (checkCriticalInSleep && (now - lastAlertFetch >= 180000UL));
      bool doWx   = !gScreenSleeping && (gForceRefresh || lastWxFetch == 0 || (now - lastWxFetch >= 300000UL));
      bool doTide = !gScreenSleeping && (gTideRefreshReq || gForceRefresh || lastTideFetch == 0 || (now - lastTideFetch >= 1800000UL));
      bool doMap  = !gScreenSleeping && (gMapRefreshReq || gForceRefresh || lastMapFetch == 0 || (now - lastMapFetch >= 600000UL));

      if (!gScreenSleeping) {
        gForceRefresh = false;
        gTideRefreshReq = false;
        gMapRefreshReq = false;
      }

      if (doWx) {
        WeatherSnapshot tmpWx;
        ForecastSnapshot tmpFc;
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        tmpWx = gWeather;
        tmpFc = gForecast;
        xSemaphoreGive(stateMutex);

        if (fetchOpenMeteo(cfg, tmpWx, tmpFc)) {
          xSemaphoreTake(stateMutex, portMAX_DELAY);
          gWeather  = tmpWx;
          gForecast = tmpFc;
          xSemaphoreGive(stateMutex);
          lastWxFetch = millis();
          Serial.printf("[Weather] %s %.1f%s (precipGraph=%d, total=%.2fmm, maxProb=%u%%)\n",
                        cfg.cityName, tmpWx.temp, cfg.useFahrenheit ? "F" : "C",
                        tmpFc.showPrecipGraph ? 1 : 0, tmpFc.todayTotalMm, (unsigned)tmpFc.todayMaxProb);
          gUiDirty = true;
        } else {
          lastWxFetch = millis() - 270000UL;
        }
      }

      if (doEn) {
        EnergySnapshot tmpEn;
        bool prevOutage = false;
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        tmpEn = gEnergy;
        prevOutage = gAlerts.gridOutage;
        xSemaphoreGive(stateMutex);

        bool gotLive = fetchEnergyFromProxy(cfg, tmpEn);
        if (!gotLive) gotLive = fetchEnergyDirectGateway(cfg, tmpEn);
        if (gotLive) {
          bool nowOutage = !tmpEn.gridConnected;
          xSemaphoreTake(stateMutex, portMAX_DELAY);
          gEnergy = tmpEn;
          gAlerts.gridOutage = nowOutage;
          if (nowOutage && !prevOutage) gAlerts.borderDismissed = false;
          xSemaphoreGive(stateMutex);

          if (nowOutage && !prevOutage && cfg.alertAutoWake) {
            setScreenSleep(false, "CRITICAL: Utility Grid Outage detected!");
          }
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

      if (doAlrt) {
        AlertSnapshot tmpAl;
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        tmpAl = gAlerts;
        xSemaphoreGive(stateMutex);

        bool newSevere = false;
        if (fetchNwsAlerts(cfg, tmpAl, newSevere)) {
          xSemaphoreTake(stateMutex, portMAX_DELAY);
          bool keepSim = gAlerts.testSimActive;
          unsigned long keepExp = gAlerts.testSimExpiresMs;
          bool keepOut = gAlerts.gridOutage;
          gAlerts = tmpAl;
          gAlerts.testSimActive = keepSim;
          gAlerts.testSimExpiresMs = keepExp;
          gAlerts.gridOutage = keepOut;
          xSemaphoreGive(stateMutex);

          if (newSevere && cfg.alertAutoWake) {
            setScreenSleep(false, "CRITICAL: Severe NWS Weather Alert!");
          }
          Serial.printf("[Alerts] Active NWS hazards: %d (maxSev=%u)\n", tmpAl.nwsCount, tmpAl.maxSeverity);
          gUiDirty = true;
        }
        lastAlertFetch = millis();
      }

      if (doTide) {
        TideSnapshot tmpTd;
        int32_t utcOff = -28800;
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        tmpTd = gTides;
        utcOff = gWeather.utcOffsetSec;
        xSemaphoreGive(stateMutex);

        if (fetchNoaaTides(cfg, utcOff, tmpTd)) {
          xSemaphoreTake(stateMutex, portMAX_DELAY);
          gTides = tmpTd;
          xSemaphoreGive(stateMutex);
          lastTideFetch = millis();
          Serial.printf("[Tidecast] %s (#%s): %.1f ft (%s), %d extrema\n",
                        tmpTd.stationName, tmpTd.stationId,
                        tmpTd.currentHeightFt, tmpTd.rising ? "Rising" : "Falling", tmpTd.count);
          gUiDirty = true;
        } else {
          // Retry in 25s (for example right after NTP finishes initial clock sync)
          lastTideFetch = millis() - 1775000UL;
        }
      }

      if (doMap) {
        int32_t utcOff = -28800;
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        utcOff = gWeather.utcOffsetSec;
        xSemaphoreGive(stateMutex);
        if (fetchAndBuildMap(cfg, utcOff)) {
          lastMapFetch = millis();
        } else {
          lastMapFetch = millis() - 540000UL;
        }
      }
    }

    vTaskDelay(pdMS_TO_TICKS(150));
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

  server.on("/api/sleep", HTTP_ANY, []() {
    addSecurityHeaders();
    setScreenSleep(true, "HTTP /api/sleep");
    server.send(200, "application/json", "{\"ok\":true,\"sleeping\":true,\"message\":\"Screen is now asleep.\"}");
  });

  server.on("/api/wake", HTTP_ANY, []() {
    addSecurityHeaders();
    setScreenSleep(false, "HTTP /api/wake");
    gForceRefresh = true;
    server.send(200, "application/json", "{\"ok\":true,\"sleeping\":false,\"message\":\"Screen woke up!\"}");
  });

  server.on("/api/ble-pair", HTTP_POST, []() {
    addSecurityHeaders();
    gBlePairingUntilMs = millis() + 120000UL;
    restartBleAdvertisingForPairing();
    setScreenSleep(false, "BLE Pairing Window Opened");
    gUiDirty = true;
    server.send(200, "application/json",
                "{\"ok\":true,\"message\":\"Bluetooth pairing active! Open Phone Settings -> Bluetooth and tap 'Hallstat Panel'.\"}");
  });

  server.on("/api/ble-clear", HTTP_POST, []() {
    addSecurityHeaders();
    NimBLEDevice::deleteAllBonds();
    refreshBondedIrkCache();
    gUiDirty = true;
    server.send(200, "application/json", "{\"ok\":true,\"message\":\"Cleared all paired Bluetooth phones.\"}");
  });

  server.on("/api/screenshot.bmp", HTTP_GET, []() {
    uint16_t *fb = gfx ? gfx->getFramebuffer() : nullptr;
    if (!fb) {
      server.send(500, "text/plain", "Framebuffer unavailable");
      return;
    }
    uint8_t rot = 0;
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    rot = gSettings.rotation;
    xSemaphoreGive(stateMutex);

    const uint32_t imgSize  = 480UL * 480UL * 3UL;
    const uint32_t fileSize = 54UL + imgSize;
    uint8_t hdr[54] = {0};
    hdr[0] = 'B'; hdr[1] = 'M';
    hdr[2] = (uint8_t)(fileSize);       hdr[3] = (uint8_t)(fileSize >> 8);
    hdr[4] = (uint8_t)(fileSize >> 16); hdr[5] = (uint8_t)(fileSize >> 24);
    hdr[10] = 54;
    hdr[14] = 40;
    // Width = 480 (0x000001E0), Height = -480 (0xFFFFFE20, top-down BMP)
    hdr[18] = 0xE0; hdr[19] = 0x01;
    hdr[22] = 0x20; hdr[23] = 0xFE; hdr[24] = 0xFF; hdr[25] = 0xFF;
    hdr[26] = 1;
    hdr[28] = 24;
    hdr[34] = (uint8_t)(imgSize);       hdr[35] = (uint8_t)(imgSize >> 8);
    hdr[36] = (uint8_t)(imgSize >> 16); hdr[37] = (uint8_t)(imgSize >> 24);

    NetworkClient client = server.client();
    client.printf("HTTP/1.1 200 OK\r\n"
                  "Content-Type: image/bmp\r\n"
                  "Content-Length: %lu\r\n"
                  "Content-Disposition: inline; filename=\"hallstat-panel.bmp\"\r\n"
                  "Cache-Control: no-store\r\n"
                  "Connection: close\r\n\r\n",
                  (unsigned long)fileSize);
    client.write(hdr, 54);

    uint8_t rowBuf[480 * 3];
    for (int16_t y = 0; y < 480; y++) {
      for (int16_t x = 0; x < 480; x++) {
        uint16_t c = readLogicalFbPixel(fb, x, y, rot);
        uint8_t r5 = (c >> 11) & 0x1F;
        uint8_t g6 = (c >> 5)  & 0x3F;
        uint8_t b5 =  c        & 0x1F;
        rowBuf[x * 3 + 0] = (b5 << 3) | (b5 >> 2);
        rowBuf[x * 3 + 1] = (g6 << 2) | (g6 >> 4);
        rowBuf[x * 3 + 2] = (r5 << 3) | (r5 >> 2);
      }
      client.write(rowBuf, sizeof(rowBuf));
    }
    client.stop();
  });

  server.on("/api/test-alert", HTTP_POST, []() {
    addSecurityHeaders();
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    gAlerts.testSimActive = true;
    gAlerts.testSimExpiresMs = millis() + 45000UL;
    gAlerts.borderDismissed = false;
    xSemaphoreGive(stateMutex);
    setScreenSleep(false, "Simulated Outage & Weather Alert");
    currentView = VIEW_ALERTS;
    gUiDirty = true;
    server.send(200, "application/json",
                "{\"ok\":true,\"message\":\"Simulated 45-second Grid Outage + Storm Warning triggered on screen!\"}");
  });

  server.on(
    "/api/ota", HTTP_POST,
    []() {
      addSecurityHeaders();
      bool ok = !Update.hasError();
      server.send(ok ? 200 : 500, "application/json",
                  ok ? "{\"ok\":true,\"message\":\"Firmware updated! Rebooting panel...\"}"
                     : "{\"ok\":false,\"message\":\"OTA update failed.\"}");
      delay(400);
      if (ok) ESP.restart();
    },
    []() {
      HTTPUpload &up = server.upload();
      if (up.status == UPLOAD_FILE_START) {
        Serial.printf("[OTA] Starting wireless update: %s\n", up.filename.c_str());
        Update.begin(UPDATE_SIZE_UNKNOWN);
      } else if (up.status == UPLOAD_FILE_WRITE) {
        Update.write(up.buf, up.currentSize);
      } else if (up.status == UPLOAD_FILE_END) {
        if (Update.end(true)) {
          Serial.printf("[OTA] Update complete (%u bytes). Rebooting...\n", (unsigned)up.totalSize);
        } else {
          Update.printError(Serial);
        }
      }
    }
  );

  server.on("/api/status", HTTP_GET, []() {
    addSecurityHeaders();
    JsonDocument doc;
    bool pairingOpen = (gBlePairingUntilMs != 0 && (long)(millis() - gBlePairingUntilMs) < 0);
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    doc["version"]         = HALLSTAT_PANEL_VERSION;
    doc["wifiConnected"]   = (bool)gWifiConnected;
    doc["connectedSsid"]   = gConnectedSsid;
    doc["ip"]              = gLanIp;
    doc["mac"]             = gMacStr;
    doc["sleeping"]        = (bool)gScreenSleeping;
    doc["wifiSsid"]        = gSettings.wifiSsid;
    doc["hasWifiPass"]     = (gSettings.wifiPass[0] != '\0');
    doc["hasGwPass"]       = (gSettings.gwPass[0] != '\0');
    doc["cityName"]        = gSettings.cityName;
    doc["latitude"]        = gSettings.latitude;
    doc["longitude"]       = gSettings.longitude;
    doc["tideStationId"]   = gSettings.tideStationId;
    doc["poolThresholdFt"] = gSettings.poolThresholdFt;
    doc["useFahrenheit"]   = gSettings.useFahrenheit;
    doc["use24Hour"]       = gSettings.use24Hour;
    doc["theme"]           = gSettings.theme;
    doc["rotation"]        = gSettings.rotation;
    doc["mapZoom"]         = gSettings.mapZoom;
    doc["brightness"]      = gSettings.brightness;
    doc["sleepMinutes"]    = gSettings.sleepMinutes;
    doc["bleWakeEnabled"]  = gSettings.bleWakeEnabled;
    doc["bleWakeRssi"]     = gSettings.bleWakeRssi;
    doc["bleBonds"]        = (int)gBleBondCount;
    doc["bleConnected"]    = (bool)gBlePhoneConnected;
    doc["bleAdvertising"]  = NimBLEDevice::getAdvertising()->isAdvertising();
    doc["blePairing"]      = pairingOpen;
    doc["alertAutoWake"]   = gSettings.alertAutoWake;
    doc["activeAlerts"]    = gAlerts.nwsCount + ((gAlerts.gridOutage || gAlerts.testSimActive) ? 1 : 0);
    doc["proxyUrl"]        = gSettings.proxyUrl;
    doc["gwHost"]          = gSettings.gwHost;
    doc["wcHost"]          = gSettings.wcHost;
    doc["energySource"]    = gEnergy.sourceLabel;
    doc["showPrecipGraph"] = gForecast.showPrecipGraph;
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
      while (gScanReq && (millis() - t0 < 4500)) delay(40);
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
    bool mapChanged  = false;
    bool tideChanged = false;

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
      float nl = constrain(server.arg("latitude").toFloat(), -90.0f, 90.0f);
      if (fabsf(nl - updated.latitude) > 0.004f) { mapChanged = true; tideChanged = true; }
      updated.latitude = nl;
    }
    if (server.hasArg("longitude") && server.arg("longitude").length() > 0) {
      float nlon = constrain(server.arg("longitude").toFloat(), -180.0f, 180.0f);
      if (fabsf(nlon - updated.longitude) > 0.004f) { mapChanged = true; tideChanged = true; }
      updated.longitude = nlon;
    }
    if (server.hasArg("tideStationId")) {
      String ts = server.arg("tideStationId");
      ts.trim();
      // Keep digits only for safety
      char cleanId[16] = "";
      size_t k = 0;
      for (size_t i = 0; i < ts.length() && k + 1 < sizeof(cleanId); i++) {
        if (isDigit(ts[i])) cleanId[k++] = ts[i];
      }
      cleanId[k] = '\0';
      if (strcmp(cleanId, updated.tideStationId) != 0) tideChanged = true;
      strlcpy(updated.tideStationId, cleanId, sizeof(updated.tideStationId));
    }
    if (server.hasArg("poolThresholdFt") && server.arg("poolThresholdFt").length() > 0) {
      updated.poolThresholdFt = constrain(server.arg("poolThresholdFt").toFloat(), -2.0f, 6.0f);
      tideChanged = true;
    }
    if (server.hasArg("unit")) {
      updated.useFahrenheit = !server.arg("unit").equalsIgnoreCase("C");
    }
    if (server.hasArg("clock24")) {
      updated.use24Hour = (server.arg("clock24").toInt() != 0);
    }
    if (server.hasArg("theme")) {
      uint8_t nt = (uint8_t)constrain(server.arg("theme").toInt(), 0, 3);
      if ((nt == THEME_LIGHT) != (updated.theme == THEME_LIGHT)) mapChanged = true;
      updated.theme = nt;
    }
    if (server.hasArg("rotation")) {
      uint8_t nr = (uint8_t)constrain(server.arg("rotation").toInt(), 0, 3);
      if (nr != updated.rotation) {
        updated.rotation = nr;
        gfx->setRotation(nr);
      }
    }
    if (server.hasArg("mapZoom")) {
      uint8_t mz = (uint8_t)constrain(server.arg("mapZoom").toInt(), 5, 11);
      if (mz != updated.mapZoom) { mapChanged = true; gMapReqSeq++; }
      updated.mapZoom = mz;
    }
    if (server.hasArg("brightness")) {
      updated.brightness = (uint8_t)constrain(server.arg("brightness").toInt(), 15, 255);
    }
    if (server.hasArg("sleepMinutes")) {
      updated.sleepMinutes = (uint16_t)constrain(server.arg("sleepMinutes").toInt(), 0, 720);
    }
    if (server.hasArg("bleWakeEnabled")) {
      updated.bleWakeEnabled = (server.arg("bleWakeEnabled").toInt() != 0);
    }
    if (server.hasArg("bleWakeRssi")) {
      updated.bleWakeRssi = (int8_t)constrain(server.arg("bleWakeRssi").toInt(), -90, -40);
    }
    if (server.hasArg("alertAutoWake")) {
      updated.alertAutoWake = (server.arg("alertAutoWake").toInt() != 0);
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
    if (mapChanged) gMapInfo.loading = true;
    xSemaphoreGive(stateMutex);

    setScreenSleep(false, "Settings saved");
    applyBacklight();

    if (wifiChanged) {
      gManualApEnabled = false;
      gWifiReconnectReq = true;
    } else {
      gForceRefresh = true;
      if (mapChanged)  gMapRefreshReq = true;
      if (tideChanged) gTideRefreshReq = true;
    }
    if (!isCarouselView(currentView)) currentView = VIEW_DASHBOARD;
    gUiDirty = true;

    server.send(200, "application/json",
                "{\"ok\":true,\"message\":\"Settings saved! Refreshing Hallstat + Tidecast display...\"}");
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

void drawCarouselDots(int cx, int cy, int activePage, uint16_t activeCol, uint16_t mutedCol) {
  for (int i = 0; i < 4; i++) {
    int dx = cx - 15 + i * 10;
    gfx->fillCircle(dx, cy, (i == activePage) ? 4 : 2, (i == activePage) ? activeCol : mutedCol);
  }
}

void drawCriticalPerimeterIfNeeded(const AlertSnapshot &al, const ThemePalette &pal) {
  bool outage = al.gridOutage || al.testSimActive;
  bool severe = (al.maxSeverity >= SEV_SEVERE);
  if ((!outage && !severe) || al.borderDismissed) return;
  uint16_t col = outage ? pal.red : pal.amber;
  gfx->drawRect(0, 0, 480, 480, col);
  gfx->drawRect(1, 1, 478, 478, col);
}

void drawSunIcon(int cx, int cy, int r, uint16_t col) {
  gfx->fillCircle(cx, cy, r, col);
  for (int a = 0; a < 8; a++) {
    static const int8_t dx[8] = { 0,  7, 10,  7,  0, -7,-10, -7};
    static const int8_t dy[8] = {-10,-7,  0,  7, 10,  7,  0, -7};
    gfx->drawLine(cx + dx[a] * (r + 3) / 10, cy + dy[a] * (r + 3) / 10,
                  cx + dx[a] * (r + 8) / 10, cy + dy[a] * (r + 8) / 10, col);
  }
}

void drawCloudShape(int cx, int cy, uint16_t col) {
  gfx->fillCircle(cx - 10, cy + 3, 9, col);
  gfx->fillCircle(cx + 1,  cy - 3, 12, col);
  gfx->fillCircle(cx + 13, cy + 4, 8, col);
  gfx->fillRoundRect(cx - 16, cy + 3, 36, 10, 4, col);
}

void drawWeatherIcon(int cx, int cy, int code, bool isDay, const ThemePalette &pal) {
  uint16_t sunCol = pal.isLight ? RGB565(245, 158, 11) : C_AMBER;
  uint16_t cldHi  = pal.isLight ? RGB565(148, 163, 184) : 0xDEFB;
  uint16_t cldMid = pal.isLight ? RGB565(125, 142, 166) : 0xBDF7;
  uint16_t cldDrk = pal.isLight ? RGB565(100, 116, 139) : 0x8430;

  if (code <= 1) {
    if (isDay) drawSunIcon(cx, cy, 12, sunCol);
    else {
      gfx->fillCircle(cx, cy, 13, pal.isLight ? RGB565(99, 102, 241) : 0xCE7F);
      gfx->fillCircle(cx + 6, cy - 4, 11, pal.wxCard);
    }
  } else if (code == 2) {
    drawSunIcon(cx - 8, cy - 6, 8, sunCol);
    drawCloudShape(cx + 3, cy + 3, cldHi);
  } else if (code <= 48) {
    drawCloudShape(cx, cy, cldMid);
  } else if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) {
    drawCloudShape(cx, cy - 4, cldMid);
    for (int i = -1; i <= 1; i++) {
      gfx->drawLine(cx + i * 9, cy + 12, cx + i * 9 - 3, cy + 19, pal.sky);
      gfx->drawLine(cx + i * 9 + 1, cy + 12, cx + i * 9 - 2, cy + 19, pal.sky);
    }
  } else if (code >= 95) {
    drawCloudShape(cx, cy - 5, cldDrk);
    gfx->fillTriangle(cx + 2, cy + 8, cx - 5, cy + 16, cx + 1, cy + 16, sunCol);
    gfx->fillTriangle(cx - 1, cy + 15, cx + 5, cy + 15, cx - 3, cy + 23, sunCol);
  } else {
    drawCloudShape(cx, cy - 4, cldHi);
    gfx->fillCircle(cx - 8, cy + 15, 2, pal.sky);
    gfx->fillCircle(cx,     cy + 17, 2, pal.sky);
    gfx->fillCircle(cx + 8, cy + 15, 2, pal.sky);
  }
}

void drawBoltIcon(int x, int y, uint16_t col) {
  gfx->fillTriangle(x + 8, y, x + 1, y + 9, x + 7, y + 9, col);
  gfx->fillTriangle(x + 5, y + 8, x + 11, y + 8, x + 3, y + 17, col);
}

void drawBatteryIcon(int x, int y, float pct, uint16_t col, const ThemePalette &pal) {
  gfx->fillRect(x + 5, y, 8, 3, pal.textMuted);
  gfx->drawRoundRect(x, y + 3, 18, 24, 3, pal.textPri);
  int fillH = (int)roundf(constrain(pct, 0.0f, 100.0f) * 18.0f / 100.0f);
  if (fillH > 0) gfx->fillRect(x + 3, y + 24 - fillH, 12, fillH, col);
}

void drawDegreeSymbol(int x, int y, int r, uint16_t col) {
  gfx->drawCircle(x, y, r, col);
  if (r >= 4) gfx->drawCircle(x, y, r - 1, col);
}

bool getLocationClock(int32_t utcOffsetSec, bool use24Hour, char* timeBuf, size_t timeLen,
                      char* ampmBuf, size_t ampmLen, char* dateBuf, size_t dateLen, int &minuteOut) {
  ampmBuf[0] = '\0';
  time_t nowUtc = time(nullptr);
  if (nowUtc < 1700000000L) {
    strlcpy(timeBuf, "--:--", timeLen);
    strlcpy(dateBuf, "Syncing", dateLen);
    minuteOut = -1;
    return false;
  }
  time_t localTs = nowUtc + utcOffsetSec;
  struct tm lt;
  gmtime_r(&localTs, &lt);
  static const char* WDAYS[7] = {"Sun","Mon","Tue","Wed","Thu","Fri","Sat"};
  static const char* MONS[12] = {"Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"};
  if (use24Hour) {
    snprintf(timeBuf, timeLen, "%02d:%02d", lt.tm_hour, lt.tm_min);
  } else {
    int h12 = lt.tm_hour % 12;
    if (h12 == 0) h12 = 12;
    snprintf(timeBuf, timeLen, "%d:%02d", h12, lt.tm_min);
    strlcpy(ampmBuf, (lt.tm_hour >= 12) ? "PM" : "AM", ampmLen);
  }
  snprintf(dateBuf, dateLen, "%s, %s %d", WDAYS[lt.tm_wday % 7], MONS[lt.tm_mon % 12], lt.tm_mday);
  minuteOut = lt.tm_min;
  return true;
}

void renderTopBar(const AppSettings &cfg, const WeatherSnapshot &wx, const ThemePalette &pal, int pageIdx) {
  gfx->fillRect(0, 0, 480, 46, pal.topBar);
  gfx->drawFastHLine(0, 46, 480, pal.wxBorder);

  // Subtle pull-down drag pill centered at top edge for swipe-down Settings
  gfx->fillRoundRect(220, 3, 40, 4, 2, pal.wxBorder);

  char timeStr[12], ampmStr[6], dateStr[24];
  int curMin = -1;
  bool clockOk = getLocationClock(wx.utcOffsetSec, cfg.use24Hour, timeStr, sizeof(timeStr),
                                  ampmStr, sizeof(ampmStr), dateStr, sizeof(dateStr), curMin);
  lastRenderedMinute = curMin;

  gfx->setTextSize(3);
  gfx->setTextColor(pal.textPri);
  gfx->setCursor(12, 12);
  gfx->print(timeStr);

  int dateX = 112;
  if (!cfg.use24Hour && ampmStr[0] != '\0') {
    int ampmX = 12 + (int)strlen(timeStr) * 18 + 3;
    gfx->setTextSize(1);
    gfx->setTextColor(pal.sky);
    gfx->setCursor(ampmX, 24);
    gfx->print(ampmStr);
    dateX = ampmX + 19;
  }

  gfx->setTextSize(2);
  if (!gWifiConnected) {
    gfx->setTextColor(pal.amber);
    gfx->setCursor(dateX, 16);
    gfx->print("Pull down: Wi-Fi");
  } else {
    gfx->setTextColor(pal.textMuted);
    gfx->setCursor(dateX, 16);
    gfx->print(clockOk ? dateStr : "Online");
  }

  if (gBlePhoneConnected) {
    gfx->fillCircle(304, 23, 4, pal.purple);
  }
  drawCarouselDots(332, 23, pageIdx, pal.sky, pal.textMuted);
  const char* nextLbl = (pageIdx == 0) ? "FCST" : (pageIdx == 1) ? "MAP" : (pageIdx == 2) ? "TIDE" : "HOME";
  drawBtn(360, 7, 62, 33, pal.tileBg, pal.sky, nextLbl, pal.sky, 2);
  drawBtn(428, 7, 40, 33, pal.tileBg, pal.wxBorder, "R", pal.textPri, 2);
}

// ---------------- Render View 0: Hallstat Highlights Dashboard ----------------
void renderDashboard(const AppSettings &cfg, const WeatherSnapshot &wx, const EnergySnapshot &en, const AlertSnapshot &al) {
  ThemePalette pal = getPalette(cfg.theme, wx.weatherCode, wx.isDay);
  gfx->fillScreen(pal.bg);
  renderTopBar(cfg, wx, pal, 0);

  bool hasOutage = al.gridOutage || al.testSimActive;
  int totalAlerts = al.nwsCount + (hasOutage ? 1 : 0);

  gfx->fillRoundRect(10, 52, 460, 174, 12, pal.wxCard);
  gfx->drawRoundRect(10, 52, 460, 174, 12, hasOutage ? pal.red : pal.wxBorder);

  size_t cityLen = strlen(cfg.cityName);
  uint8_t citySz = (cityLen <= 11) ? 3 : 2;
  gfx->setTextSize(citySz);
  gfx->setTextColor(pal.textPri);
  gfx->setCursor(24, (citySz == 3) ? 64 : 68);
  char cityTrim[18];
  strlcpy(cityTrim, cfg.cityName, sizeof(cityTrim));
  gfx->print(cityTrim);

  gfx->setTextSize(2);
  gfx->setTextColor(pal.textMuted);
  gfx->setCursor(24, 96);
  char hlBuf[32];
  snprintf(hlBuf, sizeof(hlBuf), "H:%d L:%d  Feels %d",
           (int)roundf(wx.highTemp), (int)roundf(wx.lowTemp), (int)roundf(wx.feelsLike));
  gfx->print(hlBuf);

  // Badges Row: Active Alert Pill (if any) + AQI + Solar Irradiance
  int pillX = 24;
  if (totalAlerts > 0) {
    bool isCrit = hasOutage || (al.maxSeverity >= SEV_SEVERE);
    uint16_t alCol = isCrit ? pal.red : pal.amber;
    uint16_t alBg  = isCrit ? pal.redBg : pal.amberBg;
    char alLbl[16];
    if (hasOutage) strlcpy(alLbl, "! OUTAGE", sizeof(alLbl));
    else snprintf(alLbl, sizeof(alLbl), "! %d ALERT%s", al.nwsCount, (al.nwsCount > 1) ? "S" : "");
    int pw = strlen(alLbl) * 12 + 16;
    gfx->fillRoundRect(pillX, 124, pw, 26, 12, alBg);
    gfx->drawRoundRect(pillX, 124, pw, 26, 12, alCol);
    gfx->setTextSize(2);
    gfx->setTextColor(alCol);
    gfx->setCursor(pillX + 8, 130);
    gfx->print(alLbl);
    pillX += pw + 6;
  }

  int aqi = wx.usAqi;
  uint16_t aqiCol = (aqi <= 50) ? pal.green : (aqi <= 100) ? pal.amber : pal.red;
  uint16_t aqiBg  = (aqi <= 50) ? pal.greenBg : (aqi <= 100) ? pal.amberBg : pal.redBg;
  char aqiLbl[14];
  if (aqi >= 0 && wx.valid) snprintf(aqiLbl, sizeof(aqiLbl), "AQI %d", aqi);
  else strlcpy(aqiLbl, "AQI --", sizeof(aqiLbl));
  int aqiW = strlen(aqiLbl) * 12 + 14;
  if (pillX + aqiW <= 268) {
    gfx->fillRoundRect(pillX, 124, aqiW, 26, 12, aqiBg);
    gfx->drawRoundRect(pillX, 124, aqiW, 26, 12, aqiCol);
    gfx->setTextSize(2);
    gfx->setTextColor(aqiCol);
    gfx->setCursor(pillX + 7, 130);
    gfx->print(aqiLbl);
    pillX += aqiW + 6;
  }

  if (totalAlerts == 0) {
    gfx->fillRoundRect(pillX, 124, 128, 26, 12, pal.amberBg);
    gfx->drawRoundRect(pillX, 124, 128, 26, 12, pal.amber);
    gfx->fillCircle(pillX + 13, 137, 5, pal.isLight ? RGB565(245, 158, 11) : pal.amber);
    gfx->setTextSize(2);
    gfx->setTextColor(pal.amber);
    gfx->setCursor(pillX + 24, 130);
    gfx->printf("%dW/m2", (int)roundf(wx.solarWm2));
  }

  drawWeatherIcon(300, 92, wx.weatherCode, wx.isDay, pal);

  char tempDigits[10];
  snprintf(tempDigits, sizeof(tempDigits), "%d", (int)roundf(wx.temp));
  int tempW = (int)strlen(tempDigits) * 30;
  int tempX = 444 - tempW;
  gfx->setTextSize(5);
  gfx->setTextColor(pal.textPri);
  gfx->setCursor(tempX, 66);
  gfx->print(tempDigits);
  drawDegreeSymbol(tempX + tempW + 7, 73, 5, pal.textPri);

  const char* condStr = wx.valid ? weatherCodeLabel(wx.weatherCode, wx.isDay)
                                 : (gWifiConnected ? "Fetching live..." : "Preview (No WiFi)");
  int condW = (int)strlen(condStr) * 12;
  gfx->setTextSize(2);
  gfx->setTextColor(wx.valid ? pal.textPri : pal.amber);
  gfx->setCursor(max(264, 454 - condW), 130);
  gfx->print(condStr);

  gfx->drawFastHLine(24, 160, 432, pal.wxBorder);

  auto drawMetricCol = [&](int x, const char* title, const char* val) {
    gfx->setTextSize(1);
    gfx->setTextColor(pal.textMuted);
    gfx->setCursor(x, 168);
    gfx->print(title);
    gfx->setTextSize(2);
    gfx->setTextColor(pal.textPri);
    gfx->setCursor(x, 182);
    gfx->print(val);
  };

  char windVal[20], humVal[12], uvVal[12];
  snprintf(windVal, sizeof(windVal), "%d%s %s",
           (int)roundf(wx.windSpeed), cfg.useFahrenheit ? "mph" : "kmh", windCardinal(wx.windDirDeg));
  snprintf(humVal, sizeof(humVal), "%d%%", wx.humidity);
  snprintf(uvVal, sizeof(uvVal), "%.1f", wx.uvMax);

  char sunVal[14];
  formatStoredHm24(wx.isDay ? wx.sunset : wx.sunrise, cfg.use24Hour, sunVal, sizeof(sunVal));
  drawMetricCol(24,  "WIND",   windVal);
  drawMetricCol(162, "HUMID",  humVal);
  drawMetricCol(258, "UV MAX", uvVal);
  drawMetricCol(356, wx.isDay ? "SUNSET" : "SUNRISE", sunVal);

  // Solar & Powerwall Highlights Card (10, 234, 460, 236)
  gfx->fillRoundRect(10, 234, 460, 236, 12, pal.pwCard);
  gfx->drawRoundRect(10, 234, 460, 236, 12, hasOutage ? pal.red : pal.pwBorder);

  drawBoltIcon(22, 243, hasOutage ? pal.red : pal.green);
  gfx->setTextSize(2);
  gfx->setTextColor(hasOutage ? pal.red : pal.green);
  gfx->setCursor(40, 244);
  gfx->print(hasOutage ? "POWERWALL OUTAGE" : "SOLAR & POWERWALL");

  uint16_t srcCol = en.live ? pal.green : pal.amber;
  uint16_t srcBg  = en.live ? pal.greenBg : pal.amberBg;
  const char* srcTxt = en.live ? "LIVE" : "DEMO";
  gfx->fillRoundRect(256, 242, 54, 20, 8, srcBg);
  gfx->drawRoundRect(256, 242, 54, 20, 8, srcCol);
  gfx->setTextSize(1);
  gfx->setTextColor(srcCol);
  gfx->setCursor(271, 248);
  gfx->print(srcTxt);

  gfx->setTextSize(1);
  gfx->setTextColor((!hasOutage && en.gridConnected) ? pal.green : pal.red);
  gfx->setCursor(320, 248);
  gfx->print((!hasOutage && en.gridConnected) ? "Grid OK" : "OFF-GRID");

  gfx->setTextColor(pal.textMuted);
  gfx->setCursor(386, 248);
  gfx->printf("Res %d%%", (int)roundf(en.reservePct));

  uint16_t batCol = hasOutage ? pal.red : ((en.batteryPct <= en.reservePct) ? pal.amber : pal.green);
  drawBatteryIcon(24, 268, en.batteryPct, batCol, pal);

  gfx->setTextSize(3);
  gfx->setTextColor(pal.textPri);
  gfx->setCursor(50, 271);
  gfx->printf("%d%%", (int)roundf(en.batteryPct));

  gfx->setTextSize(2);
  gfx->setTextColor(hasOutage ? pal.red : pal.textMuted);
  gfx->setCursor(134, 275);
  char sumTrim[28];
  strlcpy(sumTrim, hasOutage ? "BACKUP POWER ACTIVE!" : en.summary, sizeof(sumTrim));
  gfx->print(sumTrim);

  const int barX = 22, barY = 302, barW = 436, barH = 10;
  gfx->fillRoundRect(barX, barY, barW, barH, 5, pal.tileBg);
  int fillW = (int)roundf(constrain(en.batteryPct, 0.0f, 100.0f) * barW / 100.0f);
  if (fillW > 4) gfx->fillRoundRect(barX, barY, fillW, barH, 5, batCol);
  int resX = barX + (int)roundf(constrain(en.reservePct, 0.0f, 100.0f) * barW / 100.0f);
  gfx->fillRect(resX, barY - 2, 2, barH + 4, pal.textPri);

  auto drawPowerTile = [&](int x, int y, const char* title, uint16_t titleCol,
                           const char* stateTxt, uint16_t stateCol, const char* kwStr) {
    gfx->fillRoundRect(x, y, 214, 66, 10, pal.tileBg);
    gfx->drawRoundRect(x, y, 214, 66, 10, pal.pwBorder);
    gfx->setTextSize(1);
    gfx->setTextColor(titleCol);
    gfx->setCursor(x + 12, y + 10);
    gfx->print(title);
    int stW = (int)strlen(stateTxt) * 6;
    gfx->setTextColor(stateCol);
    gfx->setCursor(x + 202 - stW, y + 10);
    gfx->print(stateTxt);
    gfx->setTextSize(3);
    gfx->setTextColor(pal.textPri);
    gfx->setCursor(x + 12, y + 29);
    gfx->print(kwStr);
    int kwX = x + 16 + (int)strlen(kwStr) * 18;
    gfx->setTextSize(2);
    gfx->setTextColor(pal.textMuted);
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
  snprintf(grdVal, sizeof(grdVal), "%.2f", hasOutage ? 0.0f : fabsf(en.gridKw));
  if (hasOutage) strlcpy(grdState, "ISLANDED", sizeof(grdState));
  else if (en.evKw > 0.1f) snprintf(grdState, sizeof(grdState), "EV %.1fkW", en.evKw);
  else if (en.gridKw < -0.08f) strlcpy(grdState, "Exporting", sizeof(grdState));
  else if (en.gridKw > 0.08f)  strlcpy(grdState, "Importing", sizeof(grdState));
  else strlcpy(grdState, "Idle", sizeof(grdState));

  drawPowerTile(20,  320, "SOLAR",   pal.amber,  (en.solarKw > 0.08f) ? "Generating" : "Idle", pal.textMuted, solVal);
  drawPowerTile(246, 320, "BATTERY", pal.green,  batState, pal.textMuted, batVal);
  drawPowerTile(20,  394, "HOUSE",   pal.sky,    selfTxt,  pal.green, hseVal);
  drawPowerTile(246, 394, "GRID",    pal.purple, grdState, hasOutage ? pal.red : ((en.evKw > 0.1f) ? pal.green : pal.textMuted), grdVal);

  drawCriticalPerimeterIfNeeded(al, pal);
}

// ---------------- Render View 1: Forecast & Conditional Precipitation Timeline ----------------
void drawWaterDropIcon(int cx, int cy, uint16_t col) {
  gfx->fillTriangle(cx, cy - 6, cx - 4, cy + 1, cx + 4, cy + 1, col);
  gfx->fillCircle(cx, cy + 2, 4, col);
}

void drawMiniSun(int cx, int cy, int r, uint16_t col) {
  gfx->fillCircle(cx, cy, r, col);
  for (int a = 0; a < 8; a++) {
    static const int8_t dx[8] = { 0,  7, 10,  7,  0, -7,-10, -7};
    static const int8_t dy[8] = {-10,-7,  0,  7, 10,  7,  0, -7};
    gfx->drawLine(cx + dx[a] * (r + 2) / 10, cy + dy[a] * (r + 2) / 10,
                  cx + dx[a] * (r + 5) / 10, cy + dy[a] * (r + 5) / 10, col);
  }
}

void drawMiniCloud(int cx, int cy, uint16_t col) {
  gfx->fillCircle(cx - 5, cy + 2, 4, col);
  gfx->fillCircle(cx,     cy - 1, 6, col);
  gfx->fillCircle(cx + 6, cy + 2, 4, col);
  gfx->fillRoundRect(cx - 8, cy + 2, 18, 5, 2, col);
}

void drawMiniWeatherIcon(int cx, int cy, int code, bool isDay, uint16_t cardBg, const ThemePalette &pal) {
  uint16_t sunCol = pal.isLight ? RGB565(245, 158, 11) : C_AMBER;
  uint16_t cldHi  = pal.isLight ? RGB565(148, 163, 184) : 0xDEFB;
  uint16_t cldMid = pal.isLight ? RGB565(120, 138, 162) : 0xBDF7;
  uint16_t cldDrk = pal.isLight ? RGB565(92,  108, 130) : 0x8430;

  if (code <= 1) {
    if (isDay) {
      drawMiniSun(cx, cy, 5, sunCol);
    } else {
      gfx->fillCircle(cx, cy, 6, pal.isLight ? RGB565(99, 102, 241) : 0xCE7F);
      gfx->fillCircle(cx + 3, cy - 2, 5, cardBg);
    }
  } else if (code == 2) {
    if (isDay) drawMiniSun(cx + 4, cy - 3, 4, sunCol);
    drawMiniCloud(cx - 2, cy + 2, cldHi);
  } else if (code <= 48) {
    drawMiniCloud(cx, cy, cldMid);
  } else if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) {
    drawMiniCloud(cx, cy - 3, cldMid);
    for (int i = -1; i <= 1; i++) {
      gfx->drawLine(cx + i * 5 + 1, cy + 5, cx + i * 5 - 1, cy + 9, pal.sky);
    }
  } else if (code >= 95) {
    drawMiniCloud(cx, cy - 3, cldDrk);
    gfx->fillTriangle(cx + 1, cy + 4, cx - 3, cy + 8, cx + 1, cy + 8, sunCol);
    gfx->fillTriangle(cx, cy + 8, cx + 3, cy + 8, cx - 2, cy + 12, sunCol);
  } else {
    drawMiniCloud(cx, cy - 3, cldHi);
    gfx->fillCircle(cx - 4, cy + 6, 1, pal.sky);
    gfx->fillCircle(cx,     cy + 8, 1, pal.sky);
    gfx->fillCircle(cx + 4, cy + 6, 1, pal.sky);
  }
}

void drawBoldSize1(int x, int y, const char* txt, uint16_t col) {
  gfx->setTextSize(1);
  gfx->setTextColor(col);
  gfx->setCursor(x, y);
  gfx->print(txt);
  gfx->setCursor(x + 1, y);
  gfx->print(txt);
}

void renderForecastScreen(const AppSettings &cfg, const WeatherSnapshot &wx, const ForecastSnapshot &fc, const AlertSnapshot &al) {
  ThemePalette pal = getPalette(cfg.theme, wx.weatherCode, wx.isDay);
  gfx->fillScreen(pal.bg);
  renderTopBar(cfg, wx, pal, 1);

  float nowFrac = (float)fc.fetchedHour;
  int nowHour = (int)fc.fetchedHour;
  time_t nowUtc = time(nullptr);
  if (nowUtc > 1700000000L) {
    time_t localTs = nowUtc + wx.utcOffsetSec;
    struct tm lt;
    gmtime_r(&localTs, &lt);
    nowHour = lt.tm_hour;
    nowFrac = (float)lt.tm_hour + (float)lt.tm_min / 60.0f;
  }

  bool showGraph = fc.showPrecipGraph;

  // 1. Optional PRECIPITATION TIMELINE Card (shown only when precipitation is active or forecast)
  if (showGraph) {
    gfx->fillRoundRect(10, 50, 460, 114, 12, pal.pwCard);
    gfx->drawRoundRect(10, 50, 460, 114, 12, pal.wxBorder);

    drawWaterDropIcon(24, 62, pal.sky);
    drawBoldSize1(34, 59, "PRECIPITATION TIMELINE", pal.sky);

    char maxProbLbl[16];
    snprintf(maxProbLbl, sizeof(maxProbLbl), "%u%% max", (unsigned)fc.todayMaxProb);
    int p2W = (int)strlen(maxProbLbl) * 6 + 12;
    int p2X = 460 - p2W;
    gfx->fillRoundRect(p2X, 54, p2W, 16, 8, pal.tileBg);
    gfx->drawRoundRect(p2X, 54, p2W, 16, 8, pal.pwBorder);
    gfx->setTextSize(1);
    gfx->setTextColor(pal.textPri);
    gfx->setCursor(p2X + 6, 58);
    gfx->print(maxProbLbl);

    char totLbl[22];
    if (cfg.useFahrenheit) {
      snprintf(totLbl, sizeof(totLbl), "%.2f in today", fc.todayTotalMm / 25.4f);
    } else {
      snprintf(totLbl, sizeof(totLbl), "%.1f mm today", fc.todayTotalMm);
    }
    int p1W = (int)strlen(totLbl) * 6 + 12;
    int p1X = p2X - 6 - p1W;
    uint16_t skyPillBg = pal.isLight ? pal.oceanFill : lerp565(pal.pwCard, pal.sky, 50);
    gfx->fillRoundRect(p1X, 54, p1W, 16, 8, skyPillBg);
    gfx->drawRoundRect(p1X, 54, p1W, 16, 8, pal.sky);
    drawBoldSize1(p1X + 6, 58, totLbl, pal.sky);

    // Dynamic summary subtitle honoring 12h/24h and in/mm units
    char peakTimeStr[16], probTimeStr[16], rateStr[20], leftSum[34], rightSum[40];
    formatTimeHm(fc.peakHour, 0, cfg.use24Hour, false, peakTimeStr, sizeof(peakTimeStr));
    formatTimeHm(fc.peakProbHour, 0, cfg.use24Hour, false, probTimeStr, sizeof(probTimeStr));
    if (cfg.useFahrenheit) {
      snprintf(rateStr, sizeof(rateStr), "%.2f in/h", max(0.01f, fc.peakMm / 25.4f));
    } else {
      snprintf(rateStr, sizeof(rateStr), "%.1f mm/h", max(0.1f, fc.peakMm));
    }

    if (fc.activeNow && fc.peakMm >= 0.05f) {
      strlcpy(leftSum, "Active precipitation now", sizeof(leftSum));
      snprintf(rightSum, sizeof(rightSum), "Peak %s around %s", rateStr, peakTimeStr);
    } else if (fc.activeNow) {
      strlcpy(leftSum, "Active precipitation now", sizeof(leftSum));
      snprintf(rightSum, sizeof(rightSum), "Max chance %u%% today", (unsigned)fc.todayMaxProb);
    } else if (fc.peakMm >= 0.05f) {
      int nextWet = -1;
      for (int h = constrain(nowHour, 0, 23); h < 24; h++) {
        if (fc.today24[h].precipMm >= 0.05f || fc.today24[h].prob >= 25) {
          nextWet = h;
          break;
        }
      }
      if (nextWet >= 0) {
        char startStr[16];
        formatTimeHm(nextWet, 0, cfg.use24Hour, false, startStr, sizeof(startStr));
        snprintf(leftSum, sizeof(leftSum), "Expected around %s", startStr);
        snprintf(rightSum, sizeof(rightSum), "Peak %s around %s", rateStr, peakTimeStr);
      } else {
        strlcpy(leftSum, "Earlier precipitation tapering", sizeof(leftSum));
        snprintf(rightSum, sizeof(rightSum), "Peaked %s at %s", rateStr, peakTimeStr);
      }
    } else {
      strlcpy(leftSum, "Precipitation chance today", sizeof(leftSum));
      snprintf(rightSum, sizeof(rightSum), "Peak %u%% around %s", (unsigned)fc.todayMaxProb, probTimeStr);
    }

    gfx->setTextSize(1);
    gfx->setTextColor(pal.textPri);
    gfx->setCursor(22, 74);
    gfx->print(leftSum);
    int dotX = 22 + (int)strlen(leftSum) * 6 + 6;
    gfx->fillCircle(dotX, 77, 1, pal.textMuted);
    gfx->setCursor(dotX + 6, 74);
    gfx->print(rightSum);

    // Inner 24-Hour Timeline Chart Box (18, 86, 444, 72)
    uint16_t chartBg = pal.isLight ? RGB565(244, 248, 252) : lerp565(pal.bg, pal.pwCard, 95);
    uint16_t gridCol = lerp565(chartBg, pal.pwBorder, 150);
    uint16_t probCol = lerp565(chartBg, pal.sky, pal.isLight ? 46 : 42);
    uint16_t pastBarCol = lerp565(chartBg, pal.sky, 150);
    uint16_t peakBarCol = pal.isLight ? pal.sky : lerp565(pal.sky, C_WHITE, 85);

    gfx->fillRoundRect(18, 86, 444, 72, 8, chartBg);
    gfx->drawRoundRect(18, 86, 444, 72, 8, pal.pwBorder);

    const int plotTop = 93;
    const int plotBase = 141;
    const int plotH = plotBase - plotTop; // 48 px

    for (int g = 1; g <= 3; g++) {
      int gy = plotBase - (plotH * g) / 4;
      for (int gx = 28; gx < 450; gx += 8) {
        gfx->drawFastHLine(gx, gy, 3, gridCol);
      }
    }

    float scaleMm = max(1.25f, fc.peakMm * 1.22f);
    int barX[24];
    int curveY[24];

    for (int h = 0; h < 24; h++) {
      int bx = 36 + (h * 406) / 23;
      barX[h] = bx;

      int probH = ((int)fc.today24[h].prob * (plotH - 4)) / 100;
      if (probH >= 3) {
        gfx->fillRoundRect(bx - 4, plotBase - probH, 9, probH, 3, probCol);
      }

      float mm = fc.today24[h].precipMm;
      int intH = 0;
      if (mm >= 0.03f) {
        intH = max(3, (int)roundf(min(1.0f, mm / scaleMm) * (plotH - 4)));
      }
      curveY[h] = plotBase - intH;

      if (intH > 0) {
        uint16_t bCol = pal.sky;
        if (mm >= 7.5f) bCol = pal.purple;
        else if (h == (int)fc.peakHour && mm >= 0.15f) bCol = peakBarCol;
        else if ((float)h + 0.5f < nowFrac) bCol = pastBarCol;
        gfx->fillRoundRect(bx - 4, plotBase - intH, 9, intH, 3, bCol);
      }
    }

    // Smooth interpolated intensity curve across all 24 hours
    int prevX = barX[0];
    int prevY = curveY[0];
    for (int h = 0; h < 23; h++) {
      int x0 = barX[h],     y0 = curveY[h];
      int x1 = barX[h + 1], y1 = curveY[h + 1];
      int span = max(1, x1 - x0);
      for (int px = x0 + 1; px <= x1; px++) {
        float t = (float)(px - x0) / (float)span;
        float eased = t * t * (3.0f - 2.0f * t);
        int py = constrain((int)roundf((float)y0 + ((float)(y1 - y0)) * eased), plotTop, plotBase);
        gfx->drawLine(prevX, prevY, px, py, pal.sky);
        if (py < plotBase) {
          gfx->drawLine(prevX, min(plotBase, prevY + 1), px, min(plotBase, py + 1), pal.sky);
        }
        prevX = px;
        prevY = py;
      }
    }

    // Amber "Now" vertical marker + top dot
    uint16_t nowCol = pal.isLight ? RGB565(217, 119, 6) : C_AMBER;
    int nowX = 36 + (int)roundf((constrain(nowFrac, 0.0f, 23.0f) * 406.0f) / 23.0f);
    gfx->drawFastVLine(nowX, plotTop + 2, plotBase - plotTop - 1, nowCol);
    gfx->fillCircle(nowX, plotTop + 2, 3, nowCol);

    // Bottom axis labels: 00, 04, 08, 12, 16, 20 + Now
    static const int AXIS_HOURS[6] = {0, 4, 8, 12, 16, 20};
    gfx->setTextSize(1);
    gfx->setTextColor(pal.textMuted);
    for (int i = 0; i < 6; i++) {
      int th = AXIS_HOURS[i];
      if (fabsf((float)th - nowFrac) < 1.9f) continue;
      int tx = 36 + (th * 406) / 23;
      char lbl[8];
      if (cfg.use24Hour) {
        snprintf(lbl, sizeof(lbl), "%02d", th);
      } else {
        int h12 = th % 12;
        if (h12 == 0) h12 = 12;
        snprintf(lbl, sizeof(lbl), "%d%s", h12, (th >= 12) ? "p" : "a");
      }
      int lw = (int)strlen(lbl) * 6;
      gfx->setCursor(constrain(tx - lw / 2, 24, 452 - lw), 146);
      gfx->print(lbl);
    }
    int nowLblX = constrain(nowX - 9, 24, 434);
    drawBoldSize1(nowLblX, 146, "Now", nowCol);
  }

  // 2. REST OF DAY Horizontal Hourly Strip
  const int restHdrY  = showGraph ? 168 : 54;
  const int restTileY = showGraph ? 179 : 67;
  const int restTileH = showGraph ? 84  : 98;
  drawBoldSize1(12, restHdrY, "REST OF DAY", pal.textMuted);

  int rCount = min(FORECAST_REST_COUNT, max(0, fc.restCount));
  for (int i = 0; i < rCount; i++) {
    const HourlyForecastPoint &hp = fc.restOfDay[i];
    int tx = 10 + i * 93;
    const int tw = 88;
    bool isNow = hp.isNow || (i == 0);
    uint16_t tFill = isNow ? lerp565(pal.pwCard, pal.sky, pal.isLight ? 34 : 40) : pal.pwCard;
    uint16_t tBord = isNow ? pal.sky : pal.pwBorder;

    gfx->fillRoundRect(tx, restTileY, tw, restTileH, 10, tFill);
    gfx->drawRoundRect(tx, restTileY, tw, restTileH, 10, tBord);

    char hLbl[12];
    if (isNow) {
      strlcpy(hLbl, "Now", sizeof(hLbl));
    } else if (cfg.use24Hour) {
      snprintf(hLbl, sizeof(hLbl), "%02d:00", hp.hour);
    } else {
      int h12 = hp.hour % 12;
      if (h12 == 0) h12 = 12;
      snprintf(hLbl, sizeof(hLbl), "%d %s", h12, (hp.hour >= 12) ? "PM" : "AM");
    }
    int hLw = (int)strlen(hLbl) * 6;
    int hLx = tx + (tw - hLw) / 2;
    int hLy = restTileY + (showGraph ? 7 : 9);
    if (isNow) {
      drawBoldSize1(hLx, hLy, hLbl, pal.sky);
    } else {
      gfx->setTextSize(1);
      gfx->setTextColor(pal.textPri);
      gfx->setCursor(hLx, hLy);
      gfx->print(hLbl);
    }

    int iconCy = restTileY + (showGraph ? 31 : 37);
    drawMiniWeatherIcon(tx + tw / 2, iconCy, hp.weatherCode, hp.isDay, tFill, pal);

    char tStr[10];
    snprintf(tStr, sizeof(tStr), "%d", (int)roundf(hp.temp));
    int tW = (int)strlen(tStr) * 12;
    int tX = tx + (tw - (tW + 6)) / 2;
    int tY = restTileY + (showGraph ? 48 : 56);
    gfx->setTextSize(2);
    gfx->setTextColor(pal.textPri);
    gfx->setCursor(tX, tY);
    gfx->print(tStr);
    drawDegreeSymbol(tX + tW + 3, tY + 3, 2, pal.textPri);

    char pStr[10];
    snprintf(pStr, sizeof(pStr), "%u%%", (unsigned)hp.prob);
    int pW = (int)strlen(pStr) * 6;
    gfx->setTextSize(1);
    gfx->setTextColor((hp.prob > 0) ? pal.sky : pal.textMuted);
    gfx->setCursor(tx + (tw - pW) / 2, restTileY + restTileH - (showGraph ? 13 : 15));
    gfx->print(pStr);
  }

  // 3. NEXT DAYS Multi-Day Forecast Rows with Proportional Sky-to-Amber Range Bars
  const int nextHdrY = showGraph ? 268 : 173;
  const int rowStart = showGraph ? 280 : 186;
  const int rowH     = showGraph ? 34  : 42;
  const int rowStep  = showGraph ? 38  : 47;
  const int maxRows  = showGraph ? 5   : 6;

  drawBoldSize1(12, nextHdrY, "NEXT DAYS", pal.textMuted);

  int dCount = min(maxRows, max(0, fc.daysCount));
  float weekMin = 999.0f;
  float weekMax = -999.0f;
  for (int i = 0; i < dCount; i++) {
    if (fc.nextDays[i].lowTemp < weekMin)  weekMin = fc.nextDays[i].lowTemp;
    if (fc.nextDays[i].highTemp > weekMax) weekMax = fc.nextDays[i].highTemp;
  }
  if (weekMax - weekMin < 2.0f) {
    weekMin -= 1.0f;
    weekMax += 1.0f;
  }
  float weekSpan = weekMax - weekMin;

  uint16_t trackCol = pal.isLight ? RGB565(226, 232, 240) : lerp565(pal.pwCard, pal.pwBorder, 165);
  uint16_t warmBarCol = pal.isLight ? RGB565(245, 158, 11) : C_AMBER;

  for (int i = 0; i < dCount; i++) {
    const DailyForecastPoint &dp = fc.nextDays[i];
    int ry = rowStart + i * rowStep;
    int cy = ry + rowH / 2;

    gfx->fillRoundRect(10, ry, 460, rowH, 9, pal.pwCard);
    gfx->drawRoundRect(10, ry, 460, rowH, 9, pal.pwBorder);

    // Weekday label ("Sat", "Sun", "Mon"...)
    gfx->setTextSize(2);
    gfx->setTextColor(pal.textPri);
    gfx->setCursor(22, cy - 8);
    gfx->print(dp.dayName);

    // Compact vector weather icon + conditional precip % when > 0%
    drawMiniWeatherIcon(106, cy, dp.weatherCode, true, pal.pwCard, pal);
    if (dp.prob > 0) {
      char dpProb[10];
      snprintf(dpProb, sizeof(dpProb), "%u%%", (unsigned)dp.prob);
      drawBoldSize1(126, cy - 4, dpProb, pal.sky);
    }

    // Low temp (right-aligned before range bar)
    char lowStr[10];
    snprintf(lowStr, sizeof(lowStr), "%d", (int)roundf(dp.lowTemp));
    int lowW = (int)strlen(lowStr) * 12;
    int lowX = 216 - lowW;
    gfx->setTextSize(2);
    gfx->setTextColor(pal.textMuted);
    gfx->setCursor(lowX, cy - 8);
    gfx->print(lowStr);
    drawDegreeSymbol(lowX + lowW + 3, cy - 5, 2, pal.textMuted);

    // Proportional weekly range bar with smooth sky-to-amber horizontal gradient
    const int barX0 = 234;
    const int barW0 = 158;
    const int barH0 = 8;
    const int barY0 = cy - barH0 / 2;
    gfx->fillRoundRect(barX0, barY0, barW0, barH0, 4, trackCol);

    float normL = constrain((dp.lowTemp - weekMin) / weekSpan, 0.0f, 1.0f);
    float normH = constrain((dp.highTemp - weekMin) / weekSpan, 0.0f, 1.0f);
    int segX0 = barX0 + (int)roundf(normL * (float)(barW0 - 8));
    int segX1 = barX0 + (int)roundf(normH * (float)barW0);
    if (segX1 - segX0 < 10) segX1 = min(barX0 + barW0, segX0 + 10);

    int segW = segX1 - segX0;
    for (int dx = 0; dx < segW; dx++) {
      // Color mapped across the weekly temperature span (cool sky at weekMin -> warm amber at weekMax)
      uint8_t gradT = (uint8_t)constrain(((segX0 + dx - barX0) * 255) / max(1, barW0 - 1), 0, 255);
      uint16_t col = lerp565(pal.sky, warmBarCol, gradT);
      int inset = 0;
      if (dx == 0 || dx == segW - 1) inset = 2;
      else if (dx == 1 || dx == segW - 2) inset = 1;
      gfx->drawFastVLine(segX0 + dx, barY0 + inset, barH0 - inset * 2, col);
    }

    // High temp (right-aligned at right edge of row)
    char highStr[10];
    snprintf(highStr, sizeof(highStr), "%d", (int)roundf(dp.highTemp));
    int highW = (int)strlen(highStr) * 12;
    int highX = 448 - highW;
    gfx->setTextSize(2);
    gfx->setTextColor(pal.textPri);
    gfx->setCursor(highX, cy - 8);
    gfx->print(highStr);
    drawDegreeSymbol(highX + highW + 3, cy - 5, 2, pal.textPri);
  }

  drawCriticalPerimeterIfNeeded(al, pal);
}

// ---------------- Render View 2: Static Precipitation Radar Map ----------------
void drawMapUpdatingOverlay(uint8_t zoom, const ThemePalette &pal) {
  const int ow = 252, oh = 64;
  const int ox = 12 + (MAP_W - ow) / 2;
  const int oy = 54 + (MAP_H - oh) / 2;
  gfx->fillRoundRect(ox, oy, ow, oh, 12, pal.pwCard);
  gfx->drawRoundRect(ox, oy, ow, oh, 12, pal.sky);
  gfx->drawRoundRect(ox + 1, oy + 1, ow - 2, oh - 2, 11, pal.sky);

  char line1[24];
  snprintf(line1, sizeof(line1), "Updating (z%u)...", (unsigned)zoom);
  int tw = (int)strlen(line1) * 12;
  gfx->setTextSize(2);
  gfx->setTextColor(pal.sky);
  gfx->setCursor(ox + (ow - tw) / 2, oy + 14);
  gfx->print(line1);

  const char* sub = "Loading OpenStreetMap + Radar";
  int sw = (int)strlen(sub) * 6;
  gfx->setTextSize(1);
  gfx->setTextColor(pal.textMuted);
  gfx->setCursor(ox + (ow - sw) / 2, oy + 41);
  gfx->print(sub);
}

void renderMapScreen(const AppSettings &cfg, const WeatherSnapshot &wx, const MapSnapshot &mp, const AlertSnapshot &al) {
  ThemePalette pal = getPalette(cfg.theme, wx.weatherCode, wx.isDay);
  gfx->fillScreen(pal.bg);
  renderTopBar(cfg, wx, pal, 2);

  gfx->drawRoundRect(10, 52, 460, 368, 6, pal.pwBorder);
  gfx->drawRoundRect(11, 53, 458, 366, 5, pal.pwBorder);

  if (mp.ready && gMapCanvas) {
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    gfx->draw16bitRGBBitmap(12, 54, gMapCanvas, MAP_W, MAP_H);
    xSemaphoreGive(stateMutex);

    int cx = 12 + MAP_W / 2;
    int cy = 54 + MAP_H / 2;
    gfx->drawCircle(cx, cy, 24, pal.sky);
    gfx->fillCircle(cx, cy, 7, pal.pwCard);
    gfx->fillCircle(cx, cy, 5, pal.isLight ? RGB565(245, 158, 11) : C_AMBER);
    gfx->drawCircle(cx, cy, 7, pal.textPri);
  } else {
    gfx->fillRect(12, 54, MAP_W, MAP_H, pal.pwCard);
    if (!gWifiConnected) {
      gfx->setTextSize(2);
      gfx->setTextColor(pal.amber);
      gfx->setCursor(96, 224);
      gfx->print("Swipe down to set up Wi-Fi");
    }
  }

  gfx->fillRoundRect(18, 60, 232, 30, 10, pal.pwCard);
  gfx->drawRoundRect(18, 60, 232, 30, 10, pal.sky);
  gfx->setTextSize(2);
  gfx->setTextColor(pal.textPri);
  gfx->setCursor(28, 67);
  char cityBadge[19];
  snprintf(cityBadge, sizeof(cityBadge), "%s %d%s",
           cfg.cityName, (int)roundf(wx.temp), cfg.useFahrenheit ? "F" : "C");
  cityBadge[18] = '\0';
  gfx->print(cityBadge);

  gfx->fillRoundRect(318, 60, 144, 30, 10, pal.pwCard);
  gfx->drawRoundRect(318, 60, 144, 30, 10, mp.loading ? pal.amber : pal.green);
  gfx->setTextSize(1);
  gfx->setTextColor(mp.loading ? pal.amber : pal.green);
  gfx->setCursor(328, 71);
  if (mp.loading) gfx->print("Updating map...");
  else if (mp.ready) {
    char radTimeDisp[16];
    formatStoredHm24(mp.radarTimeStr, cfg.use24Hour, radTimeDisp, sizeof(radTimeDisp));
    gfx->printf("Radar %s %s", radTimeDisp, mp.hasEchoes ? "Rain" : "Clear");
  }
  else gfx->print("PRECIPITATION MAP");

  if (mp.loading && gWifiConnected) {
    drawMapUpdatingOverlay(cfg.mapZoom, pal);
  }

  gfx->fillRoundRect(10, 424, 310, 48, 10, pal.pwCard);
  gfx->drawRoundRect(10, 424, 310, 48, 10, pal.pwBorder);

  gfx->fillCircle(24,  440, 4, pal.sky);
  gfx->setTextSize(1);
  gfx->setTextColor(pal.textPri);
  gfx->setCursor(33,  437);
  gfx->print("Light");
  gfx->fillCircle(78,  440, 4, pal.green);
  gfx->setCursor(87,  437);
  gfx->print("Mod");
  gfx->fillCircle(120, 440, 4, pal.purple);
  gfx->setCursor(129, 437);
  gfx->print("Heavy");
  gfx->setTextColor(pal.textMuted);
  gfx->setCursor(172, 437);
  gfx->print("OpenStreetMap+RainViewer");
  gfx->setTextColor(pal.sky);
  gfx->setCursor(22, 454);
  gfx->print("Swipe left Tidecast | down Settings");

  drawBtn(326, 424, 44, 48, pal.tileBg, pal.pwBorder, "-", pal.textPri, 3);
  char zLbl[8];
  snprintf(zLbl, sizeof(zLbl), "z%d", cfg.mapZoom);
  drawBtn(374, 424, 48, 48, pal.pwCard, pal.pwBorder, zLbl, pal.amber, 2);
  drawBtn(426, 424, 44, 48, pal.tileBg, pal.pwBorder, "+", pal.textPri, 3);

  drawCriticalPerimeterIfNeeded(al, pal);
}

// ---------------- Render View 3: Tidecast NOAA Tides & Tidepooling Screen (3.1) ----------------
void renderTidecastScreen(const AppSettings &cfg, const WeatherSnapshot &wx, TideSnapshot td, const AlertSnapshot &al) {
  ThemePalette pal = getPalette(cfg.theme, wx.weatherCode, wx.isDay);
  gfx->fillScreen(pal.bg);
  renderTopBar(cfg, wx, pal, 3);

  refreshTideDerivedFields(td, cfg.poolThresholdFt, wx.utcOffsetSec, cfg.use24Hour);
  float unitMul = cfg.useFahrenheit ? 1.0f : 0.3048f;
  const char* unitLbl = cfg.useFahrenheit ? "ft" : "m";

  // 1. Tidecast Hero Summary Card (10, 52, 460, 110)
  gfx->fillRoundRect(10, 52, 460, 110, 12, pal.pwCard);
  gfx->drawRoundRect(10, 52, 460, 110, 12, pal.sky);

  gfx->setTextSize(2);
  gfx->setTextColor(pal.sky);
  gfx->setCursor(22, 62);
  gfx->print("TIDECAST");

  gfx->setTextSize(1);
  gfx->setTextColor(pal.textMuted);
  gfx->setCursor(128, 67);
  gfx->printf("%s (#%s)", td.stationName, td.stationId);

  // Tidepooling Window row
  gfx->setTextSize(2);
  if (td.valid && td.hasPoolWindow) {
    gfx->setTextColor(pal.green);
    gfx->setCursor(22, 88);
    gfx->print(td.poolWindowStr);
  } else if (td.valid) {
    gfx->setTextColor(pal.textMuted);
    gfx->setCursor(22, 88);
    gfx->printf("No low <= %.1f%s in range", cfg.poolThresholdFt * unitMul, unitLbl);
  } else {
    gfx->setTextColor(pal.amber);
    gfx->setCursor(22, 88);
    gfx->print(gWifiConnected ? "Fetching NOAA CO-OPS..." : "Swipe down to set up Wi-Fi");
  }

  // Marine / Coastal Safety Alert Pill (tappable -> VIEW_ALERTS)
  bool hasOutage = al.gridOutage || al.testSimActive;
  if (hasOutage || al.nwsCount > 0) {
    bool isCrit = hasOutage || (al.maxSeverity >= SEV_SEVERE);
    uint16_t ac = isCrit ? pal.red : pal.amber;
    uint16_t ab = isCrit ? pal.redBg : pal.amberBg;
    gfx->fillRoundRect(22, 118, 286, 24, 10, ab);
    gfx->drawRoundRect(22, 118, 286, 24, 10, ac);
    gfx->setTextSize(1);
    gfx->setTextColor(ac);
    gfx->setCursor(32, 126);
    if (hasOutage) {
      gfx->print("! GRID OUTAGE - TAP FOR DETAILS");
    } else if (al.nwsCount == 1) {
      gfx->printf("! %s (Tap)", al.items[0].event);
    } else {
      gfx->printf("! %d Alerts: %s (Tap)", al.nwsCount, al.items[0].event);
    }
  } else {
    gfx->fillRoundRect(22, 118, 186, 24, 10, pal.greenBg);
    gfx->drawRoundRect(22, 118, 186, 24, 10, pal.green);
    gfx->setTextSize(1);
    gfx->setTextColor(pal.green);
    gfx->setCursor(32, 126);
    gfx->print("Safety: No active NWS alerts");
  }

  // Right Hero: Current Tide Height + Rising/Falling Trend
  if (td.valid) {
    char hStr[16];
    snprintf(hStr, sizeof(hStr), "%.1f", td.currentHeightFt * unitMul);
    int hw = (int)strlen(hStr) * 24;
    gfx->setTextSize(4);
    gfx->setTextColor(pal.textPri);
    gfx->setCursor(426 - hw, 64);
    gfx->print(hStr);
    gfx->setTextSize(2);
    gfx->setTextColor(pal.textMuted);
    gfx->setCursor(430, 78);
    gfx->print(unitLbl);

    uint16_t trCol = td.rising ? pal.sky : pal.teal;
    gfx->setTextSize(2);
    gfx->setTextColor(trCol);
    gfx->setCursor(356, 120);
    gfx->print(td.rising ? "^ RISING" : "v FALLING");
  }

  // 2. 24-Hour Smooth Tide Curve Card (10, 168, 460, 192)
  gfx->fillRoundRect(10, 168, 460, 192, 12, pal.pwCard);
  gfx->drawRoundRect(10, 168, 460, 192, 12, pal.pwBorder);

  time_t nowUtc = time(nullptr);
  if (td.valid && nowUtc > 1700000000L) {
    int64_t tStart = (int64_t)nowUtc - 4LL * 3600LL;
    int64_t tEnd   = (int64_t)nowUtc + 20LL * 3600LL;
    const int plotX0 = 38, plotW = 420;
    const int plotY0 = 182, plotH = 144; // y: 182..326

    float minH = -1.5f, maxH = 6.5f;
    for (int i = 0; i < td.count; i++) {
      if (td.pts[i].heightFt - 0.8f < minH) minH = td.pts[i].heightFt - 0.8f;
      if (td.pts[i].heightFt + 0.8f > maxH) maxH = td.pts[i].heightFt + 0.8f;
    }
    float spanH = max(2.0f, maxH - minH);

    auto yForFt = [&](float ft) -> int {
      float norm = (ft - minH) / spanH;
      int py = plotY0 + plotH - (int)roundf(norm * plotH);
      return constrain(py, plotY0, plotY0 + plotH);
    };

    // Zero MLLW dashed line & Tidepool threshold line
    int yZero = yForFt(0.0f);
    int yPool = yForFt(cfg.poolThresholdFt);
    for (int x = plotX0; x < plotX0 + plotW; x += 6) {
      gfx->drawFastHLine(x, yZero, 3, pal.pwBorder);
      gfx->drawPixel(x, yPool, pal.green);
    }
    gfx->setTextSize(1);
    gfx->setTextColor(pal.textMuted);
    gfx->setCursor(14, yZero - 3);
    gfx->print("0.0");

    // Filled SmoothStep Tide Wave
    int prevPy = -1;
    for (int dx = 0; dx < plotW; dx += 2) {
      int64_t ts = tStart + (tEnd - tStart) * dx / plotW;
      float hFt = 0.0f;
      bool ris = true;
      if (!interpolateTideAt(ts, td, hFt, ris)) continue;
      int py = yForFt(hFt);
      uint16_t fillCol = (hFt <= cfg.poolThresholdFt) ? pal.greenBg : pal.oceanFill;
      int fillH = (plotY0 + plotH) - py;
      if (fillH > 0) {
        gfx->fillRect(plotX0 + dx, py, 2, fillH, fillCol);
      }
      uint16_t crestCol = (hFt <= cfg.poolThresholdFt) ? pal.green : pal.sky;
      if (prevPy >= 0) {
        gfx->drawLine(plotX0 + dx - 2, prevPy, plotX0 + dx, py, crestCol);
        gfx->drawLine(plotX0 + dx - 2, prevPy + 1, plotX0 + dx, py + 1, crestCol);
      }
      prevPy = py;
    }

    // Time Axis Labels every 6h
    for (int hOff = 0; hOff <= 24; hOff += 6) {
      int64_t tickTs = tStart + (int64_t)hOff * 3600LL;
      int tx = plotX0 + (int)((tickTs - tStart) * plotW / (tEnd - tStart));
      gfx->drawFastVLine(tx, plotY0 + plotH, 4, pal.textMuted);
      time_t locTick = (time_t)(tickTs + wx.utcOffsetSec);
      struct tm tTm;
      gmtime_r(&locTick, &tTm);
      gfx->setTextSize(1);
      gfx->setTextColor(pal.textMuted);
      gfx->setCursor(max(14, tx - 12), plotY0 + plotH + 8);
      if (cfg.use24Hour) {
        gfx->printf("%02d:00", tTm.tm_hour);
      } else {
        int h12 = tTm.tm_hour % 12;
        if (h12 == 0) h12 = 12;
        gfx->printf("%d%s", h12, (tTm.tm_hour >= 12) ? "PM" : "AM");
      }
    }

    // Mark High/Low extrema inside chart window
    for (int i = 0; i < td.count; i++) {
      int64_t ep = td.pts[i].epochUtc;
      if (ep < tStart + 900 || ep > tEnd - 900) continue;
      int ex = plotX0 + (int)((ep - tStart) * plotW / (tEnd - tStart));
      int ey = yForFt(td.pts[i].heightFt);
      uint16_t mCol = td.pts[i].isHigh ? pal.sky : ((td.pts[i].heightFt <= cfg.poolThresholdFt) ? pal.green : pal.teal);
      gfx->fillCircle(ex, ey, 3, mCol);
      gfx->setTextSize(1);
      gfx->setTextColor(pal.textPri);
      int ly = td.pts[i].isHigh ? max(plotY0 + 2, ey - 11) : min(plotY0 + plotH - 9, ey + 5);
      gfx->setCursor(constrain(ex - 14, plotX0, plotX0 + plotW - 30), ly);
      gfx->printf("%s%.1f", td.pts[i].isHigh ? "H " : "L ", td.pts[i].heightFt * unitMul);
    }

    // Glowing "NOW" Orb on Wave
    int nowX = plotX0 + (int)(((int64_t)nowUtc - tStart) * plotW / (tEnd - tStart));
    int nowY = yForFt(td.currentHeightFt);
    gfx->drawFastVLine(nowX, plotY0, plotH, pal.sky);
    gfx->fillCircle(nowX, nowY, 6, pal.isLight ? RGB565(245, 158, 11) : C_AMBER);
    gfx->fillCircle(nowX, nowY, 3, 0xFFFF);
  } else {
    gfx->setTextSize(2);
    gfx->setTextColor(pal.textMuted);
    gfx->setCursor(92, 254);
    gfx->print("Waiting for NTP & NOAA tide curve...");
  }

  // 3. Next 3 Upcoming High / Low Tide Tiles (y: 366, h: 104)
  int shown = 0;
  for (int i = 0; i < td.count && shown < 3; i++) {
    if (nowUtc > 1700000000L && td.pts[i].epochUtc <= (int64_t)nowUtc) continue;
    int cx = 10 + shown * 156;
    bool isH = td.pts[i].isHigh;
    bool isPool = (!isH && td.pts[i].heightFt <= cfg.poolThresholdFt + 0.05f);
    uint16_t bd = isPool ? pal.green : pal.pwBorder;

    gfx->fillRoundRect(cx, 366, 148, 104, 10, pal.tileBg);
    gfx->drawRoundRect(cx, 366, 148, 104, 10, bd);

    gfx->setTextSize(2);
    gfx->setTextColor(isH ? pal.sky : (isPool ? pal.green : pal.teal));
    gfx->setCursor(cx + 12, 376);
    gfx->print(isH ? "HIGH" : (isPool ? "POOL LOW" : "LOW"));

    time_t locEv = (time_t)(td.pts[i].epochUtc + wx.utcOffsetSec);
    struct tm evTm;
    gmtime_r(&locEv, &evTm);
    char evTimeStr[16];
    formatTimeHm(evTm.tm_hour, evTm.tm_min, cfg.use24Hour, false, evTimeStr, sizeof(evTimeStr));
    gfx->setTextSize(2);
    gfx->setTextColor(pal.textPri);
    gfx->setCursor(cx + 12, 404);
    gfx->print(evTimeStr);

    gfx->setTextSize(3);
    gfx->setTextColor(isPool ? pal.green : pal.textPri);
    gfx->setCursor(cx + 12, 432);
    gfx->printf("%.1f", td.pts[i].heightFt * unitMul);

    gfx->setTextSize(2);
    gfx->setTextColor(pal.textMuted);
    gfx->setCursor(cx + 108, 439);
    gfx->print(unitLbl);
    shown++;
  }

  drawCriticalPerimeterIfNeeded(al, pal);
}

// ---------------- Render View 3: Critical Outage & Weather Alerts Detail (3.3) ----------------
void renderAlertsScreen(const AppSettings &cfg, const WeatherSnapshot &wx, const EnergySnapshot &en, const AlertSnapshot &al) {
  ThemePalette pal = getPalette(cfg.theme, wx.weatherCode, wx.isDay);
  gfx->fillScreen(pal.bg);
  bool hasOutage = al.gridOutage || al.testSimActive;
  uint16_t hdrBg = (hasOutage || al.maxSeverity >= SEV_SEVERE) ? pal.redBg : pal.topBar;

  gfx->fillRect(0, 0, 480, 48, hdrBg);
  gfx->drawFastHLine(0, 48, 480, hasOutage ? pal.red : pal.amber);
  gfx->setTextSize(2);
  gfx->setTextColor(pal.textPri);
  gfx->setCursor(14, 16);
  gfx->print("Outage & Weather Alerts");
  drawBtn(380, 7, 88, 34, pal.tileBg, pal.pwBorder, "BACK", pal.textPri, 2);

  // Utility Grid Status Card (compact single-line size-1 Powerwall details matching weather alert cards)
  gfx->fillRoundRect(14, 56, 452, 66, 10, hasOutage ? pal.redBg : pal.greenBg);
  gfx->drawRoundRect(14, 56, 452, 66, 10, hasOutage ? pal.red : pal.green);
  gfx->setTextSize(2);
  gfx->setTextColor(hasOutage ? pal.red : pal.green);
  gfx->setCursor(24, 66);
  gfx->print(hasOutage ? "! UTILITY GRID OUTAGE !" : "UTILITY GRID: CONNECTED");

  gfx->setTextSize(1);
  gfx->setTextColor(pal.textPri);
  gfx->setCursor(24, 96);
  char pwRow[72];
  if (hasOutage) {
    snprintf(pwRow, sizeof(pwRow), "Powerwall Backup: %.0f%% (Reserve %.0f%%) | Home Load: %.2f kW | Solar: %.2f kW",
             en.batteryPct, en.reservePct, en.houseKw, en.solarKw);
  } else {
    snprintf(pwRow, sizeof(pwRow), "Powerwall: %.0f%% (Reserve %.0f%%) | Solar: %.2f kW | Home Load: %.2f kW",
             en.batteryPct, en.reservePct, en.solarKw, en.houseKw);
  }
  gfx->print(pwRow);

  // Active NWS Weather / Marine Alerts List
  int y = 132;
  if (al.testSimActive && al.nwsCount == 0) {
    gfx->fillRoundRect(14, y, 452, 82, 10, pal.redBg);
    gfx->drawRoundRect(14, y, 452, 82, 10, pal.red);
    gfx->setTextSize(2);
    gfx->setTextColor(pal.red);
    gfx->setCursor(26, y + 10);
    gfx->print("[SEVERE] Simulated Storm Warning");
    gfx->setTextSize(1);
    gfx->setTextColor(pal.textPri);
    gfx->setCursor(26, y + 38);
    gfx->print("Test alert active for 45 seconds to verify screen auto-wake & banner.");
    y += 92;
  }

  if (al.nwsCount == 0 && !al.testSimActive) {
    gfx->fillRoundRect(14, y, 452, 76, 10, pal.pwCard);
    gfx->drawRoundRect(14, y, 452, 76, 10, pal.pwBorder);
    gfx->setTextSize(2);
    gfx->setTextColor(pal.green);
    gfx->setCursor(26, y + 16);
    gfx->print("No active NOAA / NWS alerts");
    gfx->setTextSize(1);
    gfx->setTextColor(pal.textMuted);
    gfx->setCursor(26, y + 46);
    gfx->printf("Monitoring %.2f, %.2f (%s) every 3 minutes.", cfg.latitude, cfg.longitude, cfg.cityName);
  } else {
    int show = min(al.nwsCount, 3);
    for (int i = 0; i < show; i++) {
      bool sev = (al.items[i].severity >= SEV_SEVERE);
      uint16_t col = sev ? pal.red : pal.amber;
      uint16_t bg  = sev ? pal.redBg : pal.amberBg;
      gfx->fillRoundRect(14, y, 452, 80, 10, bg);
      gfx->drawRoundRect(14, y, 452, 80, 10, col);

      gfx->setTextSize(2);
      gfx->setTextColor(col);
      gfx->setCursor(24, y + 10);
      char titleLine[34];
      snprintf(titleLine, sizeof(titleLine), "[%s] %s",
               (al.items[i].severity == SEV_EXTREME) ? "EXTREME" : sev ? "SEVERE" : "MODERATE",
               al.items[i].event);
      titleLine[33] = '\0';
      gfx->print(titleLine);

      // Wrap headline across 2 compact lines (70 chars/line)
      gfx->setTextSize(1);
      gfx->setTextColor(pal.textPri);
      char l1[72], l2[72];
      strlcpy(l1, al.items[i].headline, sizeof(l1));
      gfx->setCursor(24, y + 38);
      gfx->print(l1);
      if (strlen(al.items[i].headline) > 70) {
        strlcpy(l2, al.items[i].headline + 70, sizeof(l2));
        gfx->setCursor(24, y + 54);
        gfx->print(l2);
      }
      y += 86;
    }
  }

  drawBtn(14, 416, 452, 50, pal.tileBg, pal.pwBorder, "CLOSE", pal.textPri, 2);
}

// ---------------- Render View 4: Pull-Down Settings Screen ----------------
void renderSetupMenu(const AppSettings &cfg, const WeatherSnapshot &wx) {
  ThemePalette pal = getPalette(cfg.theme, wx.weatherCode, wx.isDay);
  gfx->fillScreen(pal.bg);
  gfx->fillRect(0, 0, 480, 46, pal.topBar);
  gfx->drawFastHLine(0, 46, 480, pal.pwBorder);

  gfx->setTextSize(2);
  gfx->setTextColor(pal.textPri);
  gfx->setCursor(16, 15);
  gfx->print("Settings");
  drawBtn(382, 6, 84, 34, pal.tileBg, pal.pwBorder, "DONE", pal.textPri, 2);

  // Compact Network & BLE Status Card (16, 54, 448, 66)
  gfx->fillRoundRect(16, 54, 448, 66, 10, pal.pwCard);
  gfx->drawRoundRect(16, 54, 448, 66, 10, pal.pwBorder);

  gfx->setTextSize(2);
  if (gWifiConnected) {
    gfx->setTextColor(pal.green);
    gfx->setCursor(26, 62);
    char ssTrim[28];
    snprintf(ssTrim, sizeof(ssTrim), "Wi-Fi: %s", gConnectedSsid);
    gfx->print(ssTrim);
  } else {
    char stCopy[48];
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    strlcpy(stCopy, gWifiStatusMsg, sizeof(stCopy));
    xSemaphoreGive(stateMutex);
    gfx->setTextColor(gWifiConnecting ? pal.sky : pal.amber);
    gfx->setCursor(26, 62);
    char trimSt[32];
    strlcpy(trimSt, stCopy, sizeof(trimSt));
    gfx->print(trimSt);
  }

  bool pairingOpen = (gBlePairingUntilMs != 0 && (long)(millis() - gBlePairingUntilMs) < 0);
  gfx->setTextSize(1);
  gfx->setTextColor(pairingOpen ? pal.purple : pal.textMuted);
  gfx->setCursor(26, 88);
  if (pairingOpen) {
    gfx->print("BLE PAIRING OPEN (2m): Connect to 'Hallstat Panel' on your phone");
  } else if (gWifiConnected) {
    gfx->printf("Web: http://%s (hallstat-panel.local) | BLE: %d paired", gLanIp, (int)gBleBondCount);
  } else {
    gfx->printf("Hotspot AP: Hallstat-Panel (http://192.168.4.1) | BLE: %d paired", (int)gBleBondCount);
  }
  gfx->setTextColor(pal.textMuted);
  gfx->setCursor(26, 104);
  gfx->printf("City: %s | WoL MAC: %s", cfg.cityName, gMacStr[0] ? gMacStr : "pending");

  // Section 1: 4-Theme Segmented Selector (Feels / Dark / OLED / Light)
  gfx->setTextSize(1);
  gfx->setTextColor(pal.textMuted);
  gfx->setCursor(18, 128);
  gfx->print("APPEARANCE THEME");

  static const char* TH_NAMES[4] = {"Feels", "Dark", "OLED", "Light"};
  for (int i = 0; i < 4; i++) {
    int bx = 16 + i * 114;
    int bw = (i == 3) ? 106 : 106;
    bool sel = (cfg.theme == (uint8_t)i);
    uint16_t fill = sel ? pal.sky : pal.tileBg;
    uint16_t bord = sel ? pal.sky : pal.pwBorder;
    uint16_t txt  = sel ? (pal.isLight ? 0xFFFF : 0x0862) : pal.textPri;
    drawBtn(bx, 142, bw, 46, fill, bord, TH_NAMES[i], txt, 2);
  }

  // Section 2: Set Up Wi-Fi & Screen Rotation
  drawBtn(16,  200, 232, 52, pal.greenBg, pal.green, "SET UP WI-FI", pal.green, 2);
  char rotLbl[22];
  snprintf(rotLbl, sizeof(rotLbl), "ROTATE: %d", cfg.rotation * 90);
  drawBtn(258, 200, 206, 52, pal.tileBg, pal.sky, rotLbl, pal.sky, 2);

  // Section 3: Hotspot AP & Bluetooth Phone Pairing
  char apLbl[24];
  snprintf(apLbl, sizeof(apLbl), "HOTSPOT: %s", gApActive ? "ON" : "OFF");
  drawBtn(16,  262, 232, 48, gApActive ? pal.amberBg : pal.tileBg,
          gApActive ? pal.amber : pal.pwBorder, apLbl, gApActive ? pal.amber : pal.textPri, 2);
  drawBtn(258, 262, 206, 48, pairingOpen ? pal.purpleBg : pal.tileBg, pal.purple,
          pairingOpen ? "PAIRING..." : "PAIR PHONE", pal.purple, 2);

  // Section 4: Clock (12h/24h), Units, Brightness & Sleep (4-column symmetrical grid)
  char clkLbl[14], unLbl[14], brLbl[14];
  snprintf(clkLbl, sizeof(clkLbl), "%s", cfg.use24Hour ? "24-HR" : "12-HR");
  snprintf(unLbl,  sizeof(unLbl),  "UNIT:%s", cfg.useFahrenheit ? "F" : "C");
  snprintf(brLbl,  sizeof(brLbl),  "BRT:%d%%", (int)roundf(cfg.brightness * 100.0f / 255.0f));
  drawBtn(16,  320, 106, 48, pal.tileBg,   pal.sky,      clkLbl, pal.sky,     2);
  drawBtn(130, 320, 106, 48, pal.tileBg,   pal.pwBorder, unLbl,  pal.amber,   2);
  drawBtn(244, 320, 106, 48, pal.tileBg,   pal.pwBorder, brLbl,  pal.textPri, 2);
  drawBtn(358, 320, 106, 48, pal.purpleBg, pal.purple,   "SLEEP",pal.purple,  2);

  // Bottom Close & Pull-Up Handle
  drawBtn(16, 382, 448, 48, pal.pwCard, pal.sky, "CLOSE SETTINGS", pal.textPri, 2);
  gfx->fillRoundRect(210, 446, 60, 5, 2, pal.pwBorder);
  gfx->setTextSize(1);
  gfx->setTextColor(pal.textMuted);
  gfx->setCursor(168, 459);
  gfx->print("Swipe up anywhere to close");
}

// ---------------- Render View 5 & 6: Wi-Fi List & QWERTY Keyboard ----------------
void renderWifiList(const AppSettings &cfg, const WeatherSnapshot &wx) {
  ThemePalette pal = getPalette(cfg.theme, wx.weatherCode, wx.isDay);
  gfx->fillScreen(pal.bg);
  gfx->fillRect(0, 0, 480, 48, pal.topBar);
  gfx->drawFastHLine(0, 48, 480, pal.pwBorder);
  gfx->setTextSize(2);
  gfx->setTextColor(pal.textPri);
  gfx->setCursor(16, 16);
  gfx->print("Select 2.4 GHz Wi-Fi");

  xSemaphoreTake(stateMutex, portMAX_DELAY);
  int count = min(gScanCount, 6);
  WifiScanItem items[6];
  for (int i = 0; i < count; i++) items[i] = gScanList[i];
  xSemaphoreGive(stateMutex);

  if (count == 0) {
    gfx->setTextSize(2);
    gfx->setTextColor(pal.amber);
    gfx->setCursor(24, 120);
    gfx->print(gScanReq ? "Scanning 2.4 GHz networks..." : "No networks found. Tap RESCAN.");
  } else {
    for (int i = 0; i < count; i++) {
      int ry = 58 + i * 56;
      gfx->fillRoundRect(16, ry, 448, 48, 8, pal.pwCard);
      gfx->drawRoundRect(16, ry, 448, 48, 8, pal.pwBorder);
      uint16_t sigCol = (items[i].rssi >= -65) ? pal.green : (items[i].rssi >= -78) ? pal.amber : pal.red;
      gfx->fillCircle(32, ry + 24, 5, sigCol);
      gfx->setTextSize(2);
      gfx->setTextColor(pal.textPri);
      gfx->setCursor(48, ry + 16);
      char sTrim[24];
      strlcpy(sTrim, items[i].ssid, sizeof(sTrim));
      gfx->print(sTrim);
      gfx->setTextSize(1);
      gfx->setTextColor(pal.textMuted);
      gfx->setCursor(360, ry + 20);
      gfx->printf("%lddBm %s", (long)items[i].rssi, items[i].open ? "OPEN" : "LOCK");
    }
  }
  drawBtn(16,  410, 216, 54, pal.tileBg, pal.sky,      "RESCAN", pal.sky,     2);
  drawBtn(248, 410, 216, 54, pal.tileBg, pal.pwBorder, "BACK",   pal.textPri, 2);
}

void updatePasswordBoxOnly() {
  ThemePalette pal = getPalette(gSettings.theme, gWeather.weatherCode, gWeather.isDay);
  gfx->fillRoundRect(12, 56, 374, 48, 8, pal.pwCard);
  gfx->drawRoundRect(12, 56, 374, 48, 8, pal.sky);
  bool hasSavedForPending = (strcmp(pendingSsid, gSettings.wifiSsid) == 0 && gSettings.wifiPass[0] != '\0');
  gfx->setTextSize(2);
  gfx->setTextColor(typedPass[0] ? pal.textPri : (hasSavedForPending ? pal.green : pal.textMuted));
  gfx->setCursor(22, 72);
  if (typedPass[0] == '\0') {
    gfx->print(hasSavedForPending ? "Saved (CONNECT or type new)" : "Tap keys to enter password");
  } else {
    int len = strlen(typedPass);
    const char* disp = (len > 28) ? (typedPass + len - 28) : typedPass;
    gfx->print(disp);
  }
}

void renderWifiKeyboard(const AppSettings &cfg, const WeatherSnapshot &wx) {
  ThemePalette pal = getPalette(cfg.theme, wx.weatherCode, wx.isDay);
  gfx->fillScreen(pal.bg);
  gfx->fillRect(0, 0, 480, 48, pal.topBar);
  gfx->drawFastHLine(0, 48, 480, pal.pwBorder);
  gfx->setTextSize(2);
  gfx->setTextColor(pal.green);
  gfx->setCursor(12, 16);
  char hdr[28];
  snprintf(hdr, sizeof(hdr), "SSID: %s", pendingSsid);
  gfx->print(hdr);
  drawBtn(384, 7, 86, 34, pal.tileBg, pal.pwBorder, "BACK", pal.textPri, 2);

  updatePasswordBoxOnly();
  drawBtn(394, 56, 74, 48, pal.redBg, pal.red, "CLR", pal.red, 2);

  for (int r = 0; r < 4; r++) {
    int ky = 116 + r * 68;
    for (int c = 0; c < 10; c++) {
      int kx = 6 + c * 47;
      char ch[2] = {KB_LAYOUT[kbLayer][r][c], '\0'};
      drawBtn(kx, ky, 44, 62, pal.pwCard, pal.pwBorder, ch, pal.textPri, 2);
    }
  }
  const char* modeLbl = (kbLayer == 0) ? "ABC" : (kbLayer == 1) ? "#+=" : "abc";
  drawBtn(6,   400, 104, 66, pal.tileBg,  pal.sky,      modeLbl,   pal.sky,     2);
  drawBtn(116, 400, 114, 66, pal.tileBg,  pal.pwBorder, "SPACE",   pal.textPri, 2);
  drawBtn(236, 400, 106, 66, pal.amberBg, pal.amber,    "DEL",     pal.amber,   2);
  drawBtn(348, 400, 126, 66, pal.greenBg, pal.green,    "CONNECT", pal.green,   2);
}

void renderCurrentView() {
  AppSettings cfg;
  WeatherSnapshot wx;
  ForecastSnapshot fc;
  EnergySnapshot en;
  MapSnapshot mp;
  TideSnapshot td;
  AlertSnapshot al;
  xSemaphoreTake(stateMutex, portMAX_DELAY);
  cfg = gSettings;
  wx  = gWeather;
  fc  = gForecast;
  en  = gEnergy;
  mp  = gMapInfo;
  td  = gTides;
  al  = gAlerts;
  xSemaphoreGive(stateMutex);

  switch (currentView) {
    case VIEW_DASHBOARD:     renderDashboard(cfg, wx, en, al);       break;
    case VIEW_FORECAST:      renderForecastScreen(cfg, wx, fc, al);  break;
    case VIEW_MAP:           renderMapScreen(cfg, wx, mp, al);       break;
    case VIEW_TIDECAST:      renderTidecastScreen(cfg, wx, td, al);  break;
    case VIEW_ALERTS:        renderAlertsScreen(cfg, wx, en, al);    break;
    case VIEW_SETUP_MENU:    renderSetupMenu(cfg, wx);               break;
    case VIEW_WIFI_LIST:     renderWifiList(cfg, wx);                break;
    case VIEW_WIFI_KEYBOARD: renderWifiKeyboard(cfg, wx);            break;
  }
}

// ---------------- Touch Dispatch (Core 1) ----------------
void handleTap(int16_t tx, int16_t ty) {
  if (isCarouselView(currentView)) {
    // Top-bar carousel next-page pill (358..424)
    if (ty <= 48 && tx >= 358 && tx <= 424) {
      int nextIdx = (carouselPageIndex(currentView) + 1) % 4;
      currentView = carouselViewFromIndex(nextIdx);
      gUiDirty = true;
      return;
    }
    // Refresh button (425..476)
    if (ty <= 48 && tx >= 425) {
      ThemePalette pal = getPalette(gSettings.theme, gWeather.weatherCode, gWeather.isDay);
      drawBtn(428, 7, 40, 33, pal.sky, pal.sky, "..", pal.isLight ? 0xFFFF : 0x0862, 2);
      gForceRefresh = true;
      if (currentView == VIEW_MAP) gMapRefreshReq = true;
      if (currentView == VIEW_TIDECAST) gTideRefreshReq = true;
      return;
    }

    if (currentView == VIEW_DASHBOARD) {
      // Tapping active Alert Pill opens Alerts Detail screen
      bool hasAl = false;
      xSemaphoreTake(stateMutex, portMAX_DELAY);
      hasAl = (gAlerts.nwsCount > 0 || gAlerts.gridOutage || gAlerts.testSimActive);
      xSemaphoreGive(stateMutex);
      if (hasAl && ty >= 118 && ty <= 156 && tx >= 18 && tx <= 250) {
        previousMainView = VIEW_DASHBOARD;
        currentView = VIEW_ALERTS;
        gUiDirty = true;
        return;
      }
      // Tapping City header cycles across all 4 themes (Feels -> Dark -> OLED -> Light)
      if (ty >= 54 && ty <= 114 && tx >= 12 && tx <= 250) {
        bool mapThemeChanged = false;
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        uint8_t prevT = gSettings.theme;
        uint8_t nextT = (gSettings.theme + 1) % 4;
        mapThemeChanged = ((prevT == THEME_LIGHT) != (nextT == THEME_LIGHT));
        gSettings.theme = nextT;
        if (mapThemeChanged) gMapInfo.loading = true;
        AppSettings cp = gSettings;
        xSemaphoreGive(stateMutex);
        saveSettings(cp);
        if (mapThemeChanged) gMapRefreshReq = true;
        gUiDirty = true;
      }
      return;
    }

    if (currentView == VIEW_TIDECAST) {
      // Tapping Safety/Alert row opens Alerts Detail screen
      if (ty >= 112 && ty <= 152 && tx >= 16 && tx <= 320) {
        previousMainView = VIEW_TIDECAST;
        currentView = VIEW_ALERTS;
        gUiDirty = true;
      }
      return;
    }

    if (currentView == VIEW_MAP && ty >= 420) {
      int delta = 0;
      if (tx >= 322 && tx <= 373) delta = -1;
      else if (tx >= 423 && tx <= 476) delta = 1;

      if (delta != 0) {
        uint8_t newZoom = 0;
        uint8_t themeNow = 0;
        int wxCodeNow = 1;
        bool isDayNow = true;
        bool changed = false;

        xSemaphoreTake(stateMutex, portMAX_DELAY);
        int candidate = (int)gSettings.mapZoom + delta;
        if (candidate >= 5 && candidate <= 11) {
          gSettings.mapZoom = (uint8_t)candidate;
          gMapInfo.loading = true;
          newZoom = gSettings.mapZoom;
          themeNow = gSettings.theme;
          wxCodeNow = gWeather.weatherCode;
          isDayNow = gWeather.isDay;
          changed = true;
        }
        AppSettings cp = gSettings;
        xSemaphoreGive(stateMutex);

        if (changed) {
          gMapReqSeq++;
          saveSettings(cp);
          gMapRefreshReq = true;

          // Draw only the updated zoom pill + centered "Updating..." overlay modal
          // without wiping the 480x480 RGB screen, eliminating PSRAM flicker!
          ThemePalette pal = getPalette(themeNow, wxCodeNow, isDayNow);
          char zLbl[8];
          snprintf(zLbl, sizeof(zLbl), "z%u", (unsigned)newZoom);
          drawBtn(374, 424, 48, 48, pal.pwCard, pal.pwBorder, zLbl, pal.amber, 2);
          gfx->fillRoundRect(318, 60, 144, 30, 10, pal.pwCard);
          gfx->drawRoundRect(318, 60, 144, 30, 10, pal.amber);
          gfx->setTextSize(1);
          gfx->setTextColor(pal.amber);
          gfx->setCursor(328, 71);
          gfx->print("Updating map...");
          drawMapUpdatingOverlay(newZoom, pal);
        }
      }
      return;
    }
    return;
  }

  if (currentView == VIEW_ALERTS) {
    if ((ty <= 48 && tx >= 376) || (ty >= 412)) {
      currentView = isCarouselView(previousMainView) ? previousMainView : VIEW_DASHBOARD;
      gUiDirty = true;
    }
    return;
  }

  if (currentView == VIEW_SETUP_MENU) {
    // Top-right DONE button or bottom CLOSE SETTINGS button
    if ((ty <= 48 && tx >= 376) || (ty >= 378 && ty <= 438)) {
      currentView = isCarouselView(previousMainView) ? previousMainView : VIEW_DASHBOARD;
      gUiDirty = true;
      return;
    }
    // Section 1: 4-Theme Selector (Feels / Dark / OLED / Light) at y=138..192
    if (ty >= 138 && ty <= 192 && tx >= 12 && tx <= 468) {
      int idx = constrain((tx - 16) / 114, 0, 3);
      bool mapThemeChanged = false;
      xSemaphoreTake(stateMutex, portMAX_DELAY);
      uint8_t prevT = gSettings.theme;
      uint8_t nextT = (uint8_t)idx;
      mapThemeChanged = ((prevT == THEME_LIGHT) != (nextT == THEME_LIGHT));
      gSettings.theme = nextT;
      if (mapThemeChanged) gMapInfo.loading = true;
      AppSettings cp = gSettings;
      xSemaphoreGive(stateMutex);
      saveSettings(cp);
      if (mapThemeChanged) gMapRefreshReq = true;
      gUiDirty = true;
      return;
    }
    // Section 2: SET UP WI-FI (left) | ROTATE SCREEN (right) at y=198..255
    if (ty >= 198 && ty <= 255) {
      if (tx < 253) {
        if (gScanCount == 0 || (millis() - gLastScanMs > 25000UL)) gScanReq = true;
        currentView = VIEW_WIFI_LIST;
      } else {
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        gSettings.rotation = (gSettings.rotation + 1) % 4;
        gfx->setRotation(gSettings.rotation);
        AppSettings cp = gSettings;
        xSemaphoreGive(stateMutex);
        saveSettings(cp);
      }
      gUiDirty = true;
      return;
    }
    // Section 3: HOTSPOT (left) | PAIR PHONE (right) at y=259..313
    if (ty >= 259 && ty <= 313) {
      if (tx < 253) {
        gManualApEnabled = !gApActive;
        delay(50);
      } else {
        gBlePairingUntilMs = millis() + 120000UL;
        restartBleAdvertisingForPairing();
        Serial.println("[BLE] 2-minute phone pairing window opened from Settings!");
      }
      gUiDirty = true;
      return;
    }
    // Section 4: 12H/24H (16..126) | UNIT (127..240) | BRT (241..354) | SLEEP (355..468) at y=318..372
    if (ty >= 318 && ty <= 372) {
      if (tx < 127) {
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        gSettings.use24Hour = !gSettings.use24Hour;
        AppSettings cp = gSettings;
        xSemaphoreGive(stateMutex);
        saveSettings(cp);
        gUiDirty = true;
      } else if (tx < 241) {
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        gSettings.useFahrenheit = !gSettings.useFahrenheit;
        AppSettings cp = gSettings;
        xSemaphoreGive(stateMutex);
        saveSettings(cp);
        gForceRefresh = true;
        gUiDirty = true;
      } else if (tx < 355) {
        static const uint8_t STEPS[4] = {255, 166, 90, 38};
        xSemaphoreTake(stateMutex, portMAX_DELAY);
        uint8_t cur = gSettings.brightness;
        uint8_t next = STEPS[0];
        for (int i = 0; i < 4; i++) {
          if (abs((int)cur - (int)STEPS[i]) < 25) {
            next = STEPS[(i + 1) % 4];
            break;
          }
        }
        gSettings.brightness = next;
        AppSettings cp = gSettings;
        xSemaphoreGive(stateMutex);
        saveSettings(cp);
        applyBacklight();
        gUiDirty = true;
      } else {
        currentView = isCarouselView(previousMainView) ? previousMainView : VIEW_DASHBOARD;
        renderCurrentView();
        setScreenSleep(true, "Settings SLEEP button");
      }
      return;
    }
    return;
  }

  if (currentView == VIEW_WIFI_LIST) {
    if (ty >= 408 && tx < 240) { gScanReq = true; gUiDirty = true; return; }
    if (ty >= 408 && tx >= 240) { currentView = VIEW_SETUP_MENU; gUiDirty = true; return; }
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
    if (ty <= 48 && tx >= 380) { currentView = VIEW_WIFI_LIST; gUiDirty = true; return; }
    if (ty >= 54 && ty <= 106 && tx >= 390) { typedPass[0] = '\0'; updatePasswordBoxOnly(); return; }
    if (ty >= 116 && ty < 388) {
      int row = (ty - 116) / 68;
      int col = (tx - 6) / 47;
      if (row >= 0 && row < 4 && col >= 0 && col < 10) {
        ThemePalette pal = getPalette(gSettings.theme, gWeather.weatherCode, gWeather.isDay);
        char picked = KB_LAYOUT[kbLayer][row][col];
        int kx = 6 + col * 47;
        int ky = 116 + row * 68;
        char chStr[2] = {picked, '\0'};
        drawBtn(kx, ky, 44, 62, pal.sky, pal.sky, chStr, pal.isLight ? 0xFFFF : 0x0862, 2);
        size_t len = strlen(typedPass);
        if (len + 1 < sizeof(typedPass)) {
          typedPass[len] = picked;
          typedPass[len + 1] = '\0';
          updatePasswordBoxOnly();
        }
        delay(55);
        drawBtn(kx, ky, 44, 62, pal.pwCard, pal.pwBorder, chStr, pal.textPri, 2);
      }
      return;
    }
    if (ty >= 398) {
      if (tx < 112) {
        kbLayer = (kbLayer + 1) % 3;
        renderCurrentView();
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
        bool keepExistingPass = (typedPass[0] == '\0' &&
                                 strcmp(pendingSsid, gSettings.wifiSsid) == 0 &&
                                 gSettings.wifiPass[0] != '\0');
        strlcpy(gSettings.wifiSsid, pendingSsid, sizeof(gSettings.wifiSsid));
        if (!keepExistingPass) {
          strlcpy(gSettings.wifiPass, typedPass, sizeof(gSettings.wifiPass));
        }
        AppSettings cp = gSettings;
        xSemaphoreGive(stateMutex);
        saveSettings(cp);
        gManualApEnabled = false;
        gWifiReconnectReq = true;
        currentView = VIEW_DASHBOARD;
        gUiDirty = true;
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
    }
  } else if (line.equalsIgnoreCase("SLEEP")) {
    setScreenSleep(true, "Serial SLEEP");
  } else if (line.equalsIgnoreCase("WAKE")) {
    setScreenSleep(false, "Serial WAKE");
  } else if (line.equalsIgnoreCase("FORECAST") || line.equalsIgnoreCase("FCST")) {
    currentView = VIEW_FORECAST;
    gUiDirty = true;
  } else if (line.equalsIgnoreCase("MAP")) {
    currentView = VIEW_MAP;
    gUiDirty = true;
  } else if (line.equalsIgnoreCase("TIDE")) {
    currentView = VIEW_TIDECAST;
    gUiDirty = true;
  } else if (line.equalsIgnoreCase("ALERTS")) {
    currentView = VIEW_ALERTS;
    gUiDirty = true;
  } else if (line.equalsIgnoreCase("HOME")) {
    currentView = VIEW_DASHBOARD;
    gUiDirty = true;
  } else if (line.equalsIgnoreCase("SETTINGS")) {
    previousMainView = isCarouselView(currentView) ? currentView : VIEW_DASHBOARD;
    currentView = VIEW_SETUP_MENU;
    gUiDirty = true;
  } else if (line.equalsIgnoreCase("CLOCK:24") || line.equalsIgnoreCase("CLOCK:12")) {
    bool want24 = line.endsWith("24");
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    gSettings.use24Hour = want24;
    AppSettings cp = gSettings;
    xSemaphoreGive(stateMutex);
    saveSettings(cp);
    gUiDirty = true;
    Serial.printf("[Serial] Saved clock format: %s\n", want24 ? "24-hour" : "12-hour");
  } else if (line.equalsIgnoreCase("STATUS")) {
    bool wxOk = false, enOk = false, tdOk = false, mpOk = false, mpLoad = false, c24 = false;
    xSemaphoreTake(stateMutex, portMAX_DELAY);
    wxOk   = gWeather.valid;
    enOk   = gEnergy.live;
    tdOk   = gTides.valid;
    mpOk   = gMapInfo.ready;
    mpLoad = gMapInfo.loading;
    c24    = gSettings.use24Hour;
    xSemaphoreGive(stateMutex);
    Serial.printf("[Status] wifi=%d wx=%d en=%d tide=%d map=%d mapLoad=%d clk24=%d view=%u\n",
                  gWifiConnected ? 1 : 0, wxOk ? 1 : 0, enOk ? 1 : 0,
                  tdOk ? 1 : 0, mpOk ? 1 : 0, mpLoad ? 1 : 0, c24 ? 1 : 0, (unsigned)currentView);
  } else if (line.equalsIgnoreCase("SCREENSHOT")) {
    if (gUiDirty) {
      gUiDirty = false;
      renderCurrentView();
    }
    streamSerialScreenshotRleB64();
  } else if (line.equalsIgnoreCase("BLEPAIR")) {
    gBlePairingUntilMs = millis() + 120000UL;
    restartBleAdvertisingForPairing();
    Serial.println("[Serial] Opened 2-minute BLE phone pairing window.");
  } else if (line.equalsIgnoreCase("REFRESH")) {
    gForceRefresh = true;
    gMapRefreshReq = true;
    gTideRefreshReq = true;
  }
}

// ---------------- Arduino Entrypoints ----------------
void setup() {
  Serial.begin(115200);
  delay(400);
  Serial.println("\n=== Hallstat + Tidecast 86-Box Panel v" HALLSTAT_PANEL_VERSION " (ESP32-S3 480x480) ===");

  stateMutex = xSemaphoreCreateMutex();
  loadSettings();
  initDefaultSnapshots();

  gMapCanvas  = (uint16_t *)ps_malloc(MAP_W * MAP_H * sizeof(uint16_t));
  gMapWorkBuf = (uint16_t *)ps_malloc(MAP_W * MAP_H * sizeof(uint16_t));
  gTileDlBuf  = (uint8_t  *)ps_malloc(TILE_DL_MAX);
  void *pngMem = ps_malloc(sizeof(PNG));
  if (pngMem) gPng = new (pngMem) PNG();
  Serial.printf("[PSRAM] Buffers ready (free PSRAM: %lu KB)\n",
                (unsigned long)(ESP.getFreePsram() / 1024));

  if (!gfx->begin()) {
    Serial.println("[Display] ERROR: gfx->begin() failed!");
  } else {
    gfx->setRotation(gSettings.rotation);
  }

  ledcAttach(PIN_LCD_BL, 5000, 8);
  gLastInteractionMs = millis();
  applyBacklight();

  initTouch();
  renderCurrentView();
  gUiDirty = false;

  // Initialize BLE BEFORE Wi-Fi and keep WIFI_PS_MIN_MODEM enabled so ESP32-S3
  // hardware/software coexistence shares the single 2.4 GHz radio cleanly!
  initBleService();

  Network.begin();
  WiFi.onEvent(onWifiEvent);
  WiFi.persistent(true);
  WiFi.mode(WIFI_STA);
  recoverWifiFromEspIdfIfNeeded();
  WiFi.setSleep(WIFI_PS_MIN_MODEM);
  WiFi.setTxPower(WIFI_POWER_15dBm);
  WiFi.macAddress(gStationMac);
  strlcpy(gMacStr, WiFi.macAddress().c_str(), sizeof(gMacStr));
  delay(50);
  setupWebServer();

  xTaskCreatePinnedToCore(networkTask, "hallstat_net", 18432, nullptr, 1, nullptr, 0);

  Serial.println("[Ready] Swipe 4 screens: Highlights <-> Forecast <-> Radar Map <-> Tidecast Tides.");
}

void loop() {
  if (gApActive) dnsServer.processNextRequest();
  server.handleClient();
  pollWakeOnLanPacket();
  pollBleSecurityAndProximity();
  handleSerialCommands();

  uint8_t rot = 0;
  uint16_t sleepMins = 0;
  int32_t utcOff = -28800;
  xSemaphoreTake(stateMutex, portMAX_DELAY);
  rot = gSettings.rotation;
  sleepMins = gSettings.sleepMinutes;
  utcOff = gWeather.utcOffsetSec;
  xSemaphoreGive(stateMutex);

  int16_t tx = 0, ty = 0;
  if (pollTouch(tx, ty, rot)) {
    gLastInteractionMs = millis();

    if (gScreenSleeping) {
      setScreenSleep(false, "Touchscreen tap-to-wake");
      swallowWakeTouch = true;
      wasTouching = true;
      delay(12);
      return;
    }
    if (swallowWakeTouch) {
      wasTouching = true;
      delay(12);
      return;
    }

    if (!wasTouching) {
      touchStartX = touchLastX = tx;
      touchStartY = touchLastY = ty;
      swipeTriggered = false;
      // Instant key-press feedback on the QWERTY keyboard; all other views evaluate swipe vs tap cleanly
      if (currentView == VIEW_WIFI_KEYBOARD) {
        if (millis() - lastTapMs > 120) {
          lastTapMs = millis();
          handleTap(tx, ty);
        }
      }
    } else {
      touchLastX = tx;
      touchLastY = ty;
      if (!swipeTriggered) {
        int dx = (int)touchLastX - (int)touchStartX;
        int dy = (int)touchLastY - (int)touchStartY;
        if (isCarouselView(currentView)) {
          // Swipe down from the top (y <= 135) pulls down the Settings screen
          if (touchStartY <= 135 && dy >= 50 && abs(dy) > (abs(dx) * 4 / 3)) {
            swipeTriggered = true;
            previousMainView = currentView;
            currentView = VIEW_SETUP_MENU;
            gUiDirty = true;
            Serial.println("[UI] Pulled down Settings screen");
          } else if (abs(dx) >= 60 && abs(dx) > (abs(dy) * 4 / 3)) {
            swipeTriggered = true;
            int p = carouselPageIndex(currentView);
            int nextP = (dx < 0) ? ((p + 1) % 4) : ((p + 3) % 4);
            currentView = carouselViewFromIndex(nextP);
            gUiDirty = true;
            Serial.printf("[UI] Swiped to page %d\n", nextP);
          }
        } else if (currentView == VIEW_SETUP_MENU) {
          // Swipe up anywhere dismisses the pull-down Settings screen
          if (dy <= -50 && abs(dy) > (abs(dx) * 4 / 3)) {
            swipeTriggered = true;
            currentView = isCarouselView(previousMainView) ? previousMainView : VIEW_DASHBOARD;
            gUiDirty = true;
            Serial.println("[UI] Swiped up to close Settings screen");
          }
        }
      }
    }
    wasTouching = true;
  } else {
    if (wasTouching) {
      if (!swallowWakeTouch && !swipeTriggered && currentView != VIEW_WIFI_KEYBOARD) {
        int dx = (int)touchLastX - (int)touchStartX;
        int dy = (int)touchLastY - (int)touchStartY;
        if (abs(dx) < 28 && abs(dy) < 28 && (millis() - lastTapMs > 150)) {
          lastTapMs = millis();
          handleTap(touchStartX, touchStartY);
        }
      }
      wasTouching = false;
      swallowWakeTouch = false;
      swipeTriggered = false;
    }
  }

  if (!gScreenSleeping && sleepMins > 0) {
    unsigned long limitMs = (unsigned long)sleepMins * 60000UL;
    if (millis() - gLastInteractionMs >= limitMs) {
      setScreenSleep(true, "Idle auto-sleep timer");
    }
  }

  if (!gScreenSleeping && isCarouselView(currentView) && !gUiDirty) {
    time_t nowUtc = time(nullptr);
    if (nowUtc > 1700000000L) {
      int nowMin = (int)(((nowUtc + utcOff) / 60) % 60);
      if (nowMin != lastRenderedMinute) gUiDirty = true;
    }
  }

  if (gUiDirty && !gScreenSleeping) {
    gUiDirty = false;
    renderCurrentView();
  }

  delay(12);
}
