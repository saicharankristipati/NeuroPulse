const BASE = "http://localhost:8080";

async function request(path, options = {}) {
  const res = await fetch(BASE + path, {
    headers: { "Content-Type": "application/json", ...(options.headers || {}) },
    ...options,
  });
  if (!res.ok) {
    const text = await res.text().catch(() => "");
    const err = new Error(`API ${res.status}: ${text || res.statusText}`);
    err.status = res.status;
    err.body = text;
    throw err;
  }
  if (res.status === 204) return null;
  return res.json();
}

export const api = {
  listPatients: () => request("/api/patients"),
  getPatient: (id) => request(`/api/patients/${id}`),
  getCheckins: (id) => request(`/api/patients/${id}/checkins`),
  getMessages: (id) => request(`/api/patients/${id}/messages`),
  getAlerts: () => request("/api/alerts"),
  registerPatient: (body) =>
    request("/api/patients/register", {
      method: "POST",
      body: JSON.stringify(body),
    }),
  deletePatient: (id) =>
    request(`/api/patients/${id}`, { method: "DELETE" }),
  updateCaregiver: (id, caregiverPhone) =>
    request(`/api/patients/${id}/caregiver`, {
      method: "PUT",
      body: JSON.stringify({ caregiverPhone }),
    }),
  getReturnToWorkScore: (id) =>
    request(`/api/patients/${id}/return-to-work-score`),
  listNotifications: ({ all = false } = {}) =>
    request(`/api/notifications${all ? "?all=true" : ""}`),
  notificationCount: () => request("/api/notifications/count"),
  acknowledgeNotification: (id) =>
    request(`/api/notifications/${id}/acknowledge`, { method: "POST" }),
  deleteNotification: (id) =>
    request(`/api/notifications/${id}`, { method: "DELETE" }),
  getActivity: (id) => request(`/api/patients/${id}/activity`),
  getActivityTrend: (id) => request(`/api/patients/${id}/activity/trend`),
  syncActivity: (id) => request(`/api/patients/${id}/activity/sync`, { method: "POST" }),
};

export function formatDateTime(iso) {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return "—";
  return d.toLocaleString("en-US", {
    month: "short",
    day: "numeric",
    year: "numeric",
    hour: "numeric",
    minute: "2-digit",
  });
}

export function formatRelative(iso) {
  if (!iso) return "—";
  const d = new Date(iso);
  const diffMs = Date.now() - d.getTime();
  const mins = Math.floor(diffMs / 60000);
  if (mins < 1) return "just now";
  if (mins < 60) return `${mins}m ago`;
  const hrs = Math.floor(mins / 60);
  if (hrs < 24) return `${hrs}h ago`;
  const days = Math.floor(hrs / 24);
  if (days < 7) return `${days}d ago`;
  return formatDateTime(iso);
}
