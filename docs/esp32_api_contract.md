# Digital Foreign Exchange Display Board — ESP32 Communication API Contract (v1)

Author: **Saudat Bello Adamu**  
Institution: **Hussaini Adamu Federal Polytechnic, Kazaure — Jigawa State (2026)**  
Department: **Department of Banking and Finance**

All protected endpoints require a unique per-device pairing token sent as:
```http
Authorization: Bearer <device-pairing-token>
X-Command-Id: <uuid-idempotency-key>
```
Never authenticate solely by MAC address. Never expose Wi-Fi passwords in `GET` responses.

## Local REST Endpoints (`/api/v1/...`)

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| GET | `/api/v1/status` | Required | Connection state, RSSI, uptime, free heap, current mode, active zones |
| GET | `/api/v1/info` | Required | Device UID, model, serial, hardware revision, firmware version, MAC |
| GET | `/api/v1/capabilities` | Required | OTA, RTC, light sensor, battery monitor, zone brightness, BLE support |
| GET | `/api/v1/rates` | Required | Currently displayed rates & last sync timestamp |
| PUT | `/api/v1/rates` | Required | Push updated buy/sell rates with `command_id` replay protection |
| GET | `/api/v1/config` | Required | Hardware pins, modules, brightness, zones, NTP/timezone |
| PUT | `/api/v1/config` | Required | Persist full configuration to NVS with overlap validation |
| PUT | `/api/v1/display/brightness` | Required | Adjust global or per-zone brightness (`0..15`) |
| PUT | `/api/v1/display/orientation` | Required | Update MD_Parola orientation (`rotation: 0|180`, `flip_horizontal`, `flip_vertical`) |
| PUT | `/api/v1/display/power` | Required | Toggle display on/off |
| POST | `/api/v1/display/test` | Required | Run all-LED, single-zone, or numeric pattern test |
| POST | `/api/v1/sync/rates` | Required | Trigger immediate remote feed fetch (when in Automatic/Hybrid mode) |
| POST | `/api/v1/sync/time` | Required | Sync NTP or RTC clock |
| POST | `/api/v1/restart` | Required | Graceful ESP32 reboot |
| POST | `/api/v1/wifi/configure` | Pairing | Configure SSID/password in AP provisioning mode (write-only) |
| POST | `/api/v1/ota` | Admin | Start signed OTA firmware update with SHA-256 verification |

## Cloud Sync via Firebase RTDB
When `FIREBASE_RTDB_URL` is configured, rates and device commands are also mirrored to:
- `GET/PUT https://<project>-default-rtdb.firebaseio.com/orgs/<orgId>/rates.json?auth=<idToken>`
- `PUT     https://<project>-default-rtdb.firebaseio.com/orgs/<orgId>/devices/<deviceId>/status.json?auth=<idToken>`

## Hardware Defaults
- **Board enclosure:** `600 mm (W) × 900 mm (H) × 50 mm (D)`
- **Power:** `12V DC PSU → 5V Regulator + 12V Backup Battery`
- **Total MAX7219 FC-16 modules:** 24 prototype (expandable to 10+ currency rows: USD, GBP, EUR, CAD, JPY, SAR, CHF, CNY, ZAR, GHS + Date/Time)
- **ESP32 GPIOs:** `DATA = 23`, `CLK = 18`, `CS = 5`
- **Orientation:** Zones `2` (GBP BUY) and `3` (GBP SELL) rotated 180° (`PA_FLIP_UD` + `PA_FLIP_LR`, applied once).
