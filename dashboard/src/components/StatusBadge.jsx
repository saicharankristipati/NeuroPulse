const STYLES = {
  URGENT: {
    icon: "🔴",
    label: "Urgent",
    bg: "bg-risk-high/20",
    text: "text-risk-high",
    ring: "ring-risk-high/40",
    pulse: true,
  },
  ATTENTION: {
    icon: "🟡",
    label: "Attention",
    bg: "bg-risk-mid/20",
    text: "text-risk-mid",
    ring: "ring-risk-mid/30",
  },
  STABLE: {
    icon: "🟢",
    label: "Stable",
    bg: "bg-risk-low/20",
    text: "text-risk-low",
    ring: "ring-risk-low/30",
  },
  NO_DATA: {
    icon: "⚫",
    label: "No Data",
    bg: "bg-muted/20",
    text: "text-muted",
    ring: "ring-muted/30",
  },
};

export function deriveStatus(latestCheckIn) {
  if (!latestCheckIn) return "NO_DATA";
  if (latestCheckIn.emergencyFlag || latestCheckIn.riskLevel === "HIGH")
    return "URGENT";
  if (latestCheckIn.riskLevel === "MEDIUM") return "ATTENTION";
  if (latestCheckIn.riskLevel === "LOW") return "STABLE";
  return "NO_DATA";
}

export default function StatusBadge({ latestCheckIn }) {
  const s = STYLES[deriveStatus(latestCheckIn)];
  return (
    <span
      className={[
        "inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-xs font-semibold ring-1",
        s.bg,
        s.text,
        s.ring,
        s.pulse ? "animate-pulse-soft" : "",
      ]
        .filter(Boolean)
        .join(" ")}
    >
      <span aria-hidden>{s.icon}</span>
      <span>{s.label}</span>
    </span>
  );
}
