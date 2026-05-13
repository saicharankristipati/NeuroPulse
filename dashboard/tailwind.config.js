/** @type {import('tailwindcss').Config} */

export default {
  content: ["./index.html", "./src/**/*.{js,jsx,ts,tsx}"],
  darkMode: "class",
  theme: {
    extend: {
      colors: {
        // Theme-sensitive colors are driven by CSS variables so a single class
        // swap on <html> re-themes the whole app. rgb(... / <alpha-value>)
        // keeps opacity utilities like bg-surface/80 working.
        bg: "rgb(var(--color-bg) / <alpha-value>)",
        surface: "rgb(var(--color-surface) / <alpha-value>)",
        border: "rgb(var(--color-border) / <alpha-value>)",
        text: "rgb(var(--color-text) / <alpha-value>)",
        muted: "rgb(var(--color-muted) / <alpha-value>)",
        // Accent / semantic colors are the same in both themes.
        teal: {
          DEFAULT: "#0d9488",
          light: "#14b8a6",
        },
        risk: {
          low: "#22c55e",
          mid: "#f59e0b",
          high: "#ef4444",
        },
      },
      animation: {
        "pulse-soft": "pulse-soft 2s ease-in-out infinite",
      },
      keyframes: {
        "pulse-soft": {
          "0%, 100%": { opacity: "1" },
          "50%": { opacity: "0.65" },
        },
      },
    },
  },
  plugins: [],
};
