import { useCallback, useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import Header from "../components/Header";
import RiskChip from "../components/RiskChip";
import StatsRow from "../components/StatsRow";
import PainSparkline from "../components/PainSparkline";
import ConversationView from "../components/ConversationView";
import CheckInList from "../components/CheckInList";
import BrainRecoveryDashboard from "../components/BrainRecoveryDashboard";
import ReturnToWorkCard from "../components/ReturnToWorkCard";
import ActivityCard from "../components/ActivityCard";
import { api } from "../api";

export default function PatientDetailPage() {
  const { id } = useParams();
  const [patient, setPatient] = useState(null);
  const [checkIns, setCheckIns] = useState([]);
  const [messages, setMessages] = useState([]);
  const [alertCount, setAlertCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [tab, setTab] = useState("conversation");
  const [maxRisk, setMaxRisk] = useState("LOW");
  const [isEditingCaregiver, setIsEditingCaregiver] = useState(false);
  const [caregiverPhone, setCaregiverPhone] = useState("");
  const [savingCaregiver, setSavingCaregiver] = useState(false);
  const [rtwScore, setRtwScore] = useState(null);

  const load = useCallback(async () => {
    try {
      const [p, c, m, a, rtw] = await Promise.all([
        api.getPatient(id),
        api.getCheckins(id),
        api.getMessages(id),
        api.getAlerts(),
        api.getReturnToWorkScore(id).catch(() => null),
      ]);
      setPatient(p);
      setCaregiverPhone(p?.caregiverPhone || "");
      setCheckIns(c);
      setRtwScore(rtw);
      // Oldest first for chat rendering (backend returns newest first)
      setMessages([...m].reverse());
      setAlertCount(a.length);
      setError(null);

      // Calculate max risk in last 6 hours
      if (c && c.length > 0) {
        const riskPriority = { HIGH: 3, MEDIUM: 2, LOW: 1 };
        const sixHoursAgo = new Date(Date.now() - 6 * 60 * 60 * 1000);
        const recentCheckIns = c.filter((ci) => new Date(ci.createdAt) > sixHoursAgo);
        const recent = recentCheckIns.length > 0 ? recentCheckIns : c;
        const maxRiskLevel = recent.reduce(
          (max, ci) =>
            (riskPriority[ci.riskLevel] || 0) > (riskPriority[max] || 0)
              ? ci.riskLevel
              : max,
          "LOW"
        );
        setMaxRisk(maxRiskLevel);
      }
    } catch (err) {
      setError(err.message || "Failed to load patient");
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    load();
    const interval = setInterval(load, 15000);
    return () => clearInterval(interval);
  }, [load]);

  const saveCaregiver = async () => {
    setSavingCaregiver(true);
    try {
      await api.updateCaregiver(id, caregiverPhone.trim());
      setIsEditingCaregiver(false);
      await load();
    } catch (err) {
      setError(err.message || "Failed to update caregiver");
    } finally {
      setSavingCaregiver(false);
    }
  };

  if (loading) {
    return (
      <div className="min-h-screen bg-bg text-text">
        <Header alertCount={alertCount} />
        <div className="flex items-center justify-center py-24 text-muted">
          <div className="h-8 w-8 animate-spin rounded-full border-2 border-muted border-t-teal-light" />
        </div>
      </div>
    );
  }

  if (error || !patient) {
    return (
      <div className="min-h-screen bg-bg text-text">
        <Header alertCount={alertCount} />
        <main className="mx-auto max-w-4xl px-4 py-6 sm:px-6">
          <Link to="/" className="text-sm text-teal-light hover:underline">
            ← Back
          </Link>
          <div className="mt-4 rounded-xl border border-risk-high/40 bg-risk-high/10 px-4 py-3 text-sm text-risk-high">
            {error || "Patient not found."}
          </div>
        </main>
      </div>
    );
  }

  const latest = patient.latestCheckIn;

  return (
    <div className="min-h-screen bg-bg text-text">
      <Header alertCount={alertCount} />
      <main className="mx-auto max-w-4xl px-4 py-6 sm:px-6">
        <Link to="/" className="text-sm text-teal-light hover:underline">
          ← Back
        </Link>

        <div className="mt-4 flex flex-wrap items-center gap-3">
          <h1 className="text-3xl font-bold">{patient.name}</h1>
          <RiskChip level={maxRisk} size="lg" />
        </div>
        <p className="mt-1 text-xs text-muted">
          Highest risk in last 6h
        </p>
        <p className="mt-1 text-sm text-muted">{patient.phoneNumber}</p>

        <div className="mt-3 rounded-xl border border-border bg-surface px-4 py-3 text-sm">
          {isEditingCaregiver ? (
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-muted">Caregiver:</span>
              <input
                type="tel"
                value={caregiverPhone}
                onChange={(e) => setCaregiverPhone(e.target.value)}
                placeholder="+919876543210"
                className="flex-1 min-w-[180px] rounded-lg border border-border bg-bg px-3 py-1.5 text-sm text-text outline-none focus:border-teal-light"
              />
              <button
                onClick={saveCaregiver}
                disabled={savingCaregiver}
                className="rounded-lg bg-teal-light px-3 py-1.5 text-xs font-semibold text-bg hover:opacity-90 disabled:opacity-50"
              >
                {savingCaregiver ? "Saving..." : "Save"}
              </button>
              <button
                onClick={() => {
                  setCaregiverPhone(patient.caregiverPhone || "");
                  setIsEditingCaregiver(false);
                }}
                disabled={savingCaregiver}
                className="rounded-lg border border-border px-3 py-1.5 text-xs font-medium text-muted hover:text-text"
              >
                Cancel
              </button>
            </div>
          ) : (
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-muted">Caregiver:</span>
              <span className="text-text">
                {patient.caregiverPhone || <em className="text-muted">not set</em>}
              </span>
              <button
                onClick={() => setIsEditingCaregiver(true)}
                className="ml-auto rounded-lg border border-border px-2 py-1 text-xs text-teal-light hover:bg-bg"
              >
                ✏️ Edit
              </button>
            </div>
          )}
        </div>

        <div className="mt-6">
          <StatsRow latestCheckIn={latest} totalCheckIns={checkIns.length} />
        </div>

        <div className="mt-4">
          <PainSparkline checkIns={checkIns} />
        </div>

        <div className="mt-4">
          <BrainRecoveryDashboard checkIns={checkIns} />
        </div>

        <div className="mt-4">
          <ActivityCard patientId={id} />
        </div>

        {rtwScore && (
          <div className="mt-4">
            <ReturnToWorkCard score={rtwScore} />
          </div>
        )}

        <div className="mt-8 border-b border-border">
          <nav className="flex gap-6 text-sm">
            <TabBtn active={tab === "conversation"} onClick={() => setTab("conversation")}>
              💬 Conversation
            </TabBtn>
            <TabBtn active={tab === "checkins"} onClick={() => setTab("checkins")}>
              📋 Check-ins ({checkIns.length})
            </TabBtn>
          </nav>
        </div>

        <div className="mt-4">
          {tab === "conversation" ? (
            <ConversationView messages={messages} />
          ) : (
            <CheckInList checkIns={checkIns} />
          )}
        </div>
      </main>
    </div>
  );
}

function TabBtn({ active, onClick, children }) {
  return (
    <button
      onClick={onClick}
      className={[
        "-mb-px border-b-2 pb-2 font-medium transition",
        active
          ? "border-teal-light text-teal-light"
          : "border-transparent text-muted hover:text-text",
      ].join(" ")}
    >
      {children}
    </button>
  );
}
