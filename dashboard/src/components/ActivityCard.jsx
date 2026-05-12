import { useCallback, useEffect, useState } from "react";
import { api, formatRelative } from "../api";

const OAUTH_LOGIN = "http://localhost:8080/oauth/google/login";

export default function ActivityCard({ patientId }) {
  const [activity, setActivity] = useState(null);
  const [loading, setLoading] = useState(true);
  const [syncing, setSyncing] = useState(false);
  const [loadError, setLoadError] = useState(null);
  const [syncError, setSyncError] = useState(null);
  const [statusMsg, setStatusMsg] = useState(null);

  const load = useCallback(async () => {
    try {
      setLoading(true);
      const data = await api.getActivity(patientId);
      setActivity(data);
      setLoadError(null);
    } catch (err) {
      setLoadError(err.message || "Failed to load activity");
    } finally {
      setLoading(false);
    }
  }, [patientId]);

  useEffect(() => { load(); }, [load]);

  // Refresh once after the OAuth callback redirects back with ?fitConnected=ok.
  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    if (params.get("fitConnected") === "ok") {
      load();
      params.delete("fitConnected");
      const newUrl = window.location.pathname
        + (params.toString() ? `?${params}` : "")
        + window.location.hash;
      window.history.replaceState({}, "", newUrl);
    }
  }, [load]);

  const startOAuth = () => {
    window.location.href = `${OAUTH_LOGIN}?patientId=${patientId}`;
  };

  const resync = async () => {
    setSyncing(true);
    setStatusMsg(null);
    setSyncError(null);
    try {
      const res = await api.syncActivity(patientId);
      setStatusMsg(`Synced — ${res.steps ?? 0} steps`);
      await load();
    } catch (err) {
      // 412 = no token / re-consent needed → fall back to OAuth automatically.
      if (err.status === 412) {
        startOAuth();
        return;
      }
      // Try to surface the backend's friendly message instead of the raw API string.
      let friendly = "Sync failed. Tap Reconnect if this persists.";
      try {
        const m = err.message?.match(/\{.*\}$/);
        if (m) {
          const j = JSON.parse(m[0]);
          if (j.message) friendly = j.message;
          if (j.error === "sync_failed" && /403/.test(j.message || "")) {
            friendly = "Google Fit denied access — likely a missing permission. Reconnect to re-grant.";
          }
        }
      } catch { /* ignore */ }
      setSyncError(friendly);
    } finally {
      setSyncing(false);
    }
  };

  if (loading) {
    return (
      <Shell>
        <div className="text-sm text-muted">Loading activity…</div>
      </Shell>
    );
  }

  if (loadError) {
    return (
      <Shell>
        <div className="text-sm text-risk-high">Activity error: {loadError}</div>
      </Shell>
    );
  }

  const isConnected = !!activity?.connected;
  const hasData = activity?.status === "ok";

  // -------- Not connected: prominent CTA --------
  if (!isConnected) {
    return (
      <Shell>
        <Header subtitle="Stream live steps, heart rate, distance, calories from a Fossil watch, Wear OS device, or just the patient's phone." />
        <div className="mt-3 flex flex-wrap items-center justify-between gap-3">
          <div className="text-xs text-muted">
            One-time consent — we only read fitness data, never write.
          </div>
          <button
            onClick={startOAuth}
            className="rounded-lg bg-gradient-to-r from-teal-light to-emerald-400 px-4 py-2 text-xs font-semibold text-bg shadow-sm hover:opacity-90"
          >
            Connect Google Fit
          </button>
        </div>
      </Shell>
    );
  }

  // -------- Connected but no sample yet --------
  if (!hasData) {
    return (
      <Shell>
        <Header
          rightSlot={
            <ResyncButton onClick={resync} syncing={syncing} compact />
          }
        />
        <div className="mt-2 text-xs text-muted">
          Connected to Google Fit — auto-sync runs every couple of minutes, or
          tap Re-sync to pull right now.
        </div>
        {syncError && <ErrorBanner message={syncError} onRetry={startOAuth} />}
        {statusMsg && <StatusLine message={statusMsg} />}
      </Shell>
    );
  }

  // -------- Connected + we have today's data --------
  const tiles = [
    {
      label: "Steps",
      icon: "👟",
      value: fmtNumber(activity.steps),
      accent: "from-teal-light/20 to-teal-light/5",
    },
    {
      label: "Heart rate",
      icon: "❤️",
      value: activity.heart_rate ? `${activity.heart_rate}` : "—",
      unit: activity.heart_rate ? "bpm" : null,
      accent: "from-rose-400/20 to-rose-400/5",
    },
    {
      label: "Distance",
      icon: "📍",
      value: activity.distance_km != null ? activity.distance_km.toFixed(2) : "—",
      unit: activity.distance_km != null ? "km" : null,
      accent: "from-sky-400/20 to-sky-400/5",
    },
    {
      label: "Active",
      icon: "⚡",
      value: activity.active_minutes != null ? `${activity.active_minutes}` : "—",
      unit: activity.active_minutes != null ? "min" : null,
      accent: "from-amber-400/20 to-amber-400/5",
    },
  ];

  const freshness = freshnessOf(activity.synced_at);
  // "Most metrics empty" → almost certainly partial-permission grant. Hint at it.
  const filledCount = [activity.steps, activity.heart_rate, activity.distance_km,
                       activity.active_minutes, activity.calories_burned]
                      .filter((v) => v != null && v !== 0).length;
  const looksLikePartialGrant = filledCount <= 1;

  return (
    <Shell>
      <Header
        freshness={freshness}
        rightSlot={<ResyncButton onClick={resync} syncing={syncing} compact />}
      />

      <div className="mt-3 grid grid-cols-2 gap-2 sm:grid-cols-4">
        {tiles.map((t) => (
          <Tile key={t.label} {...t} />
        ))}
      </div>

      <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-border pt-2 text-[11px] text-muted">
        <span className="flex items-center gap-2">
          {activity.calories_burned != null && activity.calories_burned > 0 && (
            <span className="rounded-md bg-bg px-2 py-0.5">
              🔥 {activity.calories_burned} kcal
            </span>
          )}
          <span>Last synced {formatRelative(activity.synced_at)}</span>
        </span>
        <button
          onClick={startOAuth}
          className="text-[11px] text-muted underline-offset-2 hover:text-teal-light hover:underline"
          title="Re-grant Google Fit permissions"
        >
          Reconnect Google Fit
        </button>
      </div>

      {statusMsg && <StatusLine message={statusMsg} />}

      {syncError && <ErrorBanner message={syncError} onRetry={startOAuth} />}

      {!syncError && looksLikePartialGrant && (
        <PermissionHint onReconnect={startOAuth} />
      )}
    </Shell>
  );
}

