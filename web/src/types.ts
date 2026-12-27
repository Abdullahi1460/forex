export type OperatingMode = 'automatic' | 'hybrid' | 'manual';
export type AdjustmentType = 'fixed' | 'percent';
export type UserRole = 'org_owner' | 'admin' | 'operator' | 'viewer';
export type ThemeMode = 'system' | 'light' | 'dark';
export type TabId = 'dashboard' | 'rates' | 'devices' | 'activity' | 'settings';

export interface AuthSession {
  uid: string;
  email: string;
  fullName: string;
  role: UserRole;
  orgId: string;
  idToken: string | null;
  isSandbox: boolean;
}

export interface CurrencyConfig {
  code: string;
  label: string;
  country: string;
  flag: string;
  enabled: boolean;
  sortOrder: number;
  buyMarginType: AdjustmentType;
  buyMarginValue: number;
  sellMarginType: AdjustmentType;
  sellMarginValue: number;
}

export interface ExchangeRateRecord {
  currencyCode: string;
  baseCurrency: string;
  buyRate: number;
  sellRate: number;
  referenceBuy?: number;
  referenceSell?: number;
  previousBuy?: number;
  previousSell?: number;
  mode: OperatingMode;
  sourceName: string;
  sourceTimestampText?: string;
  updatedAtMs: number;
  syncedAtMs?: number;
  isManual: boolean;
  isSimulator: boolean;
}

export interface DisplayZone {
  id: string;
  zoneIndex: number;
  currencyCode: string;
  rateType: 'buy' | 'sell';
  startModule: number;
  endModule: number;
  rotation: 0 | 180;
  flipHorizontal: boolean;
  flipVertical: boolean;
  enabled: boolean;
}

export interface DeviceRecord {
  id: string;
  deviceUid: string;
  name: string;
  localIp: string;
  groupName: string;
  locationLabel: string;
  totalModules: number;
  dataPin: number;
  clkPin: number;
  csPin: number;
  brightness: number; // 0..15
  powerOn: boolean;
  use24hClock: boolean;
  timezone: string;
  firmwareVersion: string;
  status: 'online' | 'offline';
  wifiRssi?: number;
  lastHeartbeatMs?: number;
  lastSyncMs?: number;
  isSimulator: boolean;
  zones: DisplayZone[];
}

export interface AuditEntry {
  id: string;
  timestampMs: number;
  userName: string;
  eventType: string;
  currencyCode?: string;
  deviceName?: string;
  previousValue?: string;
  newValue?: string;
  result: 'success' | 'failure' | 'pending';
  note?: string;
}

export interface AppSettings {
  orgName: string;
  baseCurrency: string;
  operatingMode: OperatingMode;
  globalMarginType: AdjustmentType;
  globalBuyMargin: number;
  globalSellMargin: number;
  roundingDecimals: number;
  themeMode: ThemeMode;
  use24hClock: boolean;
}

export const SUPPORTED_CURRENCIES: CurrencyConfig[] = [
  { code: 'USD', label: 'US Dollar', country: 'USA', flag: '🇺🇸', enabled: true, sortOrder: 0, buyMarginType: 'fixed', buyMarginValue: 0, sellMarginType: 'fixed', sellMarginValue: 0 },
  { code: 'GBP', label: 'British Pound', country: 'UK', flag: '🇬🇧', enabled: true, sortOrder: 1, buyMarginType: 'fixed', buyMarginValue: 0, sellMarginType: 'fixed', sellMarginValue: 0 },
  { code: 'EUR', label: 'Euro', country: 'EURO', flag: '🇪🇺', enabled: true, sortOrder: 2, buyMarginType: 'fixed', buyMarginValue: 0, sellMarginType: 'fixed', sellMarginValue: 0 },
  { code: 'CAD', label: 'Canadian Dollar', country: 'CANADA', flag: '🇨🇦', enabled: true, sortOrder: 3, buyMarginType: 'fixed', buyMarginValue: 0, sellMarginType: 'fixed', sellMarginValue: 0 },
  { code: 'JPY', label: 'Japanese Yen', country: 'JAPAN', flag: '🇯🇵', enabled: true, sortOrder: 4, buyMarginType: 'fixed', buyMarginValue: 0, sellMarginType: 'fixed', sellMarginValue: 0 },
  { code: 'SAR', label: 'Saudi Riyal', country: 'SAUDI', flag: '🇸🇦', enabled: true, sortOrder: 5, buyMarginType: 'fixed', buyMarginValue: 0, sellMarginType: 'fixed', sellMarginValue: 0 },
  { code: 'CHF', label: 'Swiss Franc', country: 'SWISS', flag: '🇨🇭', enabled: true, sortOrder: 6, buyMarginType: 'fixed', buyMarginValue: 0, sellMarginType: 'fixed', sellMarginValue: 0 },
  { code: 'CNY', label: 'Chinese Yuan', country: 'CHINA', flag: '🇨🇳', enabled: true, sortOrder: 7, buyMarginType: 'fixed', buyMarginValue: 0, sellMarginType: 'fixed', sellMarginValue: 0 },
  { code: 'ZAR', label: 'South African Rand', country: 'S. AFRICA', flag: '🇿🇦', enabled: true, sortOrder: 8, buyMarginType: 'fixed', buyMarginValue: 0, sellMarginType: 'fixed', sellMarginValue: 0 },
  { code: 'GHS', label: 'Ghanaian Cedi', country: 'GHANA', flag: '🇬🇭', enabled: true, sortOrder: 9, buyMarginType: 'fixed', buyMarginValue: 0, sellMarginType: 'fixed', sellMarginValue: 0 },
];

export const HARDWARE_SPECS = {
  projectTitle: 'Digital Foreign Exchange Display Board',
  author: 'Saudat Bello Adamu',
  department: 'Department of Banking and Finance',
  institution: 'Hussaini Adamu Federal Polytechnic, Kazaure',
  state: 'Jigawa State',
  year: '2026',
  dimensions: '600 mm (W) × 900 mm (H) × 50 mm (D)',
  mcu: 'ESP32 / Arduino',
  display: 'MAX7219 FC-16 LED Dot-Matrix Panels',
  connectivity: 'Wi-Fi / GSM Module',
  power: '12V DC PSU → 5V Regulator + 12V Backup Battery',
  infoNotices: [
    'OTHER CURRENCY RATES AVAILABLE ON REQUEST.',
    'RATES ARE SUBJECT TO CHANGE WITHOUT NOTICE.',
    'COINS ARE NOT ACCEPTED.',
  ],
};
