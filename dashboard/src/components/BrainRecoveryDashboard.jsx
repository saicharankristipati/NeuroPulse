function clamp(n, min, max) {
  return Math.max(min, Math.min(max, n));
}

function calcRecoveryScore(recent) {
  if (!recent || recent.length === 0) return 0;
  let score = 0;

  // Pain trending down: up to +20
  const painPoints = recent.filter((c) => c.painScore != null);
  if (painPoints.length >= 2) {
    const first = painPoints[painPoints.length - 1].painScore;
    const last = painPoints[0].painScore;
    if (last < first) score += 20;
    else if (last === first) score += 10;
  } else {
    score += 10;
  }

  // Mood: up to +25 (each GOOD = ~3, scaled by sample)
  const goodMoods = recent.filter((c) => c.mood === "GOOD").length;
  score += clamp(goodMoods * 4, 0, 25);

  // Medication adherence: up to +30
  const noMissed = recent.filter(
    (c) => !c.flags || !String(c.flags).toLowerCase().includes("missed_meds")
  ).length;
  score += Math.round((noMissed / recent.length) * 30);

  // Low risk days: up to +25
  const lowRiskDays = recent.filter((c) => c.riskLevel === "LOW").length;
  score += Math.round((lowRiskDays / recent.length) * 25);

  return clamp(Math.round(score), 0, 100);
}

function trendArrow(recent) {
  if (!recent || recent.length < 2) return "→";
  const order = { HIGH: 3, MEDIUM: 2, LOW: 1 };
  const newer = order[recent[0]?.riskLevel] || 0;
  const older = order[recent[recent.length - 1]?.riskLevel] || 0;
  if (older > newer) return "↘️";
  if (older < newer) return "↗️";
  return "→";
}

function painTrendLabel(recent) {
  const painPoints = recent.filter((c) => c.painScore != null);
  if (painPoints.length === 0) return "—";
  const first = painPoints[painPoints.length - 1].painScore;
  const last = painPoints[0].painScore;
  if (painPoints.length < 2) return `${last}`;
  return `${first} → ${last}${last < first ? " ✅" : last === first ? "" : " ⚠️"}`;
}

export default function BrainRecoveryDashboard({ checkIns = [] }) {
  const recent = checkIns.slice(0, 7);
  const score = calcRecoveryScore(recent);

  const goodMoodDays = recent.filter((c) => c.mood === "GOOD").length;
  const adherencePct =
    recent.length === 0
      ? 0
      : Math.round(
          (recent.filter(
            (c) => !c.flags || !String(c.flags).toLowerCase().includes("missed_meds")
          ).length /
            recent.length) *
            100
        );

  const scoreColor =
    score >= 70 ? "text-risk-low" : score >= 40 ? "text-risk-medium" : "text-risk-high";

  const banner =
    score >= 70
      ? "💪 You're doing GREAT! Keep it up!"
      : score >= 40
      ? "🌱 Steady progress — keep going."
      : "❤️ Tough days — your team is here for you.";

  return (
    <div className="rounded-xl border-2 border-teal-light/60 bg-surface p-4 sm:p-5">
      <div className="flex items-center gap-2">
        <span className="text-lg">🧠</span>
        <h3 className="text-sm font-semibold uppercase tracking-wide text-teal-light">
          Brain Recovery Dashboard
        </h3>
      </div>

      <div className={["mt-2 text-5xl font-bold", scoreColor].join(" ")}>{score}%</div>
      <div className="text-xs text-muted">Recovery Progress (Last {recent.length || 0} days)</div>

      <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
        <Tile label="Pain Trend" value={painTrendLabel(recent)} />
        <Tile
          label="Risk Trajectory"
          value={`${trendArrow(recent)} ${recent[0]?.riskLevel || "—"}`}
        />
        <Tile label="Mood Stability" value={`${goodMoodDays}/${recent.length || 0} good`} />
        <Tile label="Med Adherence" value={`${adherencePct}%`} />
      </div>

      <div className="mt-4 rounded-lg bg-teal-light/15 px-3 py-2 text-sm font-medium text-teal-light ring-1 ring-teal-light/30">
        {banner}
      </div>
    </div>
  );
}

function Tile({ label, value }) {
  return (
    <div className="rounded-lg border border-border bg-bg/50 px-3 py-2">
      <div className="text-[11px] uppercase tracking-wide text-muted">{label}</div>
      <div className="mt-1 text-sm font-semibold text-text">{value}</div>
    </div>
  );
}
