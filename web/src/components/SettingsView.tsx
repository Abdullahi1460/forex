import { Cloud, Cpu, GraduationCap, LogOut, Monitor, Moon, Sun } from 'lucide-react';
import {
  HARDWARE_SPECS,
  type AppSettings,
  type AuthSession,
  type ThemeMode,
} from '../types';
import { isFirebaseAuthConfigured, isFirebaseRtdbConfigured } from '../lib/firebaseRtdb';

interface SettingsViewProps {
  session: AuthSession;
  settings: AppSettings;
  onUpdateSettings: (patch: Partial<AppSettings>) => void;
  onSignOut: () => void;
}

export function SettingsView({
  session,
  settings,
  onUpdateSettings,
  onSignOut,
}: SettingsViewProps) {
  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
      {/* Appearance & Account */}
      <div className="space-y-5">
        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
          <div className="flex items-start justify-between gap-3">
            <div>
              <h2 className="font-display text-base font-bold text-[#002168] dark:text-white">
                {session.fullName}
              </h2>
              <p className="text-xs text-slate-500 dark:text-slate-400">{session.email}</p>
              <span className="mt-2 inline-block rounded-full bg-[#EAFBFF] px-2.5 py-0.5 text-[10px] font-bold uppercase text-[#00769C] dark:bg-[#052B4D] dark:text-[#00CCFE]">
                {session.isSandbox ? 'Local Workspace' : `Firebase • ${session.role}`}
              </span>
            </div>
            <button
              type="button"
              onClick={onSignOut}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 px-3 py-1.5 text-xs font-semibold text-slate-700 hover:border-rose-400 hover:text-rose-600 dark:border-[#12357F] dark:text-slate-200"
            >
              <LogOut className="h-3.5 w-3.5" />
              Sign Out
            </button>
          </div>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
          <h3 className="font-display text-base font-bold text-[#002168] dark:text-white">
            Preferences
          </h3>
          <div className="mt-4 space-y-4">
            <label className="block space-y-1">
              <span className="text-xs font-medium text-slate-600 dark:text-slate-300">
                Display Organization Name
              </span>
              <input
                type="text"
                value={settings.orgName}
                onChange={(e) => onUpdateSettings({ orgName: e.target.value })}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm dark:border-[#12357F] dark:bg-[#020B21] dark:text-white"
              />
            </label>

            <div>
              <span className="text-xs font-medium text-slate-600 dark:text-slate-300">Theme</span>
              <div className="mt-1.5 grid grid-cols-3 gap-2 rounded-xl bg-slate-100 p-1 dark:bg-[#020B21]">
                {([
                  ['system', 'System', Monitor],
                  ['light', 'Light', Sun],
                  ['dark', 'Dark', Moon],
                ] as const).map(([mode, label, Icon]) => (
                  <button
                    key={mode}
                    type="button"
                    onClick={() => onUpdateSettings({ themeMode: mode as ThemeMode })}
                    className={`flex items-center justify-center gap-1.5 rounded-lg py-2 text-xs font-semibold ${
                      settings.themeMode === mode
                        ? 'bg-[#002168] text-white dark:bg-[#00CCFE] dark:text-[#020B21]'
                        : 'text-slate-600 dark:text-slate-400'
                    }`}
                  >
                    <Icon className="h-3.5 w-3.5" />
                    {label}
                  </button>
                ))}
              </div>
            </div>

            <div className="flex items-center justify-between">
              <span className="text-xs font-medium text-slate-600 dark:text-slate-300">
                24-Hour LED Clock
              </span>
              <input
                type="checkbox"
                checked={settings.use24hClock}
                onChange={(e) => onUpdateSettings({ use24hClock: e.target.checked })}
                className="h-4 w-4 accent-[#002168] dark:accent-[#00CCFE]"
              />
            </div>
          </div>
        </div>

        {/* Firebase RTDB Status */}
        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
          <div className="flex items-center gap-2">
            <Cloud className="h-5 w-5 text-[#00769C] dark:text-[#00CCFE]" />
            <h3 className="font-display text-base font-bold text-[#002168] dark:text-white">
              Firebase RTDB & Vercel Setup
            </h3>
          </div>
          <div className="mt-3 space-y-2 text-xs">
            <StatusRow label="VITE_FIREBASE_RTDB_URL" ok={isFirebaseRtdbConfigured} />
            <StatusRow label="VITE_FIREBASE_WEB_API_KEY" ok={isFirebaseAuthConfigured} />
          </div>
          <p className="mt-3 text-[11px] leading-relaxed text-slate-500 dark:text-slate-400">
            Configure both variables in <strong>Vercel → Project Settings → Environment Variables</strong>{' '}
            and paste <code>docs/firebase_rtdb_rules.json</code> into Firebase Console → Realtime
            Database → Rules.
          </p>
        </div>
      </div>

      {/* Project Attribution & Hardware Specs */}
      <div className="space-y-5">
        <div className="rounded-2xl border border-[#12357F] bg-gradient-to-br from-[#002168] via-[#041436] to-[#020B21] p-6 text-white shadow-lg">
          <div className="flex items-center gap-2 text-[#00CCFE]">
            <GraduationCap className="h-5 w-5" />
            <span className="text-xs font-bold uppercase tracking-wider">Project Attribution</span>
          </div>
          <h3 className="mt-2 font-display text-xl font-bold">{HARDWARE_SPECS.projectTitle}</h3>
          <dl className="mt-4 space-y-2.5 text-xs">
            <MetaRow label="Author" value={HARDWARE_SPECS.author} />
            <MetaRow label="Department" value={HARDWARE_SPECS.department} />
            <MetaRow label="Institution" value={HARDWARE_SPECS.institution} />
            <MetaRow label="State / Year" value={`${HARDWARE_SPECS.state} • ${HARDWARE_SPECS.year}`} />
          </dl>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
          <div className="flex items-center gap-2">
            <Cpu className="h-5 w-5 text-[#00769C] dark:text-[#00CCFE]" />
            <h3 className="font-display text-base font-bold text-[#002168] dark:text-white">
              Hardware Specifications
            </h3>
          </div>
          <dl className="mt-3 divide-y divide-slate-100 text-xs dark:divide-[#12357F]/60">
            <SpecRow label="Enclosure" value={HARDWARE_SPECS.dimensions} />
            <SpecRow label="Controller" value={HARDWARE_SPECS.mcu} />
            <SpecRow label="Display Panels" value={HARDWARE_SPECS.display} />
            <SpecRow label="Connectivity" value={HARDWARE_SPECS.connectivity} />
            <SpecRow label="Power Supply" value={HARDWARE_SPECS.power} />
          </dl>
        </div>
      </div>
    </div>
  );
}

function StatusRow({ label, ok }: { label: string; ok: boolean }) {
  return (
    <div className="flex items-center justify-between rounded-lg bg-slate-50 px-3 py-2 dark:bg-[#071B47]">
      <code className="text-[11px] font-medium">{label}</code>
      <span
        className={`rounded-full px-2 py-0.5 text-[10px] font-bold uppercase ${
          ok
            ? 'bg-emerald-100 text-emerald-700 dark:bg-emerald-500/20 dark:text-emerald-300'
            : 'bg-amber-100 text-amber-700 dark:bg-amber-500/20 dark:text-amber-300'
        }`}
      >
        {ok ? 'Set' : 'Missing'}
      </span>
    </div>
  );
}

function MetaRow({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex flex-col sm:flex-row sm:justify-between gap-0.5 border-b border-white/10 pb-2 last:border-b-0 last:pb-0">
      <dt className="text-slate-300">{label}</dt>
      <dd className="font-semibold text-white sm:text-right">{value}</dd>
    </div>
  );
}

function SpecRow({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex flex-col sm:flex-row sm:justify-between gap-0.5 py-2.5">
      <dt className="text-slate-500 dark:text-slate-400">{label}</dt>
      <dd className="font-medium text-slate-900 dark:text-white sm:text-right">{value}</dd>
    </div>
  );
}
