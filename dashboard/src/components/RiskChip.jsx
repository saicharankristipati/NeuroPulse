const STYLES = {
  LOW: {
    bg: "bg-risk-low/20",
    text: "text-risk-low",
    ring: "ring-risk-low/30",
    icon: "🟢",
    label: "LOW",
  },
  MEDIUM: {
    bg: "bg-risk-mid/20",
    text: "text-risk-mid",
    ring: "ring-risk-mid/30",
    icon: "🟡",
    label: "MEDIUM",
  },
  HIGH: {
    bg: "bg-risk-high/20",
    text: "text-risk-high",
    ring: "ring-risk-high/40",
    icon: "🔴",
    label: "HIGH",
    pulse: true,
  },
  NONE: {
    bg: "bg-muted/20",
    text: "text-muted",
    ring: "ring-muted/30",
    icon: "⚪",
    label: "NO DATA",
  },
};

export default function RiskChip({ level, size = "sm" }) {
  const key = level && STYLES[level] ? level : "NONE";
  const s = STYLES[key];
  const sizeClass =
    size === "lg" ? "text-sm px-3 py-1.5" : "text-xs px-2.5 py-1";
  return (
    <span
      className={[
        "inline-flex items-center gap-1 rounded-full font-semibold ring-1",
        s.bg,
        s.text,
        s.ring,
        sizeClass,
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
