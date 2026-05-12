import { Link } from "react-router-dom";
import useTheme from "../hooks/useTheme";
import NotificationCenter from "./NotificationCenter";

export default function Header({ alertCount = 0 }) {
  const { theme, toggleTheme } = useTheme();
  const isLight = theme === "light";

  return (
    <header className="sticky top-0 z-10 border-b border-border bg-bg/90 backdrop-blur">
      <div className="mx-auto flex max-w-6xl items-center justify-between px-4 py-4 sm:px-6">
        <Link to="/" className="flex items-baseline gap-3">
          <span className="text-2xl font-bold tracking-tight">
            🧠 <span className="text-teal-light">NeuroPulse</span>
          </span>
          <span className="hidden text-sm text-muted sm:inline">
            Last Mile Discharge Navigator
          </span>
        </Link>
        <div className="flex items-center gap-3">
          {alertCount > 0 ? (
            <span className="inline-flex items-center gap-2 rounded-full bg-risk-high/20 px-3 py-1.5 text-sm font-semibold text-risk-high ring-1 ring-risk-high/40 animate-pulse-soft">
              🔴 {alertCount} Active {alertCount === 1 ? "Alert" : "Alerts"}
            </span>
          ) : (
            <span className="inline-flex items-center gap-2 rounded-full bg-risk-low/15 px-3 py-1.5 text-sm font-medium text-risk-low ring-1 ring-risk-low/30">
              ✓ All clear
            </span>
          )}
          <NotificationCenter />
          <button
            type="button"
            onClick={toggleTheme}
            aria-label={isLight ? "Switch to dark mode" : "Switch to light mode"}
            title={isLight ? "Switch to dark mode" : "Switch to light mode"}
            className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-border bg-surface text-lg text-text hover:border-teal-light hover:text-teal-light"
          >
            {isLight ? "🌙" : "☀️"}
          </button>
        </div>
      </div>
    </header>
  );
}
