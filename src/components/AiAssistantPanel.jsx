import React from "react";
import { Loader2, Send } from "lucide-react";
import { editorStyles as s } from "../ideStyles";

export default function AiAssistantPanel({
  isAiLoading,
  aiResponse,
  aiPrompt,
  setAiPrompt,
  onCallAction,
  onAskAi,
}) {
  return (
    <div style={{ display: "flex", flexDirection: "column", height: "100%", minHeight: 0 }}>
      <div style={{ display: "flex", flexWrap: "wrap", gap: 6, padding: "8px 10px", borderBottom: "1px solid var(--border)" }}>
        <button type="button" disabled={isAiLoading} onClick={() => onCallAction("explain")} style={s.aiChipBtn}>Explain</button>
        <button type="button" disabled={isAiLoading} onClick={() => onCallAction("debug")} style={s.aiChipBtn}>Debug</button>
        <button type="button" disabled={isAiLoading} onClick={() => onCallAction("optimize")} style={s.aiChipBtn}>Optimize</button>
        <button type="button" disabled={isAiLoading} onClick={() => onCallAction("generate-tests")} style={s.aiChipBtn}>Tests</button>
      </div>
      <div style={{ flex: 1, minHeight: 0, padding: 15, overflowY: "auto", fontSize: 13, whiteSpace: "pre-wrap", lineHeight: 1.5 }}>
        {aiResponse || "Ask Gemini anything about your code, or use a quick action above."}
      </div>
      <div style={{ padding: 10, borderTop: "1px solid var(--border)" }}>
        <div style={{ display: "flex", gap: 5 }}>
          <input
            aria-label="Ask Gemini prompt"
            style={s.input}
            value={aiPrompt}
            onChange={(e) => setAiPrompt(e.target.value)}
            placeholder="Ask..."
            onKeyDown={(e) => e.key === "Enter" && onAskAi()}
          />
          <button type="button" aria-label="Send prompt to Gemini" onClick={onAskAi} disabled={isAiLoading} style={s.sendBtn}>
            {isAiLoading ? <Loader2 className="spin" size={14} /> : <Send size={14} />}
          </button>
        </div>
      </div>
    </div>
  );
}
