import { useNavigate } from "react-router-dom";
import StatusBadge from "./StatusBadge";
import { formatRelative } from "../api";

export default function PatientCard({ patient }) {
  const navigate = useNavigate();
  const latest = patient.latestCheckIn;

  return (
    <button
      onClick={() => navigate(`/patients/${patient.id}`)}
      className="group flex w-full items-start gap-4 rounded-xl border border-border bg-surface p-4 text-left transition hover:border-teal-light hover:bg-bg"
    >
      <div className="flex-1 min-w-0">
        <div className="flex flex-wrap items-center gap-2">
          <h3 className="truncate text-base font-semibold text-text group-hover:text-teal-light">
            {patient.name}
          </h3>
          <StatusBadge latestCheckIn={latest} />
        </div>
        <p className="mt-1 truncate text-sm text-muted">
          {patient.phoneNumber}
        </p>
        <p className="mt-2 text-xs text-muted">
          {latest
            ? `Last check-in: ${formatRelative(latest.createdAt)}`
            : "No check-ins yet"}
        </p>
      </div>
      <span className="text-muted transition group-hover:translate-x-1 group-hover:text-teal-light">
        →
      </span>
    </button>
  );
}
