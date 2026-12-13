import React from "react";
import { Eraser } from "lucide-react";
import { buildReactPreviewHtml } from "../ideHelpers";
import { editorStyles as s } from "../ideStyles";

export default function OutputPanel({
  statusBadge,
  activeLangConfig,
  showStdin,
  onToggleStdin,
  stdinInput,
  onChangeStdin,
  execEngine,
  onClearOutput,
  output,
  execStatus,
  previewNonce,
  code,
}) {
  return (
    <div style={s.outputPanel}>
      <div style={s.outputHeader}>
        <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
          <span>Output</span>
          <span style={{ fontSize: 11, fontWeight: 600, padding: "2px 8px", borderRadius: 999, color: statusBadge.color, background: statusBadge.bg }}>
            {statusBadge.label}
          </span>
          {!activeLangConfig.isWeb && (
            <button
              type="button"
              onClick={onToggleStdin}
              style={s.stdinToggleBtn}
              title="Provide standard input (stdin) to your program"
            >
              {showStdin ? "Hide Stdin" : "Stdin"}
            </button>
          )}
        </div>
        <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
          {execEngine === "docker" && (
            <span style={s.engineBadgeDocker} title="Code executed in an isolated Docker container">
              🐳 Docker
            </span>
          )}
          {execEngine === "piston" && (
            <span style={s.engineBadgePiston} title="Code executed via Piston cloud API (Docker unavailable fallback)">
              ☁️ Cloud (Piston)
            </span>
          )}
          <button
            type="button"
            onClick={onClearOutput}
            style={s.stdinToggleBtn}
            title="Clear output"
          >
            <Eraser size={12} /> Clear
          </button>
        </div>
      </div>
      {showStdin && !activeLangConfig.isWeb && (
        <textarea
          aria-label="Standard input"
          value={stdinInput}
          onChange={(e) => onChangeStdin(e.target.value)}
          placeholder="Enter standard input (stdin) passed to your program..."
          rows={2}
          style={s.stdinTextarea}
        />
      )}
      {output === "preview" && activeLangConfig.isWeb ? (
        <iframe
          key={previewNonce}
          sandbox="allow-scripts"
          title="React Preview"
          srcDoc={buildReactPreviewHtml(code)}
          style={{ width: "100%", height: "100%", border: "none", background: "white" }}
        />
      ) : (
        <pre style={{ ...s.terminal, color: execStatus === "error" ? "#ef4444" : "var(--text-primary)" }}>{output}</pre>
      )}
    </div>
  );
}
