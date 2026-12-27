import { useState } from 'react';
import { RefreshCw, Save, Undo2, Send, Info, ArrowUp, ArrowDown } from 'lucide-react';
import {
  type AdjustmentType,
  type AppSettings,
  type CurrencyConfig,
  type ExchangeRateRecord,
  type OperatingMode,
} from '../types';
import { formatLedNumber } from '../lib/calculator';

interface RatesViewProps {
  settings: AppSettings;
  currencies: CurrencyConfig[];
  rates: ExchangeRateRecord[];
  isSimulator: boolean;
  busy: boolean;
  onUpdateSettings: (patch: Partial<AppSettings>) => void;
  onSaveRate: (code: string, buy: number, sell: number) => void;
  onUndoRate: (code: string) => void;
  onToggleCurrency: (code: string) => void;
  onMoveCurrency: (code: string, dir: -1 | 1) => void;
  onFetchFeed: () => void;
  onPushAll: () => void;
}

export function RatesView({
  settings,
  currencies,
  rates,
  isSimulator,
  busy,
  onUpdateSettings,
  onSaveRate,
  onUndoRate,
  onToggleCurrency,
  onMoveCurrency,
  onFetchFeed,
  onPushAll,
}: RatesViewProps) {
  const [editingCode, setEditingCode] = useState<string | null>(null);
  const [draftBuy, setDraftBuy] = useState('');
  const [draftSell, setDraftSell] = useState('');
  const [formError, setFormError] = useState<string | null>(null);

  const rateMap = new Map(rates.map((r) => [r.currencyCode, r]));
  const sorted = [...currencies].sort((a, b) => a.sortOrder - b.sortOrder);

  function startEdit(code: string) {
    const existing = rateMap.get(code);
    setDraftBuy(existing ? String(existing.buyRate) : '');
    setDraftSell(existing ? String(existing.sellRate) : '');
    setFormError(null);
    setEditingCode(code);
  }

  function submitEdit(code: string) {
    const buy = Number(draftBuy);
    const sell = Number(draftSell);
    if (!Number.isFinite(buy) || !Number.isFinite(sell) || buy <= 0 || sell <= 0) {
      setFormError('BUY and SELL rates must be positive numbers.');
      return;
    }
    if (sell < buy) {
      setFormError('SELL rate cannot be lower than BUY rate.');
      return;
    }
    onSaveRate(code, buy, sell);
    setEditingCode(null);
    setFormError(null);
  }

  return (
    <div className="space-y-6">
      {/* Operating Mode & Actions */}
      <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <h2 className="font-display text-lg font-bold text-[#002168] dark:text-white">
              Exchange Rates ({isSimulator ? 'Simulator Sandbox' : 'Live Production'})
            </h2>
            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
              Choose Automatic, Hybrid (with margin rules), or Manual operator entry.
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              disabled={busy || settings.operatingMode === 'manual'}
              onClick={onFetchFeed}
              className="inline-flex items-center gap-2 rounded-xl bg-[#002168] px-4 py-2 text-xs font-semibold text-white transition hover:bg-[#0a3085] disabled:opacity-45 dark:bg-[#00CCFE] dark:text-[#020B21]"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${busy ? 'animate-spin' : ''}`} />
              Fetch Unofficial Feed
            </button>
            <button
              type="button"
              disabled={busy || rates.length === 0}
              onClick={onPushAll}
              className="inline-flex items-center gap-2 rounded-xl border border-[#002168] px-4 py-2 text-xs font-semibold text-[#002168] transition hover:bg-[#EAFBFF] disabled:opacity-45 dark:border-[#00CCFE] dark:text-[#00CCFE] dark:hover:bg-[#00CCFE]/10"
            >
              <Send className="h-3.5 w-3.5" />
              Push to RTDB & Board
            </button>
          </div>
        </div>

        {/* Mode Selector */}
        <div className="mt-4 grid grid-cols-3 gap-2 rounded-xl bg-slate-100 p-1 dark:bg-[#020B21]">
          {(['automatic', 'hybrid', 'manual'] as OperatingMode[]).map((mode) => (
            <button
              key={mode}
              type="button"
              onClick={() => onUpdateSettings({ operatingMode: mode })}
              className={`rounded-lg py-2 text-xs font-semibold capitalize transition ${
                settings.operatingMode === mode
                  ? 'bg-[#002168] text-white shadow-sm dark:bg-[#00CCFE] dark:text-[#020B21]'
                  : 'text-slate-600 hover:text-[#002168] dark:text-slate-400 dark:hover:text-white'
              }`}
            >
              {mode}
            </button>
          ))}
        </div>

        {/* Hybrid Margin Settings */}
        {settings.operatingMode === 'hybrid' && (
          <div className="mt-4 grid grid-cols-1 gap-3 rounded-xl border border-[#00CCFE]/30 bg-[#EAFBFF] p-4 sm:grid-cols-4 dark:bg-[#052B4D]">
            <label className="block space-y-1">
              <span className="text-[11px] font-semibold text-[#002168] dark:text-[#CFF6FF]">
                Margin Type
              </span>
              <select
                value={settings.globalMarginType}
                onChange={(e) =>
                  onUpdateSettings({ globalMarginType: e.target.value as AdjustmentType })
                }
                className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs dark:border-[#12357F] dark:bg-[#020B21] dark:text-white"
              >
                <option value="fixed">Fixed (NGN)</option>
                <option value="percent">Percent (%)</option>
              </select>
            </label>
            <label className="block space-y-1">
              <span className="text-[11px] font-semibold text-[#002168] dark:text-[#CFF6FF]">
                BUY Margin
              </span>
              <input
                type="number"
                step="0.1"
                value={settings.globalBuyMargin}
                onChange={(e) => onUpdateSettings({ globalBuyMargin: Number(e.target.value) || 0 })}
                className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-mono-nums dark:border-[#12357F] dark:bg-[#020B21] dark:text-white"
              />
            </label>
            <label className="block space-y-1">
              <span className="text-[11px] font-semibold text-[#002168] dark:text-[#CFF6FF]">
                SELL Margin
              </span>
              <input
                type="number"
                step="0.1"
                value={settings.globalSellMargin}
                onChange={(e) =>
                  onUpdateSettings({ globalSellMargin: Number(e.target.value) || 0 })
                }
                className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-mono-nums dark:border-[#12357F] dark:bg-[#020B21] dark:text-white"
              />
            </label>
            <label className="block space-y-1">
              <span className="text-[11px] font-semibold text-[#002168] dark:text-[#CFF6FF]">
                Rounding Decimals
              </span>
              <input
                type="number"
                min={0}
                max={4}
                value={settings.roundingDecimals}
                onChange={(e) =>
                  onUpdateSettings({
                    roundingDecimals: Math.max(0, Math.min(4, Number(e.target.value) || 0)),
                  })
                }
                className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-mono-nums dark:border-[#12357F] dark:bg-[#020B21] dark:text-white"
              />
            </label>
          </div>
        )}

        <div className="mt-3 flex items-start gap-2 rounded-lg bg-slate-50 px-3 py-2 text-[11px] text-slate-600 dark:bg-[#071B47] dark:text-slate-300">
          <Info className="mt-0.5 h-3.5 w-3.5 shrink-0 text-[#00769C] dark:text-[#00CCFE]" />
          <span>
            Automatic / Hybrid sync pulls from the{' '}
            <strong>unofficial community GitHub JSON mirror</strong> (
            <code>bukunmialuko/cbn-rates</code>), not a direct CBN API. Always verify rates before
            publishing to physical boards.
          </span>
        </div>
      </div>

      {formError && (
        <div className="rounded-xl border border-rose-400/50 bg-rose-50 px-4 py-2.5 text-xs text-rose-700 dark:bg-rose-500/10 dark:text-rose-200">
          {formError}
        </div>
      )}

      {/* Rates Table */}
      <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
        <table className="w-full min-w-[680px] text-left text-sm">
          <thead>
            <tr className="border-b border-slate-200 bg-slate-50 text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:border-[#12357F] dark:bg-[#071B47] dark:text-slate-300">
              <th className="px-4 py-3">Order</th>
              <th className="px-4 py-3">Currency</th>
              <th className="px-4 py-3 text-right">Buy ({settings.baseCurrency})</th>
              <th className="px-4 py-3 text-right">Sell ({settings.baseCurrency})</th>
              <th className="px-4 py-3">Source</th>
              <th className="px-4 py-3 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100 dark:divide-[#12357F]/60">
            {sorted.map((c, idx) => {
              const r = rateMap.get(c.code);
              const isEditing = editingCode === c.code;
              return (
                <tr key={c.code} className={!c.enabled ? 'opacity-50' : ''}>
                  <td className="px-4 py-3">
                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        disabled={idx === 0}
                        onClick={() => onMoveCurrency(c.code, -1)}
                        className="rounded p-1 hover:bg-slate-100 disabled:opacity-30 dark:hover:bg-[#071B47]"
                        aria-label={`Move ${c.code} up`}
                      >
                        <ArrowUp className="h-3.5 w-3.5" />
                      </button>
                      <button
                        type="button"
                        disabled={idx === sorted.length - 1}
                        onClick={() => onMoveCurrency(c.code, 1)}
                        className="rounded p-1 hover:bg-slate-100 disabled:opacity-30 dark:hover:bg-[#071B47]"
                        aria-label={`Move ${c.code} down`}
                      >
                        <ArrowDown className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex items-center gap-2.5">
                      <input
                        type="checkbox"
                        checked={c.enabled}
                        onChange={() => onToggleCurrency(c.code)}
                        className="h-4 w-4 accent-[#002168] dark:accent-[#00CCFE]"
                        aria-label={`Enable ${c.code}`}
                      />
                      <span className="text-lg">{c.flag}</span>
                      <div>
                        <div className="font-display font-bold text-[#002168] dark:text-white">
                          {c.code}
                        </div>
                        <div className="text-[11px] text-slate-500 dark:text-slate-400">
                          {c.label}
                        </div>
                      </div>
                    </div>
                  </td>
                  <td className="px-4 py-3 text-right font-mono-nums font-semibold">
                    {isEditing ? (
                      <input
                        type="number"
                        step="0.01"
                        value={draftBuy}
                        onChange={(e) => setDraftBuy(e.target.value)}
                        className="w-28 rounded-lg border border-[#00CCFE] bg-white px-2 py-1 text-right text-sm dark:bg-[#020B21] dark:text-white"
                      />
                    ) : r ? (
                      <span className="text-amber-600 dark:text-amber-400">
                        {formatLedNumber(r.buyRate)}
                      </span>
                    ) : (
                      <span className="text-slate-400">—</span>
                    )}
                  </td>
                  <td className="px-4 py-3 text-right font-mono-nums font-semibold">
                    {isEditing ? (
                      <input
                        type="number"
                        step="0.01"
                        value={draftSell}
                        onChange={(e) => setDraftSell(e.target.value)}
                        className="w-28 rounded-lg border border-[#00CCFE] bg-white px-2 py-1 text-right text-sm dark:bg-[#020B21] dark:text-white"
                      />
                    ) : r ? (
                      <span className="text-rose-600 dark:text-rose-400">
                        {formatLedNumber(r.sellRate)}
                      </span>
                    ) : (
                      <span className="text-slate-400">—</span>
                    )}
                  </td>
                  <td className="px-4 py-3 text-xs text-slate-500 dark:text-slate-400">
                    {r ? (
                      <div>
                        <div className="font-medium text-slate-700 dark:text-slate-200">
                          {r.sourceName}
                        </div>
                        <div className="text-[10px]">
                          {new Date(r.updatedAtMs).toLocaleString()}
                        </div>
                      </div>
                    ) : (
                      'Not set'
                    )}
                  </td>
                  <td className="px-4 py-3 text-right">
                    <div className="inline-flex items-center gap-1.5">
                      {isEditing ? (
                        <>
                          <button
                            type="button"
                            onClick={() => submitEdit(c.code)}
                            className="inline-flex items-center gap-1 rounded-lg bg-[#002168] px-3 py-1.5 text-xs font-semibold text-white dark:bg-[#00CCFE] dark:text-[#020B21]"
                          >
                            <Save className="h-3.5 w-3.5" />
                            Save
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setEditingCode(null);
                              setFormError(null);
                            }}
                            className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs dark:border-[#12357F]"
                          >
                            Cancel
                          </button>
                        </>
                      ) : (
                        <>
                          <button
                            type="button"
                            onClick={() => startEdit(c.code)}
                            className="rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-[#002168] hover:border-[#00CCFE] dark:border-[#12357F] dark:text-[#00CCFE]"
                          >
                            Edit
                          </button>
                          {r?.previousBuy != null && (
                            <button
                              type="button"
                              onClick={() => onUndoRate(c.code)}
                              title="Restore previous rate"
                              className="rounded-lg border border-slate-200 p-1.5 text-slate-600 hover:border-amber-400 hover:text-amber-600 dark:border-[#12357F] dark:text-slate-300"
                            >
                              <Undo2 className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </>
                      )}
                    </div>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </div>
  );
}
