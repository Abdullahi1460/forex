import type { DeviceRecord, ExchangeRateRecord, OperatingMode } from '../types';

const RTDB_URL = (import.meta.env.VITE_FIREBASE_RTDB_URL as string | undefined)?.trim().replace(/\/+$/, '') ?? '';
const WEB_API_KEY = (import.meta.env.VITE_FIREBASE_WEB_API_KEY as string | undefined)?.trim() ?? '';
export const DEFAULT_ORG_ID = (import.meta.env.VITE_DEFAULT_ORG_ID as string | undefined)?.trim() || 'hafedpoly-fx-board';

export const isFirebaseRtdbConfigured =
  RTDB_URL.startsWith('https://') && !RTDB_URL.includes('UNCONFIGURED');

export const isFirebaseAuthConfigured =
  WEB_API_KEY.length > 10 && !WEB_API_KEY.includes('UNCONFIGURED');

export interface FirebaseAuthResult {
  uid: string;
  email: string;
  idToken: string;
  displayName?: string;
}

export async function firebaseSignIn(email: string, password: string): Promise<FirebaseAuthResult> {
  if (!isFirebaseAuthConfigured) {
    throw new Error('Firebase Web API Key is not configured yet. Add VITE_FIREBASE_WEB_API_KEY in Vercel / .env.');
  }
  const res = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=${encodeURIComponent(WEB_API_KEY)}`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, password, returnSecureToken: true }),
    }
  );
  const data = await res.json();
  if (!res.ok) {
    throw new Error(data?.error?.message || 'Firebase sign-in failed.');
  }
  return {
    uid: data.localId,
    email: data.email,
    idToken: data.idToken,
    displayName: data.displayName || undefined,
  };
}

export async function firebaseSignUp(
  email: string,
  password: string,
  fullName: string
): Promise<FirebaseAuthResult> {
  if (!isFirebaseAuthConfigured) {
    throw new Error('Firebase Web API Key is not configured yet. Add VITE_FIREBASE_WEB_API_KEY in Vercel / .env.');
  }
  const res = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${encodeURIComponent(WEB_API_KEY)}`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, password, displayName: fullName, returnSecureToken: true }),
    }
  );
  const data = await res.json();
  if (!res.ok) {
    throw new Error(data?.error?.message || 'Firebase registration failed.');
  }
  return {
    uid: data.localId,
    email: data.email,
    idToken: data.idToken,
    displayName: fullName,
  };
}

export async function firebaseResetPassword(email: string): Promise<void> {
  if (!isFirebaseAuthConfigured) {
    throw new Error('Firebase Web API Key is not configured yet.');
  }
  const res = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:sendOobCode?key=${encodeURIComponent(WEB_API_KEY)}`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ requestType: 'PASSWORD_RESET', email }),
    }
  );
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data?.error?.message || 'Password reset request failed.');
  }
}

function buildRtdbEndpoint(path: string, idToken: string | null): string {
  const cleanPath = path.replace(/^\/+/, '');
  const auth = idToken ? `?auth=${encodeURIComponent(idToken)}` : '';
  return `${RTDB_URL}/${cleanPath}.json${auth}`;
}

export async function rtdbPutRates(
  orgId: string,
  baseCurrency: string,
  mode: OperatingMode,
  rates: ExchangeRateRecord[],
  idToken: string | null
): Promise<void> {
  if (!isFirebaseRtdbConfigured) {
    throw new Error('Firebase RTDB URL is not configured.');
  }
  const map: Record<string, { buy: number; sell: number }> = {};
  for (const r of rates) {
    map[r.currencyCode] = { buy: r.buyRate, sell: r.sellRate };
  }
  const payload = {
    base_currency: baseCurrency,
    mode,
    updated_at: Date.now(),
    rates: map,
  };
  const res = await fetch(buildRtdbEndpoint(`orgs/${orgId}/rates`, idToken), {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  if (!res.ok) {
    const msg = await res.text();
    throw new Error(`RTDB rates write failed (${res.status}): ${msg}`);
  }
}

export async function rtdbPushDeviceCommand(
  orgId: string,
  deviceId: string,
  commandId: string,
  type: string,
  payload: Record<string, unknown>,
  idToken: string | null
): Promise<void> {
  if (!isFirebaseRtdbConfigured) return;
  const res = await fetch(
    buildRtdbEndpoint(`orgs/${orgId}/devices/${deviceId}/commands/${commandId}`, idToken),
    {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        type,
        status: 'queued',
        created_at: Date.now(),
        payload,
      }),
    }
  );
  if (!res.ok) {
    const msg = await res.text();
    throw new Error(`RTDB command push failed (${res.status}): ${msg}`);
  }
}

export async function rtdbPutDeviceConfig(
  orgId: string,
  device: DeviceRecord,
  idToken: string | null
): Promise<void> {
  if (!isFirebaseRtdbConfigured) return;
  const zonesMap: Record<string, unknown> = {};
  device.zones.forEach((z, idx) => {
    zonesMap[String(idx)] = {
      currency: z.currencyCode,
      rate_type: z.rateType,
      start: z.startModule,
      end: z.endModule,
      rotation: z.rotation,
      enabled: z.enabled,
    };
  });
  const res = await fetch(buildRtdbEndpoint(`orgs/${orgId}/devices/${device.id}/config`, idToken), {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      brightness: device.brightness,
      power_on: device.powerOn,
      data_pin: device.dataPin,
      clk_pin: device.clkPin,
      cs_pin: device.csPin,
      total_modules: device.totalModules,
      zones: zonesMap,
    }),
  });
  if (!res.ok) {
    const msg = await res.text();
    throw new Error(`RTDB config write failed (${res.status}): ${msg}`);
  }
}
