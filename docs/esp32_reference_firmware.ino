/*
 * Digital Foreign Exchange Display Board — ESP32 Reference Firmware (v1.0.0)
 * Author: Saudat Bello Adamu
 * Dept. of Banking and Finance — Hussaini Adamu Federal Polytechnic, Kazaure (2026)
 *
 * Hardware: ESP32 + MAX7219 FC-16 (MD_Parola)
 * Enclosure: 600 mm (W) x 900 mm (H) x 50 mm (D) | 12V PSU -> 5V Reg + 12V Battery
 * Default prototype: 24 modules, 6 zones, DATA=23, CLK=18, CS=5
 * Info Panel: Other currency rates available on request. Rates subject to change. Coins not accepted.
 */

#include <WiFi.h>
#include <HTTPClient.h>
#include <WebServer.h>
#include <Preferences.h>
#include <MD_Parola.h>
#include <MD_MAX72xx.h>
#include <SPI.h>
#include <ArduinoJson.h>
#include <time.h>

#define HARDWARE_TYPE MD_MAX72XX::FC16_HW
#define DEFAULT_MAX_DEVICES 24
#define DEFAULT_DATA_PIN 23
#define DEFAULT_CLK_PIN  18
#define DEFAULT_CS_PIN   5

MD_Parola display = MD_Parola(HARDWARE_TYPE, DEFAULT_DATA_PIN, DEFAULT_CLK_PIN, DEFAULT_CS_PIN, DEFAULT_MAX_DEVICES);
WebServer server(80);
Preferences prefs;

String deviceToken;
String rtdbUrl;        // e.g. "https://<project>-default-rtdb.firebaseio.com"
String orgId;
String firebaseToken;  // Firebase Auth ID token for authenticated RTDB reads
String lastCommandId = "";
int configVersion = 1;
int globalBrightness = 6;
bool displayPowerOn = true;
String operatingMode = "automatic";
unsigned long lastRtdbPollMs = 0;

struct ZoneConfig {
  int id;
  String currency;
  String rateType;
  uint8_t startMod;
  uint8_t endMod;
  int rotation; // 0 or 180 (single source of truth; do not double-flip)
  bool enabled;
};

ZoneConfig zones[6] = {
  {0, "USD", "buy",  0,  3,   0, true},
  {1, "USD", "sell", 4,  7,   0, true},
  {2, "GBP", "buy",  8, 11, 180, true},
  {3, "GBP", "sell",12, 15, 180, true},
  {4, "EUR", "buy", 16, 19,   0, true},
  {5, "EUR", "sell",20, 23,   0, true}
};

bool isAuthorized() {
  if (!server.hasHeader("Authorization")) return false;
  String auth = server.header("Authorization");
  return deviceToken.length() > 0 && auth == ("Bearer " + deviceToken);
}

void applyZoneOrientations() {
  for (int i = 0; i < 6; i++) {
    display.setZone(zones[i].id, zones[i].startMod, zones[i].endMod);
    bool flip = (zones[i].rotation == 180);
    display.setZoneEffect(zones[i].id, flip, PA_FLIP_UD);
    display.setZoneEffect(zones[i].id, flip, PA_FLIP_LR);
  }
}

void renderRatesJson(JsonObject rates) {
  for (int i = 0; i < 6; i++) {
    if (!zones[i].enabled) continue;
    JsonObject pair = rates[zones[i].currency];
    if (!pair.isNull()) {
      double val = pair[zones[i].rateType] | 0.0;
      if (val > 0.0) {
        char buf[12];
        snprintf(buf, sizeof(buf), "%.1f", val);
        display.displayZoneText(zones[i].id, buf, PA_CENTER, 0, 0, PA_PRINT, PA_NO_EFFECT);
      }
    }
  }
  display.displayReset();
}

