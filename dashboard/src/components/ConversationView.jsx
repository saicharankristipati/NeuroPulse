import { useEffect, useRef } from "react";
import { formatDateTime } from "../api";

const languageNames = {
  te: "Telugu",
  hi: "Hindi",
  ta: "Tamil",
  kn: "Kannada",
  mr: "Marathi",
  bn: "Bengali",
  gu: "Gujarati",
  ml: "Malayalam",
  pa: "Punjabi",
  ur: "Urdu",
  en: "English",
};

export default function ConversationView({ messages = [] }) {
  const scrollRef = useRef(null);

  useEffect(() => {
    if (scrollRef.current) {
      scrollRef.current.scrollTop = scrollRef.current.scrollHeight;
    }
  }, [messages]);

  if (!messages.length) {
    return (
      <div className="rounded-xl border border-border bg-surface p-8 text-center text-muted">
        No messages yet
      </div>
    );
  }

  return (
    <div
      ref={scrollRef}
      className="max-h-[60vh] space-y-3 overflow-y-auto rounded-xl border border-border bg-surface p-4"
    >
      {messages.map((m) => {
        const isIn = m.direction === "IN";
        return (
          <div
            key={m.id}
            className={["flex", isIn ? "justify-end" : "justify-start"].join(" ")}
          >
            <div className={["max-w-[80%]", isIn ? "text-right" : "text-left"].join(" ")}>
              {m.voiceNote && (
                <div style={{
                  display: "flex",
                  alignItems: "center",
                  gap: "6px",
                  marginBottom: "4px",
                  fontSize: "11px",
                  color: "#14b8a6",
                  justifyContent: isIn ? "flex-end" : "flex-start",
                }}>
                  <span>🎤</span>
                  <span>Voice Note</span>
                </div>
              )}

              {m.voiceNote && m.mediaUrl && (
                <div style={{
                  marginTop: "6px",
                  marginBottom: "6px",
                  display: "flex",
                  justifyContent: isIn ? "flex-end" : "flex-start",
                }}>
                  <audio
                    controls
                    preload="none"
                    style={{
                      width: "100%",
                      maxWidth: "280px",
                      height: "36px",
                      borderRadius: "8px",
                    }}
                    src={`http://localhost:8080/api/audio/proxy?url=${encodeURIComponent(m.mediaUrl)}`}
                  >
                    Your browser does not support audio.
                  </audio>
                </div>
              )}

              {m.detectedLanguage && m.detectedLanguage !== "en" && (
                <div style={{
                  fontSize: "10px",
                  color: "#94a3b8",
                  marginBottom: "4px",
                  display: "flex",
                  alignItems: "center",
                  gap: "6px",
                  justifyContent: isIn ? "flex-end" : "flex-start",
                }}>
                  <span style={{
                    background: "rgba(13,148,136,0.15)",
                    color: "#14b8a6",
                    padding: "1px 8px",
                    borderRadius: "4px",
                    fontSize: "10px",
                    fontWeight: 600,
                  }}>
                    {languageNames[m.detectedLanguage] || m.detectedLanguage}
                  </span>
                </div>
              )}

              <div
                className={[
                  "inline-block rounded-2xl px-4 py-2 text-sm",
                  isIn
                    ? "bg-risk-low/20 text-text ring-1 ring-risk-low/30"
                    : "bg-bg text-text ring-1 ring-border",
                ].join(" ")}
              >
                {!isIn && (
                  <div className="mb-0.5 text-xs font-semibold text-teal-light">
                    Maya
                  </div>
                )}
                <p className="whitespace-pre-wrap break-words">{m.body}</p>
              </div>
              <p className="mt-1 text-xs text-muted">
                {formatDateTime(m.createdAt)}
              </p>
            </div>
          </div>
        );
      })}
    </div>
  );
}
