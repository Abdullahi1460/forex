# Firebase Realtime Database (RTDB) Structure

Project: **Digital Foreign Exchange Display Board**  
Author: **Saudat Bello Adamu** — *Department of Banking and Finance, Hussaini Adamu Federal Polytechnic, Kazaure (2026)*

## Required AI Studio Secrets
Set these in the **Secrets** panel (never hardcode keys in source code):
- `FIREBASE_RTDB_URL` — e.g. `https://<project-id>-default-rtdb.firebaseio.com`
- `FIREBASE_WEB_API_KEY` — Public Web API Key from *Firebase Console → Project Settings*

## JSON Tree Schema

```json
{
  "orgs": {
    "<orgId>": {
      "info": {
        "name": "Your Institution Name",
        "base_currency": "NGN",
        "timezone": "Africa/Lagos",
        "operating_mode": "automatic"
      },
      "members": {
        "<uid>": {
          "full_name": "Operator Name",
          "role": "org_owner"
        }
      },
      "rates": {
        "base_currency": "NGN",
        "mode": "manual",
        "updated_at": 1766700000000,
        "rates": {
          "USD": { "buy": 1375.0, "sell": 1385.0 },
          "GBP": { "buy": 1830.0, "sell": 1870.0 },
          "EUR": { "buy": 1585.0, "sell": 1630.0 },
          "CAD": { "buy": 996.0,  "sell": 1004.0 },
          "JPY": { "buy": 8.63,   "sell": 8.63 },
          "SAR": { "buy": 366.0,  "sell": 366.5 },
          "CHF": { "buy": 1757.0, "sell": 1799.0 },
          "CNY": { "buy": 190.0,  "sell": 195.0 },
          "ZAR": { "buy": 42.0,   "sell": 44.0 },
          "GHS": { "buy": 65.0,   "sell": 68.0 }
        }
      },
      "devices": {
        "<deviceId>": {
          "status": {
            "online": true,
            "wifi_rssi": -58,
            "uptime_seconds": 3600,
            "firmware_version": "1.0.0",
            "last_heartbeat": 1766700000000
          },
          "config": {
            "brightness": 6,
            "power_on": true,
            "data_pin": 23,
            "clk_pin": 18,
            "cs_pin": 5,
            "total_modules": 24,
            "zones": {
              "0": { "currency": "USD", "rate_type": "buy",  "start": 0,  "end": 3,  "rotation": 0 },
              "1": { "currency": "USD", "rate_type": "sell", "start": 4,  "end": 7,  "rotation": 0 },
              "2": { "currency": "GBP", "rate_type": "buy",  "start": 8,  "end": 11, "rotation": 180 },
              "3": { "currency": "GBP", "rate_type": "sell", "start": 12, "end": 15, "rotation": 180 },
              "4": { "currency": "EUR", "rate_type": "buy",  "start": 16, "end": 19, "rotation": 0 },
              "5": { "currency": "EUR", "rate_type": "sell", "start": 20, "end": 23, "rotation": 0 }
            }
          },
          "commands": {
            "<commandId>": {
              "type": "SYNC_RATES",
              "status": "queued",
              "created_at": 1766700000000
            }
          }
        }
      }
    }
  }
}
```

## Security Rules
Paste `docs/firebase_rtdb_rules.json` into *Firebase Console → Realtime Database → Rules*.
- Only authenticated organization members can read/write their own org.
- Audit logs are append-only (`!data.exists()`).
- ESP32 devices should authenticate via Firebase Auth (email/password IoT account or custom token containing `device_id`), never unauthenticated open rules.
