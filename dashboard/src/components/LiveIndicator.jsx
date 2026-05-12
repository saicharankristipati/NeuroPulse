import { useEffect, useState } from "react";

function formatAgo(ms) {
  const s = Math.max(0, Math.floor(ms / 1000));
  if (s < 60) return `${s}s ago`;
  const m = Math.floor(s / 60);
  if (m < 60) return `${m}m ago`;
  const h = Math.floor(m / 60);
  return `${h}h ago`;
}

export default function LiveIndicator({ lastUpdated }) {
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    const id = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(id);
  }, []);

  const ago = lastUpdated ? formatAgo(now - lastUpdated) : "—";

  return (
    <div className="fixed bottom-4 right-4 z-20 inline-flex items-center gap-2 rounded-full border border-border bg-surface/90 px-3 py-1.5 text-xs text-muted shadow-lg backdrop-blur">
      <span className="h-2 w-2 rounded-full bg-risk-low animate-pulse-soft" />
      <span className="font-medium text-text">Live</span>
      <span>· Updated {ago}</span>
    </div>
  );
}
