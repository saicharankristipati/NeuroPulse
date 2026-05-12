import { useEffect, useRef, useState } from "react";
import { api, formatRelative } from "../api";

const LEVEL_ICON = { CRITICAL: "🚨", MEDIUM: "💛", INFO: "ℹ️" };
const LEVEL_RING = {
  CRITICAL: "ring-risk-high/40 bg-risk-high/10 text-risk-high",
  MEDIUM: "ring-risk-medium/40 bg-risk-medium/10 text-risk-medium",
  INFO: "ring-teal-light/40 bg-teal-light/10 text-teal-light",
};

export default function NotificationCenter() {
  const [open, setOpen] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [unread, setUnread] = useState(0);
  const panelRef = useRef(null);

  const refresh = async () => {
    try {
      const [list, count] = await Promise.all([
        api.listNotifications(),
        api.notificationCount(),
      ]);
      setNotifications(list);
      setUnread(count.unread || 0);
    } catch {
      /* swallow — don't break the header on a network blip */
    }
  };

  useEffect(() => {
    refresh();
    const t = setInterval(refresh, 30_000);
    return () => clearInterval(t);
  }, []);

  useEffect(() => {
    if (!open) return;
    const onClick = (e) => {
      if (panelRef.current && !panelRef.current.contains(e.target)) setOpen(false);
    };
    document.addEventListener("mousedown", onClick);
    return () => document.removeEventListener("mousedown", onClick);
  }, [open]);

  const acknowledge = async (id) => {
    await api.acknowledgeNotification(id);
    refresh();
  };

  return (
    <div className="relative" ref={panelRef}>
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        aria-label="Notifications"
        title="Notifications"
        className="relative inline-flex h-9 w-9 items-center justify-center rounded-full border border-border bg-surface text-lg text-text hover:border-teal-light hover:text-teal-light"
      >
        🔔
        {unread > 0 && (
          <span className="absolute -right-1 -top-1 inline-flex h-5 min-w-[1.25rem] items-center justify-center rounded-full bg-risk-high px-1 text-[10px] font-bold text-white">
            {unread > 99 ? "99+" : unread}
          </span>
        )}
      </button>

      {open && (
        <div className="absolute right-0 top-11 z-30 w-[22rem] max-h-[32rem] overflow-y-auto rounded-xl border border-border bg-surface shadow-xl">
          <div className="sticky top-0 flex items-center justify-between border-b border-border bg-surface px-4 py-3">
            <h3 className="text-sm font-semibold text-text">🔔 Notifications</h3>
            <button
              onClick={() => setOpen(false)}
              className="text-muted hover:text-text"
              aria-label="Close"
            >
              ✕
            </button>
          </div>

          {notifications.length === 0 ? (
            <div className="px-4 py-10 text-center text-sm text-muted">
              ✅ All caught up! No notifications.
            </div>
          ) : (
            <ul className="divide-y divide-border">
              {notifications.map((n) => (
                <li key={n.id} className="px-4 py-3">
                  <div className="flex items-start gap-3">
                    <span
                      className={[
                        "mt-0.5 inline-flex h-7 w-7 flex-none items-center justify-center rounded-full ring-1",
                        LEVEL_RING[n.level] || LEVEL_RING.INFO,
                      ].join(" ")}
                    >
                      {LEVEL_ICON[n.level] || "🔔"}
                    </span>
                    <div className="min-w-0 flex-1">
                      <div className="text-sm font-semibold text-text">{n.title}</div>
                      <div className="mt-0.5 break-words text-xs text-muted">{n.message}</div>
                      <div className="mt-1 text-[11px] text-muted">
                        {n.patientName ? `${n.patientName} • ` : ""}
                        {formatRelative(n.createdAt)}
                      </div>
                      <button
                        onClick={() => acknowledge(n.id)}
                        className="mt-2 rounded-lg bg-teal-light px-2.5 py-1 text-[11px] font-semibold text-bg hover:opacity-90"
                      >
                        ✅ Acknowledge
                      </button>
                    </div>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