// -------------------- presentational subcomponents --------------------

function Shell({ children }) {
  return (
    <div className="rounded-2xl border border-border bg-gradient-to-br from-surface to-bg px-4 py-3 shadow-sm">
      {children}
    </div>
  );
}

function Header({ subtitle, rightSlot, freshness }) {
  return (
    <div className="flex flex-wrap items-start justify-between gap-2">
      <div>
        <h3 className="flex items-center gap-2 text-sm font-semibold text-teal-light">
          <span aria-hidden>⌚</span> Wearable activity
          {freshness && <FreshnessBadge level={freshness.level} label={freshness.label} />}
        </h3>
        {subtitle && (
          <p className="mt-0.5 max-w-prose text-xs text-muted">{subtitle}</p>
        )}
      </div>
      {rightSlot}
    </div>
  );
}

function FreshnessBadge({ level, label }) {
  const styles = {
    live:  "bg-teal-light/15 text-teal-light",
    recent:"bg-sky-400/15 text-sky-300",
    stale: "bg-amber-400/15 text-amber-300",
    old:   "bg-muted/20 text-muted",
  };
  const dot = {
    live:  "bg-teal-light animate-pulse",
    recent:"bg-sky-300",
    stale: "bg-amber-300",
    old:   "bg-muted",
  };
  return (
    <span className={`ml-1 inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-medium ${styles[level]}`}>
      <span className={`h-1.5 w-1.5 rounded-full ${dot[level]}`} />
      {label}
    </span>
  );
}

function PermissionHint({ onReconnect }) {
  return (
    <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-amber-400/30 bg-amber-400/10 px-3 py-2 text-xs text-amber-200">
      <span>
        Only some metrics are syncing — the patient may not have ticked every
        permission. Reconnect and check all boxes (Activity, Heart rate, Location, Sleep).
      </span>
      <button
        onClick={onReconnect}
        className="rounded-md border border-amber-400/40 px-2 py-0.5 font-semibold hover:bg-amber-400/20"
      >
        Reconnect
      </button>
    </div>
  );
}

function freshnessOf(syncedAtIso) {
  if (!syncedAtIso) return { level: "old", label: "no data" };
  const ageMin = (Date.now() - new Date(syncedAtIso).getTime()) / 60000;
  if (ageMin < 5)   return { level: "live",   label: "live" };
  if (ageMin < 30)  return { level: "recent", label: "recent" };
  if (ageMin < 180) return { level: "stale",  label: "stale" };
  return { level: "old", label: "stale" };
}

function Tile({ label, icon, value, unit, accent }) {
  return (
    <div
      className={`rounded-xl border border-border bg-gradient-to-br ${accent} px-3 py-2.5`}
    >
      <div className="flex items-center justify-between">
        <span className="text-[10px] font-medium uppercase tracking-wide text-muted">
          {label}
        </span>
        <span aria-hidden className="text-sm">
          {icon}
        </span>
      </div>
      <div className="mt-1 flex items-baseline gap-1">
        <span className="text-2xl font-semibold leading-none text-text">{value}</span>
        {unit && <span className="text-xs text-muted">{unit}</span>}
      </div>
    </div>
  );
}

function ResyncButton({ onClick, syncing, compact }) {
  return (
    <button
      onClick={onClick}
      disabled={syncing}
      title="Pull latest from Google Fit using stored token"
      className={
        compact
          ? "rounded-lg border border-border bg-bg px-2.5 py-1 text-xs text-muted hover:text-teal-light hover:border-teal-light/40 disabled:opacity-60"
          : "rounded-lg bg-teal-light px-3 py-1.5 text-xs font-semibold text-bg hover:opacity-90 disabled:opacity-60"
      }
    >
      {syncing ? "Syncing…" : "↻ Re-sync"}
    </button>
  );
}

function ErrorBanner({ message, onRetry }) {
  return (
    <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-risk-high/30 bg-risk-high/10 px-3 py-2 text-xs text-risk-high">
      <span>⚠ {message}</span>
      <button
        onClick={onRetry}
        className="rounded-md border border-risk-high/40 px-2 py-0.5 font-semibold hover:bg-risk-high/20"
      >
        Reconnect
      </button>
    </div>
  );
}

function StatusLine({ message }) {
  return <div className="mt-2 text-[11px] text-teal-light">{message}</div>;
}

function fmtNumber(v) {
  if (v == null) return "—";
  try { return v.toLocaleString(); } catch { return String(v); }
}
