function isToday(iso) {
  if (!iso) return false;
  const d = new Date(iso);
  const now = new Date();
  return (
    d.getFullYear() === now.getFullYear() &&
    d.getMonth() === now.getMonth() &&
    d.getDate() === now.getDate()
  );
}

export default function DashboardStats({ patients = [], alertCount = 0 }) {
  const total = patients.length;
  const checkedInToday = patients.filter((p) =>
    isToday(p.latestCheckIn?.createdAt)
  ).length;
  // High-risk count uses the same logic as alerts panel:
  // active (non-acknowledged, last 24h) HIGH/MEDIUM risk check-ins
  const highRisk = alertCount;

  return (
    <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
      <StatCard icon="👥" label="Total Patients" value={total} />
      <StatCard
        icon="🚨"
        label="Active Alerts"
        value={alertCount}
        valueClass={alertCount > 0 ? "text-risk-high" : ""}
      />
      <StatCard icon="✅" label="Checked In Today" value={checkedInToday} />
      <StatCard
        icon="🔴"
        label="High-Risk Patients"
        value={highRisk}
        valueClass={highRisk > 0 ? "text-risk-high" : ""}
      />
    </div>
  );
}

function StatCard({ icon, label, value, valueClass = "" }) {
  return (
    <div className="rounded-xl border border-border bg-surface p-4">
      <p className="text-xs uppercase tracking-wide text-muted">
        <span className="mr-1">{icon}</span>
        {label}
      </p>
      <p className={["mt-1 text-2xl font-semibold", valueClass].join(" ")}>
        {value}
      </p>
    </div>
  );
}
