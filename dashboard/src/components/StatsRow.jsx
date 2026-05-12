const MOOD_STYLE = {
  GOOD: { label: "Good", className: "text-risk-low" },
  OKAY: { label: "Okay", className: "text-risk-mid" },
  POOR: { label: "Poor", className: "text-risk-high" },
};

export default function StatsRow({ latestCheckIn, totalCheckIns }) {
  const pain = latestCheckIn?.painScore;
  const mood = latestCheckIn?.mood;
  const emergency = latestCheckIn?.emergencyFlag;

  return (
    <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
      <StatCard label="Latest Pain" value={pain ?? "—"} />
      <StatCard
        label="Latest Mood"
        value={mood ? MOOD_STYLE[mood]?.label || mood : "—"}
        valueClass={mood ? MOOD_STYLE[mood]?.className : ""}
      />
      <StatCard
        label="Emergency Flag"
        value={emergency ? "🚨 Yes" : "✅ No"}
        valueClass={emergency ? "text-risk-high" : "text-risk-low"}
      />
      <StatCard label="Total Check-ins" value={totalCheckIns} />
    </div>
  );
}

function StatCard({ label, value, valueClass = "" }) {
  return (
    <div className="rounded-xl border border-border bg-surface p-4">
      <p className="text-xs uppercase tracking-wide text-muted">{label}</p>
      <p className={["mt-1 text-2xl font-semibold", valueClass].join(" ")}>
        {value}
      </p>
    </div>
  );
}
