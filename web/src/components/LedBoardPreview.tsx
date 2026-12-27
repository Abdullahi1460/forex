import { useEffect, useState } from 'react';
import { RotateCw, Power, Sun } from 'lucide-react';
import {
  HARDWARE_SPECS,
  type CurrencyConfig,
  type DeviceRecord,
  type ExchangeRateRecord,
} from '../types';
import { formatLedNumber } from '../lib/calculator';

interface LedBoardPreviewProps {
  currencies: CurrencyConfig[];
  rates: ExchangeRateRecord[];
  device: DeviceRecord | null;
  use24hClock: boolean;
  isSimulator: boolean;
  compact?: boolean;
}

export function LedBoardPreview({
  currencies,
  rates,
  device,
  use24hClock,
  isSimulator,
  compact = false,
}: LedBoardPreviewProps) {
  const [now, setNow] = useState(() => new Date());

  useEffect(() => {
    const id = window.setInterval(() => setNow(new Date()), 1000);
    return () => window.clearInterval(id);
  }, []);

  const powerOn = device?.powerOn ?? true;
  const brightness = device?.brightness ?? 10;
  // Map brightness 0..15 to subtle CSS opacity 0.35..1.0 when powered on
  const ledOpacity = powerOn ? 0.38 + (brightness / 15) * 0.62 : 0.14;

  const dateText = now
    .toLocaleDateString('en-GB', {
      day: '2-digit',
      month: 'short',
      year: 'numeric',
    })
    .toUpperCase();

  const timeText = now.toLocaleTimeString('en-GB', {
    hour: '2-digit',
    minute: '2-digit',
    second: compact ? undefined : '2-digit',
    hour12: !use24hClock,
  });

  const rateByCode = new Map(rates.map((r) => [r.currencyCode, r]));
  const visibleCurrencies = currencies
    .filter((c) => c.enabled)
    .sort((a, b) => a.sortOrder - b.sortOrder)
    .slice(0, compact ? 6 : 10);

  const rotatedCodes = new Set(
    (device?.zones ?? []).filter((z) => z.enabled && z.rotation === 180).map((z) => z.currencyCode)
  );

  return (
    <div className="rounded-2xl border border-[#12357F] bg-[#070B12] p-3 shadow-2xl shadow-brand-navy-950/50 sm:p-4">
      {/* Header panel matching PDF Fig. 3 CAD diagram */}
      <div className="mb-3 rounded-xl border border-[#12357F]/80 bg-gradient-to-r from-[#002168] via-[#043284] to-[#002168] px-3 py-2.5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <span className="inline-block h-2.5 w-2.5 rounded-full bg-[#00CCFE] shadow-[0_0_8px_#00CCFE]" />
            <span className="font-display text-sm font-bold tracking-wider text-white sm:text-base">
              FOREIGN EXCHANGE
            </span>
          </div>
          <div className="flex items-center gap-2">
            {isSimulator && (
              <span className="rounded-md border border-amber-400/40 bg-amber-500/20 px-2 py-0.5 text-[10px] font-semibold tracking-wider text-amber-300 uppercase">
                Simulator
              </span>
            )}
            <span className="font-display text-xs font-semibold tracking-wider text-[#00CCFE] sm:text-sm">
              NAIRA RATES
            </span>
          </div>
        </div>
      </div>

      {/* Date & Time LED strip */}
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-800 bg-[#0B1220] px-3 py-2">
        <div className="flex items-center gap-2 text-xs">
          <span className="font-semibold tracking-widest text-slate-400">DATE:</span>
          <span
            className="font-mono-nums font-bold tracking-wider text-[#FF9500] led-glow-amber"
            style={{ opacity: ledOpacity }}
          >
            {powerOn ? dateText : '-- --- ----'}
          </span>
        </div>
        <div className="flex items-center gap-2 text-xs">
          <span className="font-semibold tracking-widest text-slate-400">TIME:</span>
          <span
            className="font-mono-nums font-bold tracking-wider text-[#FF3B30] led-glow-red"
            style={{ opacity: ledOpacity }}
          >
            {powerOn ? timeText : '--:--'}
          </span>
        </div>
      </div>

      {/* Column headers */}
      <div className="mb-1.5 grid grid-cols-[1.15fr_1fr_1fr] gap-2 px-2 text-[10px] font-semibold tracking-widest text-slate-400 uppercase sm:text-[11px]">
        <span>Currency</span>
        <span className="text-right">Buy NGN</span>
        <span className="text-right">Sell NGN</span>
      </div>

      {/* LED Currency Rows */}
      <div className="led-matrix-bg space-y-1.5 rounded-xl border border-slate-800/80 p-2">
        {visibleCurrencies.length === 0 ? (
          <div className="py-6 text-center text-xs text-slate-500">
            No currencies enabled. Enable pairs in the Rates tab.
          </div>
        ) : (
          visibleCurrencies.map((c) => {
            const r = rateByCode.get(c.code);
            const isRotated = rotatedCodes.has(c.code);
            return (
              <div
                key={c.code}
                className="grid grid-cols-[1.15fr_1fr_1fr] items-center gap-2 rounded-lg border border-slate-800/70 bg-[#0C1322] px-2.5 py-1.5"
              >
                <div className="flex items-center gap-2 min-w-0">
                  <span className="text-base leading-none" aria-hidden="true">
                    {c.flag}
                  </span>
                  <div className="min-w-0">
                    <div className="flex items-center gap-1">
                      <span className="font-display text-xs font-bold tracking-wide text-slate-100 sm:text-sm">
                        {c.code}
                      </span>
                      {isRotated && (
                        <span
                          title="Zone rotated 180° for inverted hardware mounting"
                          className="inline-flex items-center gap-0.5 rounded bg-[#00CCFE]/15 px-1 py-0.2 text-[9px] font-semibold text-[#00CCFE]"
                        >
                          <RotateCw className="h-2.5 w-2.5" />
                          180°
                        </span>
                      )}
                    </div>
                    {!compact && (
                      <div className="truncate text-[10px] text-slate-500">{c.country}</div>
                    )}
                  </div>
                </div>

                {/* BUY LED Box */}
                <div className="rounded-md border border-[#18202C] bg-[#06090F] px-2 py-1 text-right">
                  <span
                    className="font-mono-nums text-sm font-bold tracking-wider text-[#FF9500] led-glow-amber sm:text-base"
                    style={{ opacity: ledOpacity }}
                  >
                    {powerOn && r ? formatLedNumber(r.buyRate) : '----'}
                  </span>
                </div>

                {/* SELL LED Box */}
                <div className="rounded-md border border-[#18202C] bg-[#06090F] px-2 py-1 text-right">
                  <span
                    className="font-mono-nums text-sm font-bold tracking-wider text-[#FF3B30] led-glow-red sm:text-base"
                    style={{ opacity: ledOpacity }}
                  >
                    {powerOn && r ? formatLedNumber(r.sellRate) : '----'}
                  </span>
                </div>
              </div>
            );
          })
        )}
      </div>

      {/* Info Panel footer matching PDF CAD Diagram */}
      <div className="mt-3 rounded-xl border border-slate-800 bg-[#0B1220] px-3 py-2.5">
        <ul className="space-y-0.5 text-[10px] font-medium tracking-wide text-slate-400">
          {HARDWARE_SPECS.infoNotices.map((line) => (
            <li key={line}>• {line}</li>
          ))}
        </ul>
        <div className="mt-2 flex flex-wrap items-center justify-between gap-2 border-t border-slate-800/80 pt-2 text-[10px] text-slate-400">
          <span className="font-mono-nums text-[#00CCFE]/90">
            600 mm (W) × 900 mm (H) × 50 mm (D)
          </span>
          <div className="flex items-center gap-3">
            <span className="inline-flex items-center gap-1">
              <Sun className="h-3 w-3 text-amber-400" />
              {brightness}/15
            </span>
            <span
              className={`inline-flex items-center gap-1 font-semibold ${
                powerOn ? 'text-emerald-400' : 'text-rose-400'
              }`}
            >
              <Power className="h-3 w-3" />
              {powerOn ? 'ON' : 'STANDBY'}
            </span>
          </div>
        </div>
      </div>
    </div>
  );
}
