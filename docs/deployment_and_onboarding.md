# Digital Foreign Exchange Display Board — Deployment & Onboarding Guide

**Author:** Saudat Bello Adamu  
**Institution:** Hussaini Adamu Federal Polytechnic, Kazaure — Jigawa State  
**Department:** Department of Banking and Finance (2026)

## 1. Firebase Realtime Database (RTDB) Setup
1. Open the [Firebase Console](https://console.firebase.google.com/) and create or open your project.
2. Under **Build → Realtime Database**, create your database and copy its **RTDB URL** (e.g. `https://<project-id>-default-rtdb.firebaseio.com`).
3. Under **Build → Authentication**, enable **Email/Password** sign-in.
4. Under **Project Settings → General**, copy the **Web API Key**.
5. In AI Studio, open the **Secrets** panel and set:
   - `FIREBASE_RTDB_URL`
   - `FIREBASE_WEB_API_KEY`
6. In **Realtime Database → Rules**, paste the contents of `docs/firebase_rtdb_rules.json` and publish.

> Never store Firebase Admin SDK private keys or legacy database secrets inside the Android APK or public firmware.

## 2. Prototype Hardware Notes
- Dimensions: `600 mm (W) × 900 mm (H) × 50 mm (D)`
- Power: `12V DC PSU → 5V Regulator + 12V Backup Battery`
- MCU & Panels: ESP32 + MAX7219 FC-16 modules (`DATA=23`, `CLK=18`, `CS=5`).
- Zones 2 & 3 (GBP BUY/SELL) are rotated 180° (`PA_FLIP_UD` + `PA_FLIP_LR`).

## 3. Data Sources
- Default Automatic feed: `https://raw.githubusercontent.com/bukunmialuko/cbn-rates/main/data/latest.json`.
- **Important:** This is a third-party community JSON feed and is **not** an official direct Central Bank of Nigeria API.
