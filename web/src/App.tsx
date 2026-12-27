import { useEffect, useMemo, useState } from 'react';
import {
  Activity,
  Cpu,
  FlaskConical,
  LayoutDashboard,
  Monitor,
  Settings,
  TrendingUp,
} from 'lucide-react';
import {
  type AppSettings,
  type AuditEntry,
  type AuthSession,
  type CurrencyConfig,
  type DeviceRecord,
  type ExchangeRateRecord,
  type TabId,
} from './types';
import { storage } from './lib/storage';
import { applyMargin } from './lib/calculator';
import { fetchUnofficialCbnFeed } from './lib/rateFeed';
import {
  isFirebaseRtdbConfigured,
  rtdbPushDeviceCommand,
  rtdbPutDeviceConfig,
  rtdbPutRates,
} from './lib/firebaseRtdb';
import { AuthView } from './components/AuthView';
import { DashboardView } from './components/DashboardView';
import { RatesView } from './components/RatesView';
import { DevicesView } from './components/DevicesView';
import { ActivityView } from './components/ActivityView';
import { SettingsView } from './components/SettingsView';

const NAV_ITEMS: Array<{ id: TabId; label: string; icon: React.ComponentType<{ className?: string }> }> = [
  { id: 'dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { id: 'rates', label: 'Rates', icon: TrendingUp },
  { id: 'devices', label: 'Boards', icon: Cpu },
  { id: 'activity', label: 'Activity', icon: Activity },
  { id: 'settings', label: 'Settings', icon: Settings },
];

export function App() {
  const [session, setSession] = useState<AuthSession | null>(() => storage.loadSession());
  const [tab, setTab] = useState<TabId>('dashboard');
  const [isSimulator, setIsSimulator] = useState(false);
  const [settings, setSettings] = useState<AppSettings>(() => storage.loadSettings());
  const [currencies, setCurrencies] = useState<CurrencyConfig[]>(() => storage.loadCurrencies());
  const [ratesLive, setRatesLive] = useState<ExchangeRateRecord[]>(() => storage.loadRates(false));
  const [ratesSim, setRatesSim] = useState<ExchangeRateRecord[]>(() => storage.loadRates(true));
  const [devicesLive, setDevicesLive] = useState<DeviceRecord[]>(() => storage.loadDevices(false));
  const [devicesSim, setDevicesSim] = useState<DeviceRecord[]>(() => storage.loadDevices(true));
  const [selectedDeviceId, setSelectedDeviceId] = useState<string | null>(null);
  const [auditLogs, setAuditLogs] = useState<AuditEntry[]>(() => storage.loadAudit());
  const [busy, setBusy] = useState(false);
  const [toast, setToast] = useState<{ kind: 'ok' | 'err'; text: string } | null>(null);

  const rates = isSimulator ? ratesSim : ratesLive;
  const devices = isSimulator ? devicesSim : devicesLive;
  const selectedDevice = useMemo(
    () => devices.find((d) => d.id === selectedDeviceId) ?? devices[0] ?? null,
    [devices, selectedDeviceId]
  );

  // Sync theme mode to documentElement
  useEffect(() => {
    const root = document.documentElement;
    const apply = () => {
      const prefersDark = window.matchMedia('(prefers-color-scheme: dark)').matches;
      const dark =
        settings.themeMode === 'dark' || (settings.themeMode === 'system' && prefersDark);
      root.classList.toggle('dark', dark);
    };
    apply();
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    mq.addEventListener('change', apply);
    return () => mq.removeEventListener('change', apply);
  }, [settings.themeMode]);

  function notify(kind: 'ok' | 'err', text: string) {
    setToast({ kind, text });
    window.setTimeout(() => setToast((cur) => (cur?.text === text ? null : cur)), 4200);
  }

  function appendAudit(entry: Omit<AuditEntry, 'id' | 'timestampMs' | 'userName'>) {
    const full: AuditEntry = {
      ...entry,
      id: crypto.randomUUID(),
      timestampMs: Date.now(),
      userName: session?.fullName ?? 'System',
    };
    setAuditLogs((prev) => {
      const next = [full, ...prev].slice(0, 500);
      storage.saveAudit(next);
      return next;
    });
  }

  function setRatesForMode(next: ExchangeRateRecord[]) {
    if (isSimulator) {
      setRatesSim(next);
      storage.saveRates(true, next);
    } else {
      setRatesLive(next);
      storage.saveRates(false, next);
    }
  }

  function setDevicesForMode(next: DeviceRecord[]) {
    if (isSimulator) {
      setDevicesSim(next);
      storage.saveDevices(true, next);
    } else {
      setDevicesLive(next);
      storage.saveDevices(false, next);
    }
  }

  function handleUpdateSettings(patch: Partial<AppSettings>) {
    setSettings((prev) => {
      const next = { ...prev, ...patch };
      storage.saveSettings(next);
      return next;
    });
  }

  function handleAuthenticated(s: AuthSession) {
    storage.saveSession(s);
    setSession(s);
  }

  function handleSignOut() {
    storage.saveSession(null);
    setSession(null);
  }

  async function handleFetchFeed() {
    if (settings.operatingMode === 'manual') {
      notify('err', 'Automatic fetch is paused while Manual Mode is active.');
      return;
    }
    setBusy(true);
    try {
      const res = await fetchUnofficialCbnFeed();
      const now = Date.now();
      const prevMap = new Map(rates.map((r) => [r.currencyCode, r]));
      const nextMap = new Map(prevMap);

      for (const q of res.quotes) {
        const prev = prevMap.get(q.currencyCode);
        const buyRate =
          settings.operatingMode === 'hybrid'
            ? applyMargin(
                q.buyRate,
                settings.globalMarginType,
                settings.globalBuyMargin,
                settings.roundingDecimals
              )
            : q.buyRate;
        const sellRate =
          settings.operatingMode === 'hybrid'
            ? applyMargin(
                q.sellRate,
                settings.globalMarginType,
                settings.globalSellMargin,
                settings.roundingDecimals
              )
            : q.sellRate;

        nextMap.set(q.currencyCode, {
          currencyCode: q.currencyCode,
          baseCurrency: settings.baseCurrency,
          buyRate,
          sellRate: Math.max(buyRate, sellRate),
          referenceBuy: q.buyRate,
          referenceSell: q.sellRate,
          previousBuy: prev?.buyRate,
          previousSell: prev?.sellRate,
          mode: settings.operatingMode,
          sourceName: res.sourceLabel,
          sourceTimestampText: res.timestampText,
          updatedAtMs: now,
          isManual: false,
          isSimulator,
        });
      }
      setRatesForMode(Array.from(nextMap.values()));
      appendAudit({
        eventType: 'RATES_FETCHED',
        result: 'success',
        newValue: `${res.quotes.length} pairs from ${res.sourceLabel}`,
      });
      notify('ok', `Fetched ${res.quotes.length} pairs (${settings.operatingMode} mode).`);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Feed fetch failed.';
      appendAudit({ eventType: 'RATE_FETCH_FAILED', result: 'failure', note: msg });
      notify('err', msg);
    } finally {
      setBusy(false);
    }
  }

  function handleSaveRate(code: string, buy: number, sell: number) {
    const prev = rates.find((r) => r.currencyCode === code);
    const updated: ExchangeRateRecord = {
      currencyCode: code,
      baseCurrency: settings.baseCurrency,
      buyRate: buy,
      sellRate: sell,
      previousBuy: prev?.buyRate,
      previousSell: prev?.sellRate,
      mode: 'manual',
      sourceName: isSimulator ? 'Simulator Manual Entry' : 'Manual Entry',
      updatedAtMs: Date.now(),
      isManual: true,
      isSimulator,
    };
    const next = [...rates.filter((r) => r.currencyCode !== code), updated];
    setRatesForMode(next);
    appendAudit({
      eventType: 'RATE_MANUAL_PUBLISH',
      currencyCode: code,
      previousValue: prev ? `BUY ${prev.buyRate} / SELL ${prev.sellRate}` : undefined,
      newValue: `BUY ${buy} / SELL ${sell}`,
      result: 'success',
    });
    notify('ok', `Saved ${code} rate (${buy} / ${sell}).`);
  }

  function handleUndoRate(code: string) {
    const current = rates.find((r) => r.currencyCode === code);
    if (!current || current.previousBuy == null || current.previousSell == null) return;
    const restored: ExchangeRateRecord = {
      ...current,
      buyRate: current.previousBuy,
      sellRate: current.previousSell,
      previousBuy: current.buyRate,
      previousSell: current.sellRate,
      updatedAtMs: Date.now(),
    };
    setRatesForMode(rates.map((r) => (r.currencyCode === code ? restored : r)));
    appendAudit({
      eventType: 'RATE_RESTORED',
      currencyCode: code,
      previousValue: `BUY ${current.buyRate} / SELL ${current.sellRate}`,
      newValue: `BUY ${restored.buyRate} / SELL ${restored.sellRate}`,
      result: 'success',
    });
    notify('ok', `Restored previous ${code} rate.`);
  }

  function handleToggleCurrency(code: string) {
    const next = currencies.map((c) => (c.code === code ? { ...c, enabled: !c.enabled } : c));
    setCurrencies(next);
    storage.saveCurrencies(next);
  }

  function handleMoveCurrency(code: string, dir: -1 | 1) {
    const sorted = [...currencies].sort((a, b) => a.sortOrder - b.sortOrder);
    const idx = sorted.findIndex((c) => c.code === code);
    const target = idx + dir;
    if (idx < 0 || target < 0 || target >= sorted.length) return;
    const tmp = sorted[idx];
    sorted[idx] = sorted[target];
    sorted[target] = tmp;
    const next = sorted.map((c, i) => ({ ...c, sortOrder: i }));
    setCurrencies(next);
    storage.saveCurrencies(next);
  }

  async function handlePushRates(targetDevice: DeviceRecord | null) {
    if (rates.length === 0) {
      notify('err', 'No rates available to push yet.');
      return;
    }
    const cmdId = crypto.randomUUID();
    if (isSimulator) {
      appendAudit({
        eventType: 'SYNC_RATES',
        deviceName: targetDevice?.name ?? 'Simulator Sandbox',
        newValue: `SIMULATOR ACK (${rates.length} pairs)`,
        result: 'success',
      });
      notify('ok', 'Applied rates in isolated Simulator sandbox.');
      return;
    }
    if (!isFirebaseRtdbConfigured || session?.isSandbox) {
      appendAudit({
        eventType: 'SYNC_RATES',
        deviceName: targetDevice?.name ?? 'All Boards',
        note: 'Queued locally — configure Firebase RTDB env vars to publish to live boards.',
        result: 'pending',
      });
      notify('err', 'Firebase RTDB is not configured yet — command queued locally.');
      return;
    }
    setBusy(true);
    try {
      const orgId = session?.orgId ?? storage.defaultOrgId;
      await rtdbPutRates(
        orgId,
        settings.baseCurrency,
        settings.operatingMode,
        rates,
        session?.idToken ?? null
      );
      if (targetDevice) {
        await rtdbPushDeviceCommand(
          orgId,
          targetDevice.id,
          cmdId,
          'SYNC_RATES',
          { mode: settings.operatingMode, count: rates.length },
          session?.idToken ?? null
        );
      }
      appendAudit({
        eventType: 'SYNC_RATES',
        deviceName: targetDevice?.name ?? 'Firebase RTDB',
        newValue: `Published ${rates.length} pairs to RTDB`,
        result: 'success',
      });
      notify('ok', `Published ${rates.length} rates to Firebase RTDB.`);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'RTDB push failed.';
      appendAudit({ eventType: 'SYNC_RATES', result: 'failure', note: msg });
      notify('err', msg);
    } finally {
      setBusy(false);
    }
  }

  function handleAddDevice(device: DeviceRecord) {
    const next = [...devices, device];
    setDevicesForMode(next);
    setSelectedDeviceId(device.id);
    appendAudit({
      eventType: device.isSimulator ? 'SIMULATOR_DEVICE_CREATED' : 'DEVICE_REGISTERED',
      deviceName: device.name,
      newValue: `${device.deviceUid} (${device.totalModules} modules)`,
      result: 'success',
    });
    notify('ok', `Added ${device.name}.`);
  }

  async function handleUpdateDevice(updated: DeviceRecord, auditEvent: string, note?: string) {
    setDevicesForMode(devices.map((d) => (d.id === updated.id ? updated : d)));
    appendAudit({
      eventType: auditEvent,
      deviceName: updated.name,
      newValue: note,
      result: 'success',
    });
    if (!updated.isSimulator && isFirebaseRtdbConfigured && !session?.isSandbox) {
      try {
        await rtdbPutDeviceConfig(
          session?.orgId ?? storage.defaultOrgId,
          updated,
          session?.idToken ?? null
        );
      } catch (err) {
        notify('err', err instanceof Error ? err.message : 'Failed to sync board config to RTDB.');
      }
    }
  }

  function handleDeleteDevice(id: string) {
    const target = devices.find((d) => d.id === id);
    const next = devices.filter((d) => d.id !== id);
    setDevicesForMode(next);
    if (selectedDeviceId === id) setSelectedDeviceId(next[0]?.id ?? null);
    appendAudit({
      eventType: 'DEVICE_REMOVED',
      deviceName: target?.name,
      previousValue: target?.deviceUid,
      result: 'success',
    });
    notify('ok', `Removed ${target?.name ?? 'device'}.`);
  }

  if (!session) {
    return <AuthView onAuthenticated={handleAuthenticated} />;
  }

  return (
    <div className="min-h-screen bg-[#F6F9FC] text-[#002168] dark:bg-[#020B21] dark:text-[#F1F6FB]">
      {/* Desktop Sidebar */}
      <aside className="fixed inset-y-0 left-0 z-30 hidden w-64 flex-col border-r border-slate-200 bg-white lg:flex dark:border-[#12357F] dark:bg-[#041436]">
        <div className="flex items-center gap-3 border-b border-slate-200 px-5 py-5 dark:border-[#12357F]">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-[#002168] text-[#00CCFE]">
            <Monitor className="h-5 w-5" />
          </div>
          <div className="min-w-0">
            <div className="truncate font-display text-sm font-bold text-[#002168] dark:text-white">
              FX Display Board
            </div>
            <div className="truncate text-[11px] text-[#00769C] dark:text-[#00CCFE]">
              HAFEDPOLY • 2026
            </div>
          </div>
        </div>

        <nav className="flex-1 space-y-1 p-3">
          {NAV_ITEMS.map(({ id, label, icon: Icon }) => {
            const active = tab === id;
            return (
              <button
                key={id}
                type="button"
                onClick={() => setTab(id)}
                className={`flex w-full items-center gap-3 rounded-xl px-3.5 py-2.5 text-sm font-semibold transition ${
                  active
                    ? 'bg-[#002168] text-white dark:bg-[#00CCFE] dark:text-[#020B21]'
                    : 'text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-[#071B47]'
                }`}
              >
                <Icon className="h-4 w-4" />
                {label}
              </button>
            );
          })}
        </nav>

        <div className="border-t border-slate-200 p-4 dark:border-[#12357F]">
          <button
            type="button"
            onClick={() => setIsSimulator((s) => !s)}
            className={`flex w-full items-center justify-between rounded-xl border px-3 py-2 text-xs font-semibold transition ${
              isSimulator
                ? 'border-amber-400 bg-amber-50 text-amber-800 dark:bg-amber-500/15 dark:text-amber-300'
                : 'border-slate-200 bg-slate-50 text-slate-700 dark:border-[#12357F] dark:bg-[#071B47] dark:text-slate-200'
            }`}
          >
            <span className="flex items-center gap-1.5">
              <FlaskConical className="h-3.5 w-3.5" />
              {isSimulator ? 'Simulator Mode' : 'Live Mode'}
            </span>
            <span className="text-[10px] uppercase">{isSimulator ? 'Sandbox' : 'Prod'}</span>
          </button>
        </div>
      </aside>

      {/* Main Content Area */}
      <div className="lg:pl-64 pb-20 lg:pb-8">
        <header className="sticky top-0 z-20 flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 bg-white/90 px-4 py-3 backdrop-blur sm:px-6 dark:border-[#12357F] dark:bg-[#041436]/90">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-[#002168] text-[#00CCFE] lg:hidden">
              <Monitor className="h-4 w-4" />
            </div>
            <div>
              <h1 className="font-display text-base font-bold text-[#002168] sm:text-lg dark:text-white">
                {settings.orgName}
              </h1>
              <div className="text-[11px] text-slate-500 dark:text-slate-400">
                Digital Foreign Exchange Display Board • {isSimulator ? 'Simulator Sandbox' : 'Live Workspace'}
              </div>
            </div>
          </div>

          <button
            type="button"
            onClick={() => setIsSimulator((s) => !s)}
            className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-bold lg:hidden ${
              isSimulator
                ? 'border-amber-400 bg-amber-50 text-amber-800 dark:bg-amber-500/20 dark:text-amber-300'
                : 'border-slate-300 bg-slate-50 text-[#002168] dark:border-[#12357F] dark:bg-[#071B47] dark:text-[#00CCFE]'
            }`}
          >
            <FlaskConical className="h-3.5 w-3.5" />
            {isSimulator ? 'Simulator' : 'Live'}
          </button>
        </header>

        <main className="mx-auto max-w-7xl p-4 sm:p-6">
          {tab === 'dashboard' && (
            <DashboardView
              settings={settings}
              currencies={currencies}
              rates={rates}
              devices={devices}
              selectedDevice={selectedDevice}
              auditLogs={auditLogs}
              isSimulator={isSimulator}
              busy={busy}
              onFetchFeed={handleFetchFeed}
              onPushSelected={() => handlePushRates(selectedDevice)}
              onNavigate={setTab}
              onSelectDevice={setSelectedDeviceId}
            />
          )}
          {tab === 'rates' && (
            <RatesView
              settings={settings}
              currencies={currencies}
              rates={rates}
              isSimulator={isSimulator}
              busy={busy}
              onUpdateSettings={handleUpdateSettings}
              onSaveRate={handleSaveRate}
              onUndoRate={handleUndoRate}
              onToggleCurrency={handleToggleCurrency}
              onMoveCurrency={handleMoveCurrency}
              onFetchFeed={handleFetchFeed}
              onPushAll={() => handlePushRates(selectedDevice)}
            />
          )}
          {tab === 'devices' && (
            <DevicesView
              devices={devices}
              selectedDevice={selectedDevice}
              isSimulator={isSimulator}
              onSelectDevice={setSelectedDeviceId}
              onAddDevice={handleAddDevice}
              onUpdateDevice={handleUpdateDevice}
              onDeleteDevice={handleDeleteDevice}
              onPushDevice={(d) => handlePushRates(d)}
            />
          )}
          {tab === 'activity' && <ActivityView logs={auditLogs} />}
          {tab === 'settings' && (
            <SettingsView
              session={session}
              settings={settings}
              onUpdateSettings={handleUpdateSettings}
              onSignOut={handleSignOut}
            />
          )}
        </main>
      </div>

      {/* Mobile Bottom Nav */}
      <nav className="fixed inset-x-0 bottom-0 z-30 flex items-center justify-around border-t border-slate-200 bg-white py-2 lg:hidden dark:border-[#12357F] dark:bg-[#041436]">
        {NAV_ITEMS.map(({ id, label, icon: Icon }) => {
          const active = tab === id;
          return (
            <button
              key={id}
              type="button"
              onClick={() => setTab(id)}
              className={`flex flex-col items-center gap-0.5 px-2 py-1 text-[10px] font-semibold ${
                active
                  ? 'text-[#002168] dark:text-[#00CCFE]'
                  : 'text-slate-500 dark:text-slate-400'
              }`}
            >
              <Icon className="h-5 w-5" />
              {label}
            </button>
          );
        })}
      </nav>

      {/* Toast Notification */}
      {toast && (
        <div
          role="status"
          className={`fixed bottom-20 right-4 z-50 rounded-xl px-4 py-2.5 text-xs font-semibold shadow-xl lg:bottom-6 ${
            toast.kind === 'ok'
              ? 'bg-[#002168] text-white dark:bg-[#00CCFE] dark:text-[#020B21]'
              : 'bg-rose-600 text-white'
          }`}
        >
          {toast.text}
        </div>
      )}
    </div>
  );
}
export default App;
