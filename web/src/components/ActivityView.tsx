import { useState } from 'react';
import { Download, Printer, Search, CheckCircle2, AlertTriangle, Clock } from 'lucide-react';
import { type AuditEntry } from '../types';
import { exportAuditCsv } from '../lib/calculator';

interface ActivityViewProps {
  logs: AuditEntry[];
}

export function ActivityView({ logs }: ActivityViewProps) {
  const [query, setQuery] = useState('');
  const [filter, setFilter] = useState<'all' | 'success' | 'failure' | 'pending'>('all');

  const filtered = logs.filter((l) => {
    if (filter !== 'all' && l.result !== filter) return false;
    if (!query.trim()) return true;
    const q = query.toLowerCase();
    return (
      l.eventType.toLowerCase().includes(q) ||
      (l.currencyCode ?? '').toLowerCase().includes(q) ||
      (l.deviceName ?? '').toLowerCase().includes(q) ||
      (l.newValue ?? '').toLowerCase().includes(q) ||
      l.userName.toLowerCase().includes(q)
    );
  });

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="font-display text-lg font-bold text-[#002168] dark:text-white">
            Audit Log & Activity History
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Append-only log of exchange rate changes, feed fetches, and hardware commands.
          </p>
        </div>
        <div className="flex gap-2">
          <button
            type="button"
            disabled={filtered.length === 0}
            onClick={() => exportAuditCsv(filtered)}
            className="inline-flex items-center gap-1.5 rounded-xl bg-[#002168] px-3.5 py-2 text-xs font-semibold text-white disabled:opacity-45 dark:bg-[#00CCFE] dark:text-[#020B21]"
          >
            <Download className="h-3.5 w-3.5" />
            Export CSV
          </button>
          <button
            type="button"
            onClick={() => window.print()}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 px-3.5 py-2 text-xs font-semibold text-slate-700 dark:border-[#12357F] dark:text-slate-200"
          >
            <Printer className="h-3.5 w-3.5" />
            Print / PDF
          </button>
        </div>
      </div>

      {/* Filters */}
      <div className="flex flex-wrap items-center gap-3">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search events, currency, device, operator…"
            className="w-full rounded-xl border border-slate-300 bg-white py-2 pl-9 pr-3 text-sm dark:border-[#12357F] dark:bg-[#041436] dark:text-white"
          />
        </div>
        <div className="flex rounded-xl bg-slate-100 p-1 text-xs dark:bg-[#020B21]">
          {(['all', 'success', 'pending', 'failure'] as const).map((f) => (
            <button
              key={f}
              type="button"
              onClick={() => setFilter(f)}
              className={`rounded-lg px-3 py-1.5 font-semibold capitalize ${
                filter === f
                  ? 'bg-[#002168] text-white dark:bg-[#00CCFE] dark:text-[#020B21]'
                  : 'text-slate-600 dark:text-slate-400'
              }`}
            >
              {f}
            </button>
          ))}
        </div>
      </div>

      {/* Table */}
      <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
        {filtered.length === 0 ? (
          <div className="p-10 text-center text-sm text-slate-500 dark:text-slate-400">
            No matching audit entries recorded yet.
          </div>
        ) : (
          <table className="w-full min-w-[680px] text-left text-xs">
            <thead>
              <tr className="border-b border-slate-200 bg-slate-50 text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:border-[#12357F] dark:bg-[#071B47] dark:text-slate-300">
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Time</th>
                <th className="px-4 py-3">Event</th>
                <th className="px-4 py-3">Details</th>
                <th className="px-4 py-3">Operator</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-[#12357F]/60">
              {filtered.map((log) => (
                <tr key={log.id}>
                  <td className="px-4 py-3">
                    {log.result === 'success' ? (
                      <span className="inline-flex items-center gap-1 text-emerald-600 dark:text-emerald-400 font-semibold">
                        <CheckCircle2 className="h-3.5 w-3.5" /> OK
                      </span>
                    ) : log.result === 'pending' ? (
                      <span className="inline-flex items-center gap-1 text-amber-600 dark:text-amber-400 font-semibold">
                        <Clock className="h-3.5 w-3.5" /> Queued
                      </span>
                    ) : (
                      <span className="inline-flex items-center gap-1 text-rose-600 dark:text-rose-400 font-semibold">
                        <AlertTriangle className="h-3.5 w-3.5" /> Failed
                      </span>
                    )}
                  </td>
                  <td className="px-4 py-3 font-mono-nums text-slate-500 dark:text-slate-400">
                    {new Date(log.timestampMs).toLocaleString()}
                  </td>
                  <td className="px-4 py-3 font-semibold text-[#002168] dark:text-white">
                    {log.eventType}
                    {log.currencyCode && (
                      <span className="ml-1.5 rounded bg-[#EAFBFF] px-1.5 py-0.5 text-[10px] font-bold text-[#00769C] dark:bg-[#052B4D] dark:text-[#00CCFE]">
                        {log.currencyCode}
                      </span>
                    )}
                  </td>
                  <td className="px-4 py-3 text-slate-600 dark:text-slate-300">
                    {log.previousValue && (
                      <span className="mr-1 text-slate-400 line-through">{log.previousValue}</span>
                    )}
                    <span>{log.newValue || log.note || log.deviceName || '—'}</span>
                  </td>
                  <td className="px-4 py-3 text-slate-600 dark:text-slate-300">{log.userName}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}
