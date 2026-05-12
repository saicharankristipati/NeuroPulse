const REC_STYLE = {
  IMMEDIATE: { label: "✅ IMMEDIATE", color: "text-risk-low" },
  MODIFIED: { label: "⚠️ MODIFIED", color: "text-risk-medium" },
  NOT_READY: { label: "❌ NOT READY", color: "text-risk-high" },
};

export default function ReturnToWorkCard({ score }) {
  if (!score) return null;

  const overall = score.overallScore ?? 0;
  const overallColor =
    overall >= 80 ? "text-risk-low" : overall >= 60 ? "text-risk-medium" : "text-risk-high";
  const rec = REC_STYLE[score.recommendation] || REC_STYLE.NOT_READY;

  const dimensions = [
    { label: "Physical", value: score.physicalScore },
    { label: "Cognitive", value: score.cognitiveScore },
    { label: "Emotional", value: score.emotionalScore },
    { label: "Independence", value: score.independenceScore },
    { label: "Communication", value: score.communicationScore },
    { label: "Medication", value: score.medicationScore },
  ];

  return (
    <div className="rounded-xl border-2 border-teal-light/60 bg-surface p-4 sm:p-5">
      <div className="flex items-center gap-2">
        <span className="text-lg">💼</span>
        <h3 className="text-sm font-semibold uppercase tracking-wide text-teal-light">
          Return-to-Work Readiness
        </h3>
      </div>

      <div className="mt-4 grid grid-cols-3 gap-3 sm:grid-cols-6">
        {dimensions.map((d) => (
          <div
            key={d.label}
            className="rounded-lg border border-border bg-bg/50 px-3 py-2 text-center"
          >
            <div className="text-[11px] uppercase tracking-wide text-muted">{d.label}</div>
            <div className="mt-1 text-xl font-bold text-teal-light">{d.value ?? 0}/10</div>
          </div>
        ))}
      </div>

      <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
        <div>
          <div className="text-xs uppercase tracking-wide text-muted">Overall Readiness</div>
          <div className={["mt-1 text-5xl font-bold", overallColor].join(" ")}>{overall}%</div>
        </div>
        <div>
          <div className="text-xs uppercase tracking-wide text-muted">Recommendation</div>
          <div className={["mt-1 text-lg font-bold", rec.color].join(" ")}>{rec.label}</div>
          {score.predictedFullyReadyDate && (
            <div className="mt-1 text-xs text-muted">
              Full ready by:{" "}
              {new Date(score.predictedFullyReadyDate).toLocaleDateString(undefined, {
                month: "short",
                day: "numeric",
                year: "numeric",
              })}
            </div>
          )}
        </div>
      </div>

      {score.rationale && (
        <div className="mt-4 whitespace-pre-line rounded-lg border border-border bg-bg/50 px-3 py-2 text-xs text-muted">
          <span className="font-semibold text-text">Rationale: </span>
          {score.rationale}
        </div>
      )}
    </div>
  );
}
