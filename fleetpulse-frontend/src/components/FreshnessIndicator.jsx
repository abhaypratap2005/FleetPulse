import { computeFreshness } from '../hooks/useFreshness';

export function FreshnessIndicator({
  observedAt,
  nowMs,
  thresholdSeconds,
}) {
  const state = computeFreshness(observedAt, nowMs, thresholdSeconds);
  const badgeClass = !observedAt
    ? 'badge badge-muted'
    : state.isFresh
      ? 'badge badge-fresh'
      : 'badge badge-stale';

  return (
    <span
      className={badgeClass}
      title={observedAt ? `Observed at ${observedAt}` : 'No telemetry'}
    >
      <span className="dot" />
      {state.isFresh ? 'Fresh' : observedAt ? 'Stale' : 'Offline'} · {state.label}
    </span>
  );
}
