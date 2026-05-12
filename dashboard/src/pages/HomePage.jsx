import { useCallback, useEffect, useMemo, useState } from "react";
import Header from "../components/Header";
import PatientCard from "../components/PatientCard";
import AlertCard from "../components/AlertCard";
import RegisterModal from "../components/RegisterModal";
import Toast from "../components/Toast";
import DashboardStats from "../components/DashboardStats";
import LiveIndicator from "../components/LiveIndicator";
import { api } from "../api";

const REFRESH_MS = 30000;

export default function HomePage() {
  const [patients, setPatients] = useState([]);
  const [alerts, setAlerts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [toast, setToast] = useState(null);
  const [lastUpdated, setLastUpdated] = useState(null);
  const [query, setQuery] = useState("");

  const refresh = useCallback(async () => {
    try {
      const [p, a] = await Promise.all([api.listPatients(), api.getAlerts()]);
      setPatients(p);
      setAlerts(a);
      setLastUpdated(Date.now());
      setError(null);
    } catch (err) {
      setError(err.message || "Failed to load data");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refresh();
    const id = setInterval(refresh, REFRESH_MS);
    return () => clearInterval(id);
  }, [refresh]);

  function handleRegistered() {
    setModalOpen(false);
    setToast("Patient registered!");
    refresh();
  }

  const filteredPatients = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return patients;
    return patients.filter((p) => {
      const name = (p.name || "").toLowerCase();
      const phone = (p.phoneNumber || "").toLowerCase();
      return name.includes(q) || phone.includes(q);
    });
  }, [patients, query]);

  return (
    <div className="min-h-screen bg-bg text-text">
      <Header alertCount={alerts.length} />
      <main className="mx-auto max-w-6xl px-4 py-6 sm:px-6">
        {error && (
          <div className="mb-4 rounded-xl border border-risk-high/40 bg-risk-high/10 px-4 py-3 text-sm text-risk-high">
            Couldn't reach the backend: {error}. Is the Spring Boot app running
            on :8080?
          </div>
        )}

        <section className="mb-6">
          <DashboardStats patients={patients} alertCount={alerts.length} />
        </section>

        {alerts.length > 0 && (
          <section className="mb-8">
            <h2 className="mb-3 text-lg font-semibold">🚨 Active Alerts</h2>
            <div className="grid gap-3 md:grid-cols-2">
              {alerts.map((a) => (
                <AlertCard
                  key={a.checkInId}
                  alert={a}
                  onAcknowledge={refresh}
                />
              ))}
            </div>
          </section>
        )}

        <section>
          <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
            <h2 className="text-lg font-semibold">
              All Patients{" "}
              <span className="ml-1 text-sm font-normal text-muted">
                ({filteredPatients.length}
                {query ? ` of ${patients.length}` : ""})
              </span>
            </h2>
            <button
              onClick={() => setModalOpen(true)}
              className="rounded-lg bg-teal px-4 py-2 text-sm font-medium text-white hover:bg-teal-light"
            >
              ➕ Register New Patient
            </button>
          </div>

          <div className="mb-4 relative">
            <span className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted">
              🔍
            </span>
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search by name or phone number…"
              className="w-full rounded-lg border border-border bg-surface py-2 pl-9 pr-9 text-sm text-text placeholder-muted focus:border-teal-light focus:outline-none focus:ring-2 focus:ring-teal-light/30"
            />
            {query && (
              <button
                type="button"
                onClick={() => setQuery("")}
                aria-label="Clear search"
                className="absolute right-2 top-1/2 -translate-y-1/2 rounded px-2 py-0.5 text-sm text-muted hover:text-text"
              >
                ✕
              </button>
            )}
          </div>

          {loading ? (
            <LoadingSpinner />
          ) : patients.length === 0 ? (
            <div className="rounded-xl border border-border bg-surface p-8 text-center text-muted">
              No patients registered yet
            </div>
          ) : filteredPatients.length === 0 ? (
            <div className="rounded-xl border border-border bg-surface p-8 text-center text-muted">
              No patients match "{query}"
            </div>
          ) : (
            <div className="grid gap-3 md:grid-cols-2">
              {filteredPatients.map((p) => (
                <PatientCard key={p.id} patient={p} />
              ))}
            </div>
          )}
        </section>
      </main>

      <RegisterModal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        onSuccess={handleRegistered}
      />
      <Toast message={toast} onClose={() => setToast(null)} />
      <LiveIndicator lastUpdated={lastUpdated} />
    </div>
  );
}

function LoadingSpinner() {
  return (
    <div className="flex items-center justify-center py-12 text-muted">
      <div className="h-8 w-8 animate-spin rounded-full border-2 border-muted border-t-teal-light" />
    </div>
  );
}