void pollFirebaseRtdb() {
  if (rtdbUrl.length() == 0 || orgId.length() == 0 || WiFi.status() != WL_CONNECTED) return;
  HTTPClient http;
  String url = rtdbUrl + "/orgs/" + orgId + "/rates.json";
  if (firebaseToken.length() > 0) url += "?auth=" + firebaseToken;
  http.begin(url);
  int code = http.GET();
  if (code == 200) {
    String body = http.getString();
    StaticJsonDocument<2048> doc;
    if (!deserializeJson(doc, body) && doc.containsKey("rates")) {
      prefs.putString("last_rates", body);
      renderRatesJson(doc["rates"]);
    }
  }
  http.end();
}

void sendAck(bool ok, const String& cmdId, const char* status, const char* msg) {
  StaticJsonDocument<256> doc;
  doc["success"] = ok;
  doc["command_id"] = cmdId;
  doc["status"] = status;
  doc["configuration_version"] = configVersion;
  doc["message"] = msg;
  String out; serializeJson(doc, out);
  server.send(ok ? 200 : 400, "application/json", out);
}

void handleStatus() {
  if (!isAuthorized()) { server.send(401, "application/json", "{\"error\":\"unauthorized\"}"); return; }
  StaticJsonDocument<384> doc;
  doc["device_uid"] = WiFi.macAddress();
  doc["online"] = true;
  doc["mode"] = operatingMode;
  doc["wifi_rssi"] = WiFi.RSSI();
  doc["uptime_seconds"] = millis() / 1000;
  doc["free_heap_bytes"] = ESP.getFreeHeap();
  doc["brightness"] = globalBrightness;
  doc["power_on"] = displayPowerOn;
  doc["configuration_version"] = configVersion;
  String out; serializeJson(doc, out);
  server.send(200, "application/json", out);
}

void handleRatesPut() {
  if (!isAuthorized()) { server.send(401, "application/json", "{\"error\":\"unauthorized\"}"); return; }
  StaticJsonDocument<2048> doc;
  if (deserializeJson(doc, server.arg("plain"))) {
    sendAck(false, "", "invalid_json", "Malformed payload");
    return;
  }
  String cmdId = doc["command_id"] | "";
  if (cmdId.length() > 0 && cmdId == lastCommandId) {
    sendAck(true, cmdId, "duplicate_ignored", "Command already applied");
    return;
  }
  lastCommandId = cmdId;
  operatingMode = doc["mode"] | operatingMode;
  prefs.putString("last_rates", server.arg("plain"));
  prefs.putString("mode", operatingMode);
  renderRatesJson(doc["rates"]);
  sendAck(true, cmdId, "applied", "Rates updated and persisted to NVS");
}

void handleBrightnessPut() {
  if (!isAuthorized()) { server.send(401, "application/json", "{\"error\":\"unauthorized\"}"); return; }
  StaticJsonDocument<256> doc;
  deserializeJson(doc, server.arg("plain"));
  globalBrightness = constrain((int)(doc["brightness"] | globalBrightness), 0, 15);
  display.setIntensity(globalBrightness);
  prefs.putInt("brightness", globalBrightness);
  sendAck(true, doc["command_id"] | "", "applied", "Brightness updated");
}

void setup() {
  Serial.begin(115200);
  prefs.begin("fx_board", false);
  deviceToken = prefs.getString("token", "");
  rtdbUrl = prefs.getString("rtdb_url", "");
  orgId = prefs.getString("org_id", "");
  firebaseToken = prefs.getString("fb_token", "");
  globalBrightness = prefs.getInt("brightness", 6);
  operatingMode = prefs.getString("mode", "automatic");

  display.begin(6);
  display.setIntensity(globalBrightness);
  applyZoneOrientations();

  server.on("/api/v1/status", HTTP_GET, handleStatus);
  server.on("/api/v1/rates", HTTP_PUT, handleRatesPut);
  server.on("/api/v1/display/brightness", HTTP_PUT, handleBrightnessPut);
  const char* headerkeys[] = {"Authorization", "X-Command-Id"};
  server.collectHeaders(headerkeys, 2);
  server.begin();
}

void loop() {
  server.handleClient();
  if (displayPowerOn) display.displayAnimate();
  if (millis() - lastRtdbPollMs > 30000UL) {
    lastRtdbPollMs = millis();
    pollFirebaseRtdb();
  }
}
