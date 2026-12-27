import {
  SUPPORTED_CURRENCIES,
  type AppSettings,
  type AuditEntry,
  type AuthSession,
  type CurrencyConfig,
  type DeviceRecord,
  type ExchangeRateRecord,
} from '../types';
import { DEFAULT_ORG_ID } from './firebaseRtdb';

const KEYS = {
  session: 'fxdb_session_v1',
  settings: 'fxdb_settings_v1',
  currencies: 'fxdb_currencies_v1',
  ratesLive: 'fxdb_rates_live_v1',
  ratesSim: 'fxdb_rates_sim_v1',
  devicesLive: 'fxdb_devices_live_v1',
  devicesSim: 'fxdb_devices_sim_v1',
  audit: 'fxdb_audit_v1',
};

export const DEFAULT_SETTINGS: AppSettings = {
  orgName: 'FX Display Board — Kazaure',
  baseCurrency: 'NGN',
  operatingMode: 'manual',
  globalMarginType: 'fixed',
  globalBuyMargin: 0,
  globalSellMargin: 10,
  roundingDecimals: 2,
  themeMode: 'system',
  use24hClock: true,
};

function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function writeJson<T>(key: string, value: T): void {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Ignore storage quota errors in restricted browsing contexts
  }
}

export const storage = {
  loadSession: () => readJson<AuthSession | null>(KEYS.session, null),
  saveSession: (s: AuthSession | null) => {
    if (s) writeJson(KEYS.session, s);
    else localStorage.removeItem(KEYS.session);
  },

  loadSettings: () => ({ ...DEFAULT_SETTINGS, ...readJson<Partial<AppSettings>>(KEYS.settings, {}) }),
  saveSettings: (s: AppSettings) => writeJson(KEYS.settings, s),

  loadCurrencies: () => readJson<CurrencyConfig[]>(KEYS.currencies, SUPPORTED_CURRENCIES),
  saveCurrencies: (c: CurrencyConfig[]) => writeJson(KEYS.currencies, c),

  loadRates: (isSimulator: boolean) =>
    readJson<ExchangeRateRecord[]>(isSimulator ? KEYS.ratesSim : KEYS.ratesLive, []),
  saveRates: (isSimulator: boolean, r: ExchangeRateRecord[]) =>
    writeJson(isSimulator ? KEYS.ratesSim : KEYS.ratesLive, r),

  loadDevices: (isSimulator: boolean) =>
    readJson<DeviceRecord[]>(isSimulator ? KEYS.devicesSim : KEYS.devicesLive, []),
  saveDevices: (isSimulator: boolean, d: DeviceRecord[]) =>
    writeJson(isSimulator ? KEYS.devicesSim : KEYS.devicesLive, d),

  loadAudit: () => readJson<AuditEntry[]>(KEYS.audit, []),
  saveAudit: (a: AuditEntry[]) => writeJson(KEYS.audit, a.slice(0, 500)),

  defaultOrgId: DEFAULT_ORG_ID,
};
