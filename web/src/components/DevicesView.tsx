import { useEffect, useState, type FormEvent } from 'react';
import {
  Cpu,
  Plus,
  Trash2,
  Power,
  Sun,
  RotateCw,
  Send,
  Save,
} from 'lucide-react';
import { type DeviceRecord, type DisplayZone } from '../types';
import {
  buildDefaultZones,
  normalizeOrientation,
  validateGpioPins,
  validateZoneRanges,
} from '../lib/calculator';

interface DevicesViewProps {
  devices: DeviceRecord[];
  selectedDevice: DeviceRecord | null;
  isSimulator: boolean;
  onSelectDevice: (id: string) => void;
  onAddDevice: (device: DeviceRecord) => void;
  onUpdateDevice: (device: DeviceRecord, auditEvent: string, note?: string) => void;
  onDeleteDevice: (id: string) => void;
  onPushDevice: (device: DeviceRecord) => void;
}

export function DevicesView({
  devices,
  selectedDevice,
  isSimulator,
  onSelectDevice,
  onAddDevice,
  onUpdateDevice,
  onDeleteDevice,
  onPushDevice,
}: DevicesViewProps) {
  const [showAdd, setShowAdd] = useState(false);
  const [name, setName] = useState('');
  const [uid, setUid] = useState('');
  const [localIp, setLocalIp] = useState('');
  const [groupName, setGroupName] = useState('Main Floor');
  const [location, setLocation] = useState('');
  const [modules, setModules] = useState(24);
  const [error, setError] = useState<string | null>(null);

  const [pinData, setPinData] = useState<number>(selectedDevice?.dataPin ?? 23);
  const [pinClk, setPinClk] = useState<number>(selectedDevice?.clkPin ?? 18);
  const [pinCs, setPinCs] = useState<number>(selectedDevice?.csPin ?? 5);
  const [pinError, setPinError] = useState<string | null>(null);
  const [zoneError, setZoneError] = useState<string | null>(null);

  useEffect(() => {
    if (selectedDevice) {
      setPinData(selectedDevice.dataPin);
      setPinClk(selectedDevice.clkPin);
      setPinCs(selectedDevice.csPin);
    }
  }, [selectedDevice?.id, selectedDevice?.dataPin, selectedDevice?.clkPin, selectedDevice?.csPin]);

  function handleRegister(e: FormEvent) {
    e.preventDefault();
    setError(null);
    if (!name.trim() || !uid.trim()) {
      setError('Board name and unique Device UID are required.');
      return;
    }
    const totalModules = Math.max(4, Math.min(64, Number(modules) || 24));
    const device: DeviceRecord = {
      id: crypto.randomUUID(),
      deviceUid: uid.trim().toUpperCase(),
      name: name.trim(),
      localIp: localIp.trim(),
      groupName: groupName.trim() || 'Main Floor',
      locationLabel: location.trim(),
      totalModules,
      dataPin: 23,
      clkPin: 18,
      csPin: 5,
      brightness: 10,
      powerOn: true,
      use24hClock: true,
      timezone: 'Africa/Lagos',
      firmwareVersion: isSimulator ? 'SIM-1.0.0' : 'Pending',
      status: isSimulator ? 'online' : 'offline',
      wifiRssi: isSimulator ? -54 : undefined,
      lastHeartbeatMs: isSimulator ? Date.now() : undefined,
      isSimulator,
      zones: buildDefaultZones(totalModules),
    };
    onAddDevice(device);
    setName('');
    setUid('');
    setLocalIp('');
    setLocation('');
    setShowAdd(false);
  }

  function selectAndSyncPins(d: DeviceRecord) {
    onSelectDevice(d.id);
    setPinData(d.dataPin);
    setPinClk(d.clkPin);
    setPinCs(d.csPin);
    setPinError(null);
    setZoneError(null);
  }

  function handleSavePins() {
    if (!selectedDevice) return;
    const err = validateGpioPins(pinData, pinClk, pinCs);
    if (err) {
      setPinError(err);
      return;
    }
    setPinError(null);
    onUpdateDevice(
      { ...selectedDevice, dataPin: pinData, clkPin: pinClk, csPin: pinCs },
      'HARDWARE_PINS_UPDATED',
      `DATA=${pinData}, CLK=${pinClk}, CS=${pinCs}`
    );
  }

  function updateZone(zone: DisplayZone, patch: Partial<DisplayZone>) {
    if (!selectedDevice) return;
    const merged = { ...zone, ...patch };
    const norm = normalizeOrientation(merged.rotation, merged.flipHorizontal, merged.flipVertical);
    const updatedZones = selectedDevice.zones.map((z) =>
      z.id === zone.id ? { ...merged, ...norm } : z
    );
    const err = validateZoneRanges(updatedZones, selectedDevice.totalModules);
    if (err) {
      setZoneError(err);
      return;
    }
    setZoneError(null);
    onUpdateDevice(
      { ...selectedDevice, zones: updatedZones },
      'ZONES_UPDATED',
      `${zone.currencyCode} (${zone.rateType.toUpperCase()})`
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="font-display text-lg font-bold text-[#002168] dark:text-white">
            {isSimulator ? 'Simulator Display Boards' : 'Registered ESP32 Display Boards'}
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Configure MAX7219 FC-16 module zones, 180° orientation, brightness, power, and GPIO pins.
          </p>
        </div>
        <button
          type="button"
          onClick={() => setShowAdd((s) => !s)}
          className="inline-flex items-center gap-2 rounded-xl bg-[#002168] px-4 py-2 text-xs font-semibold text-white transition hover:bg-[#0a3085] dark:bg-[#00CCFE] dark:text-[#020B21]"
        >
          <Plus className="h-4 w-4" />
          {isSimulator ? 'New Simulator Board' : 'Register ESP32 Board'}
        </button>
      </div>

      {/* Registration Form */}
      {showAdd && (
        <form
          onSubmit={handleRegister}
          className="rounded-2xl border border-[#00CCFE]/40 bg-white p-5 shadow-sm dark:bg-[#041436]"
        >
          <h3 className="font-display text-base font-bold text-[#002168] dark:text-white">
            {isSimulator ? 'Create Sandbox Simulator Board' : 'Pair Physical ESP32 Controller'}
          </h3>
          {error && (
            <div className="mt-3 rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700 dark:bg-rose-500/10 dark:text-rose-200">
              {error}
            </div>
          )}
          <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
            <InputField label="Board Name" value={name} onChange={setName} placeholder="Banking Hall Board 1" />
            <InputField label="Device UID" value={uid} onChange={setUid} placeholder="FXDB-ESP32-001" />
            <InputField label="Local IP (optional)" value={localIp} onChange={setLocalIp} placeholder="192.168.1.50" />
            <InputField label="Group" value={groupName} onChange={setGroupName} placeholder="Main Floor" />
            <InputField label="Location" value={location} onChange={setLocation} placeholder="Kazaure Campus" />
            <label className="block space-y-1">
              <span className="text-xs font-medium text-slate-600 dark:text-slate-300">
                MAX7219 Modules
              </span>
              <input
                type="number"
                min={4}
                max={64}
                value={modules}
                onChange={(e) => setModules(Number(e.target.value))}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm font-mono-nums dark:border-[#12357F] dark:bg-[#020B21] dark:text-white"
              />
            </label>
          </div>
          <div className="mt-4 flex gap-2">
            <button
              type="submit"
              className="rounded-xl bg-[#002168] px-4 py-2 text-xs font-semibold text-white dark:bg-[#00CCFE] dark:text-[#020B21]"
            >
              Save Board
            </button>
            <button
              type="button"
              onClick={() => setShowAdd(false)}
              className="rounded-xl border border-slate-300 px-4 py-2 text-xs dark:border-[#12357F]"
            >
              Cancel
            </button>
          </div>
        </form>
      )}

      {/* Board List + Inspector */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        <div className="space-y-3 lg:col-span-5">
          {devices.length === 0 ? (
            <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-500 dark:border-[#12357F] dark:bg-[#041436] dark:text-slate-400">
              <Cpu className="mx-auto mb-2 h-8 w-8 text-[#00769C] dark:text-[#00CCFE]" />
              {isSimulator
                ? 'No simulator boards yet. Click "New Simulator Board" to test LED zones safely.'
                : 'No physical ESP32 boards registered yet. Add your board or switch to Simulator mode.'}
            </div>
          ) : (
            devices.map((d) => {
              const active = selectedDevice?.id === d.id;
              return (
                <button
                  key={d.id}
                  type="button"
                  onClick={() => selectAndSyncPins(d)}
                  className={`w-full rounded-2xl border p-4 text-left transition ${
                    active
                      ? 'border-[#00CCFE] bg-[#EAFBFF] dark:bg-[#052B4D]'
                      : 'border-slate-200 bg-white hover:border-slate-300 dark:border-[#12357F] dark:bg-[#041436]'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-display font-bold text-[#002168] dark:text-white">
                      {d.name}
                    </span>
                    <span
                      className={`rounded-full px-2 py-0.5 text-[10px] font-bold uppercase ${
                        d.status === 'online'
                          ? 'bg-emerald-100 text-emerald-700 dark:bg-emerald-500/20 dark:text-emerald-300'
                          : 'bg-rose-100 text-rose-700 dark:bg-rose-500/20 dark:text-rose-300'
                      }`}
                    >
                      {d.status}
                    </span>
                  </div>
                  <div className="mt-1 font-mono-nums text-xs text-slate-500 dark:text-slate-400">
                    {d.deviceUid} • {d.totalModules} modules • {d.groupName}
                  </div>
                </button>
              );
            })
          )}
        </div>

        {/* Selected Board Controls */}
        <div className="lg:col-span-7">
          {selectedDevice ? (
            <div className="space-y-5 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm dark:border-[#12357F] dark:bg-[#041436]">
              <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-4 dark:border-[#12357F]">
                <div>
                  <h3 className="font-display text-lg font-bold text-[#002168] dark:text-white">
                    {selectedDevice.name}
                  </h3>
                  <div className="font-mono-nums text-xs text-slate-500 dark:text-slate-400">
                    {selectedDevice.deviceUid} • FW: {selectedDevice.firmwareVersion}
                  </div>
                </div>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => onPushDevice(selectedDevice)}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-[#002168] px-3 py-2 text-xs font-semibold text-white dark:bg-[#00CCFE] dark:text-[#020B21]"
                  >
                    <Send className="h-3.5 w-3.5" />
                    Sync Rates
                  </button>
                  <button
                    type="button"
                    onClick={() => onDeleteDevice(selectedDevice.id)}
                    className="rounded-xl border border-rose-200 p-2 text-rose-600 hover:bg-rose-50 dark:border-rose-500/30 dark:text-rose-400 dark:hover:bg-rose-500/10"
                    aria-label="Remove board"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              </div>

              {/* Power & Brightness */}
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div className="flex items-center justify-between rounded-xl border border-slate-200 p-3 dark:border-[#12357F]">
                  <div className="flex items-center gap-2 text-sm font-medium">
                    <Power className="h-4 w-4 text-[#00769C] dark:text-[#00CCFE]" />
                    Display Power
                  </div>
                  <button
                    type="button"
                    onClick={() =>
                      onUpdateDevice(
                        { ...selectedDevice, powerOn: !selectedDevice.powerOn },
                        'SET_POWER',
                        !selectedDevice.powerOn ? 'ON' : 'OFF'
                      )
                    }
                    className={`rounded-full px-3 py-1 text-xs font-bold ${
                      selectedDevice.powerOn
                        ? 'bg-emerald-500 text-white'
                        : 'bg-slate-200 text-slate-700 dark:bg-slate-700 dark:text-slate-200'
                    }`}
                  >
                    {selectedDevice.powerOn ? 'ON' : 'OFF'}
                  </button>
                </div>

                <div className="rounded-xl border border-slate-200 p-3 dark:border-[#12357F]">
                  <div className="flex items-center justify-between text-xs font-medium">
                    <span className="flex items-center gap-1.5">
                      <Sun className="h-4 w-4 text-amber-500" />
                      Brightness
                    </span>
                    <span className="font-mono-nums font-bold">
                      {selectedDevice.brightness} / 15
                    </span>
                  </div>
                  <input
                    type="range"
                    min={0}
                    max={15}
                    value={selectedDevice.brightness}
                    onChange={(e) =>
                      onUpdateDevice(
                        { ...selectedDevice, brightness: Number(e.target.value) },
                        'SET_BRIGHTNESS',
                        `Level ${e.target.value}/15`
                      )
                    }
                    className="brand-slider mt-2 w-full"
                  />
                </div>
              </div>

              {/* GPIO Pin Config */}
              <div className="rounded-xl border border-slate-200 p-4 dark:border-[#12357F]">
                <div className="flex items-center justify-between">
                  <h4 className="font-display text-sm font-bold text-[#002168] dark:text-white">
                    ESP32 SPI GPIO Pins
                  </h4>
                  <button
                    type="button"
                    onClick={handleSavePins}
                    className="inline-flex items-center gap-1 rounded-lg border border-[#002168] px-2.5 py-1 text-[11px] font-semibold text-[#002168] dark:border-[#00CCFE] dark:text-[#00CCFE]"
                  >
                    <Save className="h-3 w-3" />
                    Save Pins
                  </button>
                </div>
                {pinError && (
                  <p className="mt-2 text-xs text-rose-600 dark:text-rose-400">{pinError}</p>
                )}
                <div className="mt-3 grid grid-cols-3 gap-3 text-xs">
                  <PinInput label="DATA (MOSI)" value={pinData} onChange={setPinData} />
                  <PinInput label="CLK (SCK)" value={pinClk} onChange={setPinClk} />
                  <PinInput label="CS (LOAD)" value={pinCs} onChange={setPinCs} />
                </div>
              </div>

              {/* Display Zones */}
              <div>
                <h4 className="font-display text-sm font-bold text-[#002168] dark:text-white">
                  MAX7219 Display Zones
                </h4>
                {zoneError && (
                  <p className="mt-1.5 text-xs text-rose-600 dark:text-rose-400">{zoneError}</p>
                )}
                <div className="mt-2.5 space-y-2">
                  {selectedDevice.zones.map((z) => (
                    <div
                      key={z.id}
                      className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-200 px-3 py-2 text-xs dark:border-[#12357F]"
                    >
                      <div className="flex items-center gap-2">
                        <input
                          type="checkbox"
                          checked={z.enabled}
                          onChange={(e) => updateZone(z, { enabled: e.target.checked })}
                          className="accent-[#002168] dark:accent-[#00CCFE]"
                        />
                        <span className="font-display font-bold text-[#002168] dark:text-white">
                          {z.currencyCode}
                        </span>
                        <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] font-semibold uppercase dark:bg-[#071B47]">
                          {z.rateType}
                        </span>
                        <span className="font-mono-nums text-slate-500 dark:text-slate-400">
                          Mod {z.startModule}–{z.endModule}
                        </span>
                      </div>
                      <button
                        type="button"
                        onClick={() => updateZone(z, { rotation: z.rotation === 0 ? 180 : 0 })}
                        className={`inline-flex items-center gap-1 rounded-lg px-2 py-1 text-[11px] font-semibold transition ${
                          z.rotation === 180
                            ? 'bg-[#00CCFE]/20 text-[#00769C] dark:text-[#00CCFE]'
                            : 'bg-slate-100 text-slate-600 dark:bg-[#071B47] dark:text-slate-300'
                        }`}
                      >
                        <RotateCw className="h-3 w-3" />
                        {z.rotation}°
                      </button>
                    </div>
                  ))}
                </div>
              </div>
            </div>
          ) : (
            <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-10 text-center text-sm text-slate-500 dark:border-[#12357F] dark:bg-[#041436] dark:text-slate-400">
              Select or register a board to inspect its hardware pins, brightness, and zone layout.
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

function InputField({
  label,
  value,
  onChange,
  placeholder,
}: {
  label: string;
  value: string;
  onChange: (v: string) => void;
  placeholder: string;
}) {
  return (
    <label className="block space-y-1">
      <span className="text-xs font-medium text-slate-600 dark:text-slate-300">{label}</span>
      <input
        type="text"
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm dark:border-[#12357F] dark:bg-[#020B21] dark:text-white"
      />
    </label>
  );
}

function PinInput({
  label,
  value,
  onChange,
}: {
  label: string;
  value: number;
  onChange: (v: number) => void;
}) {
  return (
    <label className="block space-y-1">
      <span className="text-[11px] font-medium text-slate-500 dark:text-slate-400">{label}</span>
      <input
        type="number"
        min={0}
        max={39}
        value={value}
        onChange={(e) => onChange(Number(e.target.value))}
        className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 font-mono-nums text-sm dark:border-[#12357F] dark:bg-[#020B21] dark:text-white"
      />
    </label>
  );
}
