import { useState, type FormEvent } from 'react';
import { Monitor, Lock, Mail, User, ArrowRight, ShieldCheck, AlertCircle } from 'lucide-react';
import { HARDWARE_SPECS, type AuthSession } from '../types';
import {
  DEFAULT_ORG_ID,
  firebaseResetPassword,
  firebaseSignIn,
  firebaseSignUp,
  isFirebaseAuthConfigured,
  isFirebaseRtdbConfigured,
} from '../lib/firebaseRtdb';

interface AuthViewProps {
  onAuthenticated: (session: AuthSession) => void;
}

type AuthMode = 'login' | 'register' | 'forgot';

export function AuthView({ onAuthenticated }: AuthViewProps) {
  const [mode, setMode] = useState<AuthMode>('login');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const cloudReady = isFirebaseAuthConfigured && isFirebaseRtdbConfigured;

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setNotice(null);
    if (!email.trim()) {
      setError('Please enter your email address.');
      return;
    }
    setLoading(true);
    try {
      if (mode === 'forgot') {
        await firebaseResetPassword(email.trim());
        setNotice('Password reset link sent to your email address.');
        setMode('login');
      } else if (mode === 'register') {
        if (!fullName.trim()) throw new Error('Please enter your full name.');
        if (password.length < 6) throw new Error('Password must be at least 6 characters.');
        const res = await firebaseSignUp(email.trim(), password, fullName.trim());
        onAuthenticated({
          uid: res.uid,
          email: res.email,
          fullName: res.displayName || fullName.trim(),
          role: 'org_owner',
          orgId: DEFAULT_ORG_ID,
          idToken: res.idToken,
          isSandbox: false,
        });
      } else {
        const res = await firebaseSignIn(email.trim(), password);
        onAuthenticated({
          uid: res.uid,
          email: res.email,
          fullName: res.displayName || res.email.split('@')[0],
          role: 'org_owner',
          orgId: DEFAULT_ORG_ID,
          idToken: res.idToken,
          isSandbox: false,
        });
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Authentication failed.');
    } finally {
      setLoading(false);
    }
  }

  function handleSandbox() {
    onAuthenticated({
      uid: 'local-operator',
      email: 'operator@local.workspace',
      fullName: 'Local Operator',
      role: 'org_owner',
      orgId: DEFAULT_ORG_ID,
      idToken: null,
      isSandbox: true,
    });
  }

  return (
    <div className="min-h-screen bg-[#020B21] text-white flex flex-col lg:flex-row">
      {/* Left Brand Panel */}
      <div className="relative flex flex-col justify-between bg-gradient-to-br from-[#002168] via-[#041436] to-[#020B21] p-8 lg:w-1/2 lg:p-14 border-b lg:border-b-0 lg:border-r border-[#12357F]">
        <div className="flex items-center gap-3">
          <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-[#00CCFE]/15 ring-1 ring-[#00CCFE]/40">
            <Monitor className="h-6 w-6 text-[#00CCFE]" />
          </div>
          <div>
            <div className="font-display text-lg font-bold tracking-tight">FX Display Board</div>
            <div className="text-xs text-[#00CCFE]">Web Management Console</div>
          </div>
        </div>

        <div className="my-10 space-y-5 lg:my-0">
          <span className="inline-flex items-center gap-2 rounded-full border border-[#00CCFE]/30 bg-[#00CCFE]/10 px-3 py-1 text-xs font-medium text-[#00CCFE]">
            <ShieldCheck className="h-3.5 w-3.5" />
            {cloudReady ? 'Firebase RTDB Connected' : 'Local Browser Workspace Available'}
          </span>
          <h1 className="font-display text-3xl font-bold leading-tight sm:text-4xl lg:text-5xl">
            {HARDWARE_SPECS.projectTitle}
          </h1>
          <p className="max-w-lg text-sm leading-relaxed text-slate-300 sm:text-base">
            Configure Naira exchange rates, preview your 600 × 900 × 50 mm LED matrix panels in
            real time, manage ESP32/Arduino hardware zones, and sync securely via Firebase Realtime
            Database.
          </p>

          <div className="grid grid-cols-2 gap-3 pt-2 max-w-md text-xs">
            <div className="rounded-xl border border-[#12357F] bg-[#041436]/70 p-3">
              <div className="text-[#00CCFE] font-semibold">Enclosure</div>
              <div className="mt-0.5 text-slate-200 font-mono-nums">600 × 900 × 50 mm</div>
            </div>
            <div className="rounded-xl border border-[#12357F] bg-[#041436]/70 p-3">
              <div className="text-[#00CCFE] font-semibold">Power Architecture</div>
              <div className="mt-0.5 text-slate-200">12V DC + 5V Reg + Backup</div>
            </div>
          </div>
        </div>

        <div className="text-xs text-slate-400 space-y-0.5">
          <div className="font-medium text-slate-200">{HARDWARE_SPECS.author}</div>
          <div>
            {HARDWARE_SPECS.department} • {HARDWARE_SPECS.institution}, {HARDWARE_SPECS.state} (
            {HARDWARE_SPECS.year})
          </div>
        </div>
      </div>

      {/* Right Auth Form */}
      <div className="flex flex-1 items-center justify-center p-6 sm:p-10">
        <div className="w-full max-w-md space-y-6 rounded-2xl border border-[#12357F] bg-[#041436] p-6 sm:p-8 shadow-2xl">
          <div className="flex rounded-xl bg-[#020B21] p-1 ring-1 ring-[#12357F]">
            {(['login', 'register', 'forgot'] as AuthMode[]).map((m) => (
              <button
                key={m}
                type="button"
                onClick={() => {
                  setMode(m);
                  setError(null);
                  setNotice(null);
                }}
                className={`flex-1 rounded-lg py-2 text-xs font-semibold capitalize transition ${
                  mode === m
                    ? 'bg-[#00CCFE] text-[#020B21]'
                    : 'text-slate-400 hover:text-white'
                }`}
              >
                {m === 'forgot' ? 'Reset' : m === 'register' ? 'Sign Up' : 'Sign In'}
              </button>
            ))}
          </div>

          {!cloudReady && (
            <div className="flex gap-2.5 rounded-xl border border-amber-400/30 bg-amber-500/10 p-3 text-xs text-amber-200">
              <AlertCircle className="h-4 w-4 shrink-0 text-amber-300 mt-0.5" />
              <div>
                Firebase env vars are not set yet. You can continue immediately in your local
                browser workspace, then add <code className="text-white">VITE_FIREBASE_RTDB_URL</code>{' '}
                and <code className="text-white">VITE_FIREBASE_WEB_API_KEY</code> in Vercel for
                cloud sync.
              </div>
            </div>
          )}

          {error && (
            <div className="rounded-xl border border-rose-500/40 bg-rose-500/10 px-3 py-2.5 text-xs text-rose-200">
              {error}
            </div>
          )}
          {notice && (
            <div className="rounded-xl border border-emerald-500/40 bg-emerald-500/10 px-3 py-2.5 text-xs text-emerald-200">
              {notice}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            {mode === 'register' && (
              <label className="block space-y-1.5">
                <span className="text-xs font-medium text-slate-300">Full Name</span>
                <div className="relative">
                  <User className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                  <input
                    type="text"
                    value={fullName}
                    onChange={(e) => setFullName(e.target.value)}
                    placeholder="e.g. Saudat Bello Adamu"
                    className="w-full rounded-xl border border-[#12357F] bg-[#020B21] py-2.5 pl-10 pr-3 text-sm text-white placeholder-slate-500 focus:border-[#00CCFE] focus:outline-none"
                  />
                </div>
              </label>
            )}

            <label className="block space-y-1.5">
              <span className="text-xs font-medium text-slate-300">Email Address</span>
              <div className="relative">
                <Mail className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <input
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="operator@institution.edu.ng"
                  className="w-full rounded-xl border border-[#12357F] bg-[#020B21] py-2.5 pl-10 pr-3 text-sm text-white placeholder-slate-500 focus:border-[#00CCFE] focus:outline-none"
                />
              </div>
            </label>

            {mode !== 'forgot' && (
              <label className="block space-y-1.5">
                <span className="text-xs font-medium text-slate-300">Password</span>
                <div className="relative">
                  <Lock className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                  <input
                    type="password"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="••••••••"
                    className="w-full rounded-xl border border-[#12357F] bg-[#020B21] py-2.5 pl-10 pr-3 text-sm text-white placeholder-slate-500 focus:border-[#00CCFE] focus:outline-none"
                  />
                </div>
              </label>
            )}

            <button
              type="submit"
              disabled={loading || !cloudReady}
              className="flex w-full items-center justify-center gap-2 rounded-xl bg-[#00CCFE] py-2.5 text-sm font-bold text-[#020B21] transition hover:bg-[#33d6ff] disabled:opacity-45"
            >
              {loading
                ? 'Please wait…'
                : mode === 'register'
                ? 'Create Firebase Account'
                : mode === 'forgot'
                ? 'Send Password Reset'
                : 'Sign In with Firebase'}
              <ArrowRight className="h-4 w-4" />
            </button>
          </form>

          <div className="relative py-1">
            <div className="absolute inset-0 flex items-center">
              <div className="w-full border-t border-[#12357F]" />
            </div>
            <div className="relative flex justify-center text-[11px] uppercase tracking-wider">
              <span className="bg-[#041436] px-2 text-slate-400">Or</span>
            </div>
          </div>

          <button
            type="button"
            onClick={handleSandbox}
            className="w-full rounded-xl border border-[#1C4599] bg-[#071B47] py-2.5 text-sm font-semibold text-white transition hover:border-[#00CCFE] hover:text-[#00CCFE]"
          >
            Continue in Local Browser Workspace
          </button>
        </div>
      </div>
    </div>
  );
}
