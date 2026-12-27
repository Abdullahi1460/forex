import {
  Cpu,
  RefreshCw,
  Send,
  TrendingUp,
  Activity,
  Cloud,
  Plus,
  CheckCircle2,
  AlertTriangle,
} from 'lucide-react';
import {
  type AppSettings,
  type AuditEntry,
  type CurrencyConfig,
  type DeviceRecord,
  type ExchangeRateRecord,
  type TabId,
} from '../types';
import { LedBoardPreview } from './LedBoardPreview';
import { isFirebaseRtdbConfigured } from '../lib/firebaseRtdb';

interface DashboardViewProps {
  settings: AppSettings;
  currencies: CurrencyConfig[];
  rates: ExchangeRateRecord[];
  devices: DeviceRecord[];
  selectedDevice: DeviceRecord | null;
  auditLogs: AuditEntry[];
  isSimulator: boolean;
  busy: boolean;
  onFetchFeed: () => void;
  onPushSelected: () => void;
  onNavigate: (tab: TabId) => void;
  onSelectDevice: (id: string) => void;
}

export function DashboardView({
  settings,
  currencies,
  rates,
  devices,
  selectedDevice,
  auditLogs,
  isSimulator,
  busy,
  onFetchFeed,
  onPushSelected,
  onNavigate,
  onSelectDevice,
}: DashboardViewProps) {
  const onlineCount = devices.filter((d) => d.status === 'online').length;
  const recentLogs = auditLogs.slice(0, 5);

  return (
    <div className="space-y-6">
      {/* KPI Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <KpiCard
          icon={<Cpu className="h-5 w-5" />}
          label={isSimulator ? 'Simulator Boards' : 'Registered Boards'}
          value={`${onlineCount} / ${devices.length}`}
          hint={devices.length === 0 ? 'Add an ESP32 board' : 'Online / Total'}
        />
        <KpiCard
          icon={<TrendingUp className="h-5 w-5" />}
          label="Published Rates"
          value={String(rates.length)}
          hint={`Base currency: ${settings.baseCurrency}`}
        />
        <KpiCard
          icon={<Activity className="h-5 w-5" />}
          label="Operating Mode"
          value={settings.operatingMode.toUpperCase()}
          hint={
            settings.operatingMode === 'manual'
              ? 'Manual operator edits'
              : settings.operatingMode === 'hybrid'
              ? 'Feed + margin rules'
              : 'Direct feed sync'
          }
        />
        <KpiCard
          icon={<Cloud className="h-5 w-5" />}
          label="Cloud Backend"
          value={isFirebaseRtdbConfigured ? 'RTDB Ready' : 'Local Only'}
          hint={
            isFirebaseRtdbConfigured
              ? 'Firebase Realtime Database'
              : 'Set Vercel env vars to sync'
          }
        />
      </div>

      {/* Main Split: LED Board Preview + Right Control Panel */}
      <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
        <div className="xl:col-span-7">
          <div className="mb-3 flex items-center justify-between">
            <h2 className="font-display text-lg font-bold text-[#002168] dark:text-white">
              Live Display Board Preview
            </h2>
            {devices.length > 1 && (
              <select
                value={selectedDevice?.id ?? ''}
                onChange={(e) => onSelectDevice(e.target.value)}
                className="rounded-lg border border-slate-300 bg-white px-2.5 py-1 text-xs font-medium text-[#002168] dark:border-[#12357F] dark:bg-[#041436] dark:text-white"
              >
                {devices.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.name} ({d.deviceUid})
                  </option>
                ))}
              </select>
            )}
          </div>
          <LedBoardPreview
            currencies={currencies}
            rates={rates}
            device={selectedDevice}
            use24hClock={settings.use24hClock}
            isSimulator={isSimulator}
          />
        </div>

        <div className="space-y-5 xl:col-span-5">
          {/* Quick Actions */}
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
            <h3 className="font-display text-base font-bold text-[#002168] dark:text-white">
              Quick Actions
            </h3>
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              Sync rates from the unofficial community feed, edit values, or push to hardware.
            </p>
            <div className="mt-4 grid grid-cols-1 gap-2.5 sm:grid-cols-2">
              <button
                type="button"
                disabled={busy || settings.operatingMode === 'manual'}
                onClick={onFetchFeed}
                className="flex items-center justify-center gap-2 rounded-xl bg-[#002168] px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-[#0a3085] disabled:opacity-45 dark:bg-[#00CCFE] dark:text-[#020B21] dark:hover:bg-[#33d6ff]"
              >
                <RefreshCw className={`h-4 w-4 ${busy ? 'animate-spin' : ''}`} />
                Fetch CBN Feed
              </button>
              <button
                type="button"
                disabled={busy || rates.length === 0 || !selectedDevice}
                onClick={onPushSelected}
                className="flex items-center justify-center gap-2 rounded-xl border border-[#002168] px-4 py-2.5 text-sm font-semibold text-[#002168] transition hover:bg-[#EAFBFF] disabled:opacity-45 dark:border-[#00CCFE] dark:text-[#00CCFE] dark:hover:bg-[#00CCFE]/10"
              >
                <Send className="h-4 w-4" />
                Push to Board
              </button>
              <button
                type="button"
                onClick={() => onNavigate('rates')}
                className="flex items-center justify-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-4 py-2.5 text-sm font-medium text-slate-800 transition hover:border-[#00769C] dark:border-[#12357F] dark:bg-[#071B47] dark:text-slate-100"
              >
                <TrendingUp className="h-4 w-4" />
                Edit Rates
              </button>
              <button
                type="button"
                onClick={() => onNavigate('devices')}
                className="flex items-center justify-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-4 py-2.5 text-sm font-medium text-slate-800 transition hover:border-[#00769C] dark:border-[#12357F] dark:bg-[#071B47] dark:text-slate-100"
              >
                <Plus className="h-4 w-4" />
                Manage Boards
              </button>
            </div>
            {settings.operatingMode === 'manual' && (
              <div className="mt-3 rounded-lg border border-amber-300/60 bg-amber-50 px-3 py-2 text-[11px] text-amber-800 dark:border-amber-400/30 dark:bg-amber-500/10 dark:text-amber-200">
                Manual Mode is active — switch to <strong>Hybrid</strong> or{' '}
                <strong>Automatic</strong> in the Rates tab to pull the unofficial CBN feed.
              </div>
            )}
          </div>

          {/* Selected Board Card */}
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
            <div className="flex items-center justify-between">
              <h3 className="font-display text-base font-bold text-[#002168] dark:text-white">
                Selected Display Board
              </h3>
              <button
                type="button"
                onClick={() => onNavigate('devices')}
                className="text-xs font-semibold text-[#00769C] hover:underline dark:text-[#00CCFE]"
              >
                Manage
              </button>
            </div>
            {selectedDevice ? (
              <div className="mt-3 space-y-2 text-xs">
                <div className="flex items-center justify-between">
                  <span className="font-semibold text-sm text-slate-900 dark:text-white">
                    {selectedDevice.name}
                  </span>
                  <span
                    className={`rounded-full px-2 py-0.5 text-[10px] font-bold uppercase ${
                      selectedDevice.status === 'online'
                        ? 'bg-emerald-100 text-emerald-700 dark:bg-emerald-500/20 dark:text-emerald-300'
                        : 'bg-rose-100 text-rose-700 dark:bg-rose-500/20 dark:text-rose-300'
                    }`}
                  >
                    {selectedDevice.status}
                  </span>
                </div>
                <div className="grid grid-cols-2 gap-2 pt-1 text-slate-600 dark:text-slate-300">
                  <div>UID: <span className="font-mono-nums">{selectedDevice.deviceUid}</span></div>
                  <div>Modules: <span className="font-mono-nums">{selectedDevice.totalModules}</span></div>
                  <div>IP: <span className="font-mono-nums">{selectedDevice.localIp || 'Not set'}</span></div>
                  <div>GPIO: <span className="font-mono-nums">D{selectedDevice.dataPin}/C{selectedDevice.clkPin}/S{selectedDevice.csPin}</span></div>
                </div>
              </div>
            ) : (
              <div className="mt-3 rounded-xl border border-dashed border-slate-300 p-4 text-center text-xs text-slate-500 dark:border-[#12357F] dark:text-slate-400">
                {isSimulator
                  ? 'No simulator board created yet. Go to Devices to add a sandbox board.'
                  : 'No ESP32 board registered yet. Pair a live board in the Devices tab.'}
              </div>
            )}
          </div>

          {/* Recent Activity */}
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
            <div className="flex items-center justify-between">
              <h3 className="font-display text-base font-bold text-[#002168] dark:text-white">
                Recent Activity
              </h3>
              <button
                type="button"
                onClick={() => onNavigate('activity')}
                className="text-xs font-semibold text-[#00769C] hover:underline dark:text-[#00CCFE]"
              >
                View all
              </button>
            </div>
            {recentLogs.length === 0 ? (
              <p className="mt-3 text-xs text-slate-500 dark:text-slate-400">
                Actions such as rate updates, board syncs, and config edits appear here.
              </p>
            ) : (
              <ul className="mt-3 divide-y divide-slate-100 dark:divide-[#12357F]/60">
                {recentLogs.map((log) => (
                  <li key={log.id} className="flex items-start gap-2.5 py-2.5 text-xs">
                    {log.result === 'success' ? (
                      <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-500" />
                    ) : (
                      <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-500" />
                    )}
                    <div className="min-w-0 flex-1">
                      <div className="font-semibold text-slate-900 dark:text-slate-100">
                        {log.eventType}
                        {log.currencyCode ? ` • ${log.currencyCode}` : ''}
                      </div>
                      <div className="truncate text-slate-500 dark:text-slate-400">
                        {log.newValue || log.note || log.userName}
                      </div>
                    </div>
                    <span className="shrink-0 font-mono-nums text-[10px] text-slate-400">
                      {new Date(log.timestampMs).toLocaleTimeString([], {
                        hour: '2-digit',
                        minute: '2-digit',
                      })}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}

function KpiCard({
  icon,
  label,
  value,
  hint,
}: {
  icon: React.ReactNode;
  label: string;
  value: string;
  hint: string;
}) {
  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
      <div className="flex items-center justify-between">
        <span className="text-xs font-medium text-slate-500 dark:text-slate-400">{label}</span>
        <span className="rounded-lg bg-[#EAFBFF] p-1.5 text-[#002168] dark:bg-[#003266] dark:text-[#00CCFE]">
          {icon}
        </span>
      </div>
      <div className="mt-2 font-display text-2xl font-bold text-[#002168] dark:text-white font-mono-nums">
        {value}
      </div>
      <div className="mt-0.5 text-[11px] text-slate-500 dark:text-slate-400">{hint}</div>
    </div>
  );
}
