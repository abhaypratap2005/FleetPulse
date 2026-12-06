import { useEffect, useState } from 'react';

export const DEFAULT_FRESHNESS_SECONDS = 120;

export function computeFreshness(
  observedAt,
  nowMs,
  thresholdSeconds = DEFAULT_FRESHNESS_SECONDS
) {
  if (!observedAt) {
    return { isFresh: false, ageSeconds: Infinity, label: 'No telemetry' };
  }
  const ts = Date.parse(observedAt);
  if (Number.isNaN(ts)) {
    return { isFresh: false, ageSeconds: Infinity, label: 'Unknown' };
  }
  const ageSeconds = Math.max(0, Math.floor((nowMs - ts) / 1000));
  const isFresh = ageSeconds <= thresholdSeconds;
  if (ageSeconds < 60) {
    return { isFresh, ageSeconds, label: `${ageSeconds}s ago` };
  }
  const mins = Math.floor(ageSeconds / 60);
  const secs = ageSeconds % 60;
  return { isFresh, ageSeconds, label: `${mins}m ${secs}s ago` };
}

export function useNowTick(intervalMs = 1000) {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const id = window.setInterval(() => setNow(Date.now()), intervalMs);
    return () => window.clearInterval(id);
  }, [intervalMs]);
  return now;
}
