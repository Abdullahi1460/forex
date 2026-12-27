# FX Display Board — Web App (Vercel)

Standalone React + TypeScript + Vite + Tailwind CSS web console for the **Digital Foreign Exchange Display Board** (*Saudat Bello Adamu — Department of Banking and Finance, Hussaini Adamu Federal Polytechnic, Kazaure, Jigawa State, 2026*).

It lives inside the `/web` folder so the native Android app in the repository root remains untouched.

## Local Development

```bash
cd web
cp .env.example .env
# Fill in VITE_FIREBASE_RTDB_URL and VITE_FIREBASE_WEB_API_KEY
npm install
npm run dev
```

## Deploy to Vercel from GitHub

1. Push this repository to GitHub (use the **GitHub** button in AI Studio).
2. Sign in to [Vercel](https://vercel.com) and click **Add New → Project**.
3. Import your GitHub repository.
4. Set **Root Directory** to `web`.
5. Vercel will automatically detect **Vite** (`npm run build`, output `dist`, SPA rewrites via `vercel.json`).
6. Under **Environment Variables**, add:
   - `VITE_FIREBASE_RTDB_URL` — e.g. `https://your-project-default-rtdb.firebaseio.com`
   - `VITE_FIREBASE_WEB_API_KEY` — Firebase Web API Key (*Project Settings → General*)
   - `VITE_DEFAULT_ORG_ID` — e.g. `hafedpoly-fx-board`
7. Click **Deploy**.

## Firebase Setup

- Enable **Realtime Database** and **Email/Password Authentication** in Firebase Console.
- Paste `../docs/firebase_rtdb_rules.json` into **Realtime Database → Rules**.
- Never commit `.env` or add Firebase Admin SDK private keys to Vercel client env variables (`VITE_*`).
