import type { AdjustmentType, AuditEntry, DisplayZone } from '../types';

export function applyMargin(
  baseRate: number,
  type: AdjustmentType,
  marginValue: number,
  decimals: number
): number {
  const raw =
    type === 'percent' ? baseRate * (1 + marginValue / 100) : baseRate + marginValue;
  const clamped = Math.max(0.01, raw);
  const factor = Math.pow(10, Math.max(0, Math.min(4, decimals)));
  return Math.round(clamped * factor) / factor;
}

export function formatLedNumber(value: number): string {
  if (!Number.isFinite(value) || value <= 0) return '----';
  if (value >= 1000) {
    return value.toLocaleString('en-US', { maximumFractionDigits: 0 });
  }
  if (value >= 100) {
    return value % 1 === 0 ? value.toFixed(0) : value.toFixed(1);
  }
  return value.toFixed(2);
}

export function validateZoneRanges(zones: DisplayZone[], totalModules: number): string | null {
  const active = zones.filter((z) => z.enabled);
  const sorted = [...active].sort((a, b) => a.startModule - b.startModule);
  for (let i = 0; i < sorted.length; i++) {
    const z = sorted[i];
    if (z.startModule < 0 || z.endModule >= totalModules) {
      return `Zone ${z.currencyCode} (${z.rateType.toUpperCase()}) exceeds ${totalModules} available modules (0–${totalModules - 1}).`;
    }
    if (z.startModule > z.endModule) {
      return `Zone ${z.currencyCode} start module (${z.startModule}) must be ≤ end module (${z.endModule}).`;
    }
    if (i > 0 && z.startModule <= sorted[i - 1].endModule) {
      const prev = sorted[i - 1];
      return `Overlap between ${prev.currencyCode} (${prev.startModule}–${prev.endModule}) and ${z.currencyCode} (${z.startModule}–${z.endModule}).`;
    }
  }
  return null;
}

export function validateGpioPins(dataPin: number, clkPin: number, csPin: number): string | null {
  const pins = [dataPin, clkPin, csPin];
  if (pins.some((p) => p < 0 || p > 39 || !Number.isInteger(p))) {
    return 'GPIO pins must be integers between 0 and 39.';
  }
  if (new Set(pins).size !== 3) {
    return 'DATA, CLK, and CS pins must be distinct GPIO numbers.';
  }
  const inputOnly = new Set([34, 35, 36, 39]);
  if (pins.some((p) => inputOnly.has(p))) {
    return 'GPIO 34, 35, 36, and 39 on ESP32 are input-only and cannot drive LED panels.';
  }
  return null;
}

export function normalizeOrientation(
  rotation: 0 | 180,
  flipHorizontal: boolean,
  flipVertical: boolean
): Pick<DisplayZone, 'rotation' | 'flipHorizontal' | 'flipVertical'> {
  // 180° rotation is equivalent to flipping both axes — canonicalize so it isn't double-applied
  if (rotation === 180 && flipHorizontal && flipVertical) {
    return { rotation: 180, flipHorizontal: false, flipVertical: false };
  }
  if (rotation === 0 && flipHorizontal && flipVertical) {
    return { rotation: 180, flipHorizontal: false, flipVertical: false };
  }
  return { rotation, flipHorizontal, flipVertical };
}

export function buildDefaultZones(totalModules: number): DisplayZone[] {
  const defs: Array<[string, 'buy' | 'sell', 0 | 180]> = [
    ['USD', 'buy', 0],
    ['USD', 'sell', 0],
    ['GBP', 'buy', 180],
    ['GBP', 'sell', 180],
    ['EUR', 'buy', 0],
    ['EUR', 'sell', 0],
  ];
  const zones: DisplayZone[] = [];
  defs.forEach(([currencyCode, rateType, rot], idx) => {
    const startModule = idx * 4;
    const endModule = startModule + 3;
    if (endModule < totalModules) {
      zones.push({
        id: crypto.randomUUID(),
        zoneIndex: idx,
        currencyCode,
        rateType,
        startModule,
        endModule,
        rotation: rot,
        flipHorizontal: false,
        flipVertical: false,
        enabled: true,
      });
    }
  });
  return zones;
}

export function exportAuditCsv(logs: AuditEntry[]): void {
  const header = [
    'Timestamp',
    'User',
    'Event',
    'Currency',
    'Device',
    'Previous Value',
    'New Value',
    'Result',
    'Note',
  ];
  const escape = (v: string | undefined) => {
    const s = (v ?? '').replace(/"/g, '""');
    return `"${s}"`;
  };
  const rows = logs.map((l) =>
    [
      new Date(l.timestampMs).toISOString(),
      l.userName,
      l.eventType,
      l.currencyCode,
      l.deviceName,
      l.previousValue,
      l.newValue,
      l.result,
      l.note,
    ]
      .map(escape)
      .join(',')
  );
  const csv = [header.join(','), ...rows].join('\n');
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `fx_display_board_audit_${new Date().toISOString().slice(0, 10)}.csv`;
  a.click();
  URL.revokeObjectURL(url);
}
