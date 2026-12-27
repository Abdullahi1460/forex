/**
 * Fetches reference exchange rates from the UNOFFICIAL community GitHub JSON feed.
 * Clearly disclosed in the UI as an unofficial mirror — NOT a direct CBN/government API.
 */
export const UNOFFICIAL_CBN_FEED_URL =
  'https://raw.githubusercontent.com/bukunmialuko/cbn-rates/main/data/latest.json';

export interface FeedQuote {
  currencyCode: string;
  buyRate: number;
  sellRate: number;
}

export interface FeedResult {
  quotes: FeedQuote[];
  sourceLabel: string;
  timestampText?: string;
}

const CODE_MAP: Record<string, string> = {
  USD: 'USD',
  'US DOLLAR': 'USD',
  GBP: 'GBP',
  'POUNDS STERLING': 'GBP',
  'BRITISH POUND': 'GBP',
  EUR: 'EUR',
  EURO: 'EUR',
  CAD: 'CAD',
  JPY: 'JPY',
  YEN: 'JPY',
  SAR: 'SAR',
  RIYAL: 'SAR',
  CHF: 'CHF',
  'SWISS FRANC': 'CHF',
  CNY: 'CNY',
  YUAN: 'CNY',
  RMB: 'CNY',
  ZAR: 'ZAR',
  GHS: 'GHS',
  CEDI: 'GHS',
};

function parseNum(v: unknown): number | null {
  if (typeof v === 'number' && Number.isFinite(v) && v > 0) return v;
  if (typeof v === 'string') {
    const cleaned = Number(v.replace(/,/g, '').trim());
    if (Number.isFinite(cleaned) && cleaned > 0) return cleaned;
  }
  return null;
}

export async function fetchUnofficialCbnFeed(url = UNOFFICIAL_CBN_FEED_URL): Promise<FeedResult> {
  const res = await fetch(url, { cache: 'no-store' });
  if (!res.ok) {
    throw new Error(`Feed returned HTTP ${res.status}. Retain last valid rates or enter manually.`);
  }
  const data: unknown = await res.json();
  const quotes: FeedQuote[] = [];
  let timestampText: string | undefined;

  if (data && typeof data === 'object') {
    const obj = data as Record<string, unknown>;
    if (typeof obj.date === 'string') timestampText = obj.date;
    else if (typeof obj.updated_at === 'string') timestampText = obj.updated_at;
    else if (typeof obj.timestamp === 'string') timestampText = obj.timestamp;

    const listCandidate =
      (Array.isArray(obj.rates) && obj.rates) ||
      (Array.isArray(obj.data) && obj.data) ||
      (Array.isArray(data) && data) ||
      null;

    if (listCandidate) {
      for (const item of listCandidate) {
        if (!item || typeof item !== 'object') continue;
        const r = item as Record<string, unknown>;
        const rawCode = String(r.currency ?? r.code ?? r.symbol ?? '').toUpperCase().trim();
        const code = CODE_MAP[rawCode] ?? (Object.values(CODE_MAP).includes(rawCode) ? rawCode : '');
        if (!code) continue;
        const buy = parseNum(r.buying ?? r.buy ?? r.buying_rate ?? r.rate ?? r.central);
        const sell = parseNum(r.selling ?? r.sell ?? r.selling_rate ?? r.rate ?? r.central) ?? buy;
        if (buy && sell) {
          quotes.push({ currencyCode: code, buyRate: buy, sellRate: Math.max(buy, sell) });
        }
      }
    } else if (obj.rates && typeof obj.rates === 'object' && !Array.isArray(obj.rates)) {
      for (const [k, v] of Object.entries(obj.rates as Record<string, unknown>)) {
        const code = CODE_MAP[k.toUpperCase()] ?? k.toUpperCase();
        if (!Object.values(CODE_MAP).includes(code)) continue;
        if (v && typeof v === 'object') {
          const inner = v as Record<string, unknown>;
          const buy = parseNum(inner.buy ?? inner.buying ?? inner.central);
          const sell = parseNum(inner.sell ?? inner.selling ?? inner.central) ?? buy;
          if (buy && sell) quotes.push({ currencyCode: code, buyRate: buy, sellRate: Math.max(buy, sell) });
        } else {
          const val = parseNum(v);
          if (val) quotes.push({ currencyCode: code, buyRate: val, sellRate: val });
        }
      }
    }
  }

  if (quotes.length === 0) {
    throw new Error('Could not parse any supported currency pairs from the unofficial feed.');
  }
  return {
    quotes,
    sourceLabel: 'Unofficial CBN JSON Mirror (GitHub)',
    timestampText,
  };
}
