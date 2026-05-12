function painColor(score) {
  if (score == null) return "rgb(var(--color-muted))";
  if (score >= 7) return "#ef4444";
  if (score >= 4) return "#f59e0b";
  return "#22c55e";
}

export default function PainSparkline({ checkIns = [] }) {
  const recent = checkIns
    .filter((c) => c.painScore !== null && c.painScore !== undefined)
    .slice(0, 7)
    .reverse();

  if (recent.length < 2) {
    return (
      <div className="rounded-xl border border-border bg-surface p-4">
        <p className="text-xs uppercase tracking-wide text-muted">
          📈 Pain Trend (Last 7)
        </p>
        <p className="mt-3 text-sm text-muted">
          Need at least 2 check-ins with pain scores to show a trend.
        </p>
      </div>
    );
  }

  const W = 280;
  const H = 72;
  const PAD_X = 12;
  const PAD_Y = 10;
  const stepX =
    recent.length === 1 ? 0 : (W - PAD_X * 2) / (recent.length - 1);

  const points = recent.map((c, i) => {
    const x = PAD_X + i * stepX;
    const y = PAD_Y + ((10 - c.painScore) / 10) * (H - PAD_Y * 2);
    return { x, y, score: c.painScore };
  });

  const path = points
    .map((p, i) => `${i === 0 ? "M" : "L"}${p.x},${p.y}`)
    .join(" ");

  const first = recent[0].painScore;
  const last = recent[recent.length - 1].painScore;
  const delta = last - first;
  const deltaLabel =
    delta === 0
      ? "→ stable"
      : delta > 0
      ? `↑ +${delta}`
      : `↓ ${delta}`;
  const deltaClass =
    delta === 0
      ? "text-muted"
      : delta > 0
      ? "text-risk-high"
      : "text-risk-low";

  return (
    <div className="rounded-xl border border-border bg-surface p-4">
      <div className="flex items-center justify-between">
        <p className="text-xs uppercase tracking-wide text-muted">
          📈 Pain Trend (Last {recent.length})
        </p>
        <span className={["text-sm font-semibold", deltaClass].join(" ")}>
          {deltaLabel}
        </span>
      </div>
      <svg
        viewBox={`0 0 ${W} ${H}`}
        width="100%"
        height={H}
        className="mt-2"
        preserveAspectRatio="none"
      >
        <path
          d={path}
          fill="none"
          stroke="rgb(var(--color-muted))"
          strokeWidth="1.5"
          strokeLinecap="round"
          strokeLinejoin="round"
          opacity="0.6"
        />
        {points.map((p, i) => (
          <g key={i}>
            <circle cx={p.x} cy={p.y} r="4" fill={painColor(p.score)} />
            <text
              x={p.x}
              y={p.y - 8}
              textAnchor="middle"
              fontSize="10"
              fill="rgb(var(--color-text))"
            >
              {p.score}
            </text>
          </g>
        ))}
      </svg>
    </div>
  );
}
