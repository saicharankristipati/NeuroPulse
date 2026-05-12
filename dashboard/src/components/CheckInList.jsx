import { useState } from "react";
import RiskChip from "./RiskChip";
import { formatDateTime } from "../api";

const MOOD_COLOR = {
  GOOD: "bg-risk-low/20 text-risk-low",
  OKAY: "bg-risk-mid/20 text-risk-mid",
  POOR: "bg-risk-high/20 text-risk-high",
};

export default function CheckInList({ checkIns = [] }) {
  if (!checkIns.length) {
    return (
      <div className="rounded-xl border border-border bg-surface p-8 text-center text-muted">
        No check-ins yet
      </div>
    );
  }

  return (
    <div className="space-y-3">
      {checkIns.map((c) => (
        <CheckInItem key={c.id} checkIn={c} />
      ))}
    </div>
  );
}

function CheckInItem({ checkIn }) {
  const [expanded, setExpanded] = useState(false);
  const reply = checkIn.aiReply || "";
  const preview = reply.length > 140 ? reply.slice(0, 140) + "…" : reply;

  return (
    <div className="rounded-xl border border-border bg-surface p-4">
      <div className="flex flex-wrap items-center gap-2">
        <span className="text-sm font-medium text-text">
          {formatDateTime(checkIn.createdAt)}
        </span>
        <RiskChip level={checkIn.riskLevel} />
        {checkIn.emergencyFlag && (
          <span className="rounded-full bg-risk-high/20 px-2 py-0.5 text-xs font-semibold text-risk-high">
            🚨 EMERGENCY
          </span>
        )}
        {checkIn.painScore != null && (
          <span className="rounded-md bg-bg px-2 py-0.5 text-xs text-text ring-1 ring-border">
            Pain {checkIn.painScore}/10
          </span>
        )}
        {checkIn.mood && (
          <span
            className={[
              "rounded-md px-2 py-0.5 text-xs font-medium",
              MOOD_COLOR[checkIn.mood] || "bg-bg text-text",
            ].join(" ")}
          >
            {checkIn.mood}
          </span>
        )}
      </div>

      {checkIn.flags?.length > 0 && (
        <div className="mt-2 flex flex-wrap gap-1.5">
          {checkIn.flags.map((f) => (
            <span
              key={f}
              className="rounded-md bg-bg/70 px-2 py-0.5 text-xs text-muted ring-1 ring-border"
            >
              {f}
            </span>
          ))}
        </div>
      )}

      {checkIn.rawMessage && (
        <div className="mt-3 rounded-lg bg-bg/60 px-3 py-2 text-sm text-muted ring-1 ring-border">
          <span className="font-medium text-text">Patient:</span>{" "}
          {checkIn.rawMessage}
        </div>
      )}

      {reply && (
        <div className="mt-2 text-sm text-text">
          <span className="font-medium text-teal-light">Maya:</span>{" "}
          {expanded ? reply : preview}
          {reply.length > 140 && (
            <button
              type="button"
              onClick={() => setExpanded(!expanded)}
              className="ml-2 text-xs text-teal-light hover:underline"
            >
              {expanded ? "Show less" : "Show more"}
            </button>
          )}
        </div>
      )}

      {checkIn.caregiverTip && (
        <div className="mt-3 rounded-lg border border-risk-mid/40 bg-risk-mid/10 px-3 py-2 text-sm">
          <span className="font-semibold text-risk-mid">💛 Caregiver Tip:</span>{" "}
          <span className="text-text">{checkIn.caregiverTip}</span>
        </div>
      )}
    </div>
  );
}
