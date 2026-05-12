import { useState } from "react";
import { Link } from "react-router-dom";
import RiskChip from "./RiskChip";
import { formatRelative } from "../api";

export default function AlertCard({ alert, onAcknowledge }) {
  const { checkInId, patientId, patientName, phoneNumber, checkIn } = alert;
  const [acknowledging, setAcknowledging] = useState(false);

  async function handleAcknowledge() {
    setAcknowledging(true);
    try {
      const res = await fetch(
        `http://localhost:8080/api/alerts/${checkInId}/acknowledge`,
        { method: "POST" }
      );
      if (res.ok) {
        onAcknowledge?.();
      }
    } catch (err) {
      console.error("Failed to acknowledge alert:", err);
    } finally {
      setAcknowledging(false);
    }
  }

  return (
    <div
      className={[
        "rounded-xl border p-4",
        checkIn.emergencyFlag
          ? "border-risk-high/40 bg-risk-high/10"
          : "border-risk-mid/40 bg-risk-mid/10",
      ].join(" ")}
    >
      {checkIn.emergencyFlag && (
        <div className="mb-3 inline-flex items-center gap-2 rounded-md bg-risk-high px-3 py-1 text-sm font-bold text-white">
          🚨 EMERGENCY
        </div>
      )}

      <div className="flex flex-wrap items-center gap-2">
        <h3 className="text-lg font-semibold">{patientName}</h3>
        <RiskChip level={checkIn.riskLevel} />
      </div>

      <p className="mt-1 text-sm text-muted">{phoneNumber}</p>

      {checkIn.flags?.length > 0 && (
        <div className="mt-3 flex flex-wrap gap-1.5">
          {checkIn.flags.map((f) => (
            <span
              key={f}
              className="rounded-md bg-bg/80 px-2 py-0.5 text-xs text-text ring-1 ring-border"
            >
              {f}
            </span>
          ))}
        </div>
      )}

      {checkIn.caregiverTip && (
        <div className="mt-3 rounded-lg border border-risk-mid/40 bg-risk-mid/10 p-3 text-sm">
          <span className="font-semibold text-risk-mid">💛 Caregiver Tip:</span>{" "}
          <span className="text-text">{checkIn.caregiverTip}</span>
        </div>
      )}

      <div className="mt-3 flex flex-wrap items-center gap-2">
        <span className="text-xs text-muted">
          {formatRelative(checkIn.createdAt)}
        </span>
        <div className="ml-auto flex gap-2">
          <button
            type="button"
            onClick={handleAcknowledge}
            disabled={acknowledging}
            className="rounded-md border border-border bg-surface px-3 py-1.5 text-sm font-medium text-text transition hover:bg-bg disabled:opacity-50"
          >
            ✅ Acknowledge
          </button>
          <Link
            to={`/patients/${patientId}`}
            className="rounded-md bg-teal px-3 py-1.5 text-sm font-medium text-white transition hover:bg-teal-light"
          >
            View Patient →
          </Link>
        </div>
      </div>
    </div>
  );
}
