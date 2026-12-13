import React from "react";
import { Play, Save, Loader2 } from "lucide-react";
import { LANGUAGE_CONFIG } from "../ideHelpers";
import { editorStyles as s } from "../ideStyles";

export default function EditorToolbar({
  activeLangConfig,
  onLanguageSwitch,
  activeFile,
  currentUser,
  onLogout,
  onOpenAuth,
  onSaveActiveFile,
  isProjectLoading,
  dirtyFiles,
  onRun,
  isRunning,
}) {
  return (
    <header className="ide-header" style={s.header}>
      <div style={{ display: "flex", alignItems: "center", gap: 10, minWidth: 0 }}>
        <select
          aria-label="Language"
          value={activeLangConfig.id}
          onChange={(e) => onLanguageSwitch(e.target.value)}
          style={s.langSelect}
        >
          {Object.values(LANGUAGE_CONFIG).map((cfg) => (
            <option key={cfg.id} value={cfg.id}>
              {cfg.name}
            </option>
          ))}
        </select>
        {activeFile && (
          <span style={{ fontSize: 12, color: "var(--text-secondary)", overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>
            {activeFile.filePath}
          </span>
        )}
      </div>
      <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
        {currentUser ? (
          <>
            <span style={{ fontSize: 12, color: "var(--text-secondary)" }}>{currentUser.username}</span>
            <button type="button" onClick={onLogout} style={s.saveBtn} title="Sign Out">Sign Out</button>
          </>
        ) : (
          <button type="button" onClick={onOpenAuth} style={s.saveBtn} title="Sign In">Sign In</button>
        )}
        {activeFile && (
          <button type="button" onClick={onSaveActiveFile} disabled={isProjectLoading} style={s.saveBtn} title="Save (Ctrl+S)">
            <Save size={14} /> {dirtyFiles[activeFile.id] ? "Save *" : "Save"}
          </button>
        )}
        <button type="button" onClick={onRun} disabled={isRunning} style={s.runBtn} title="Run (Ctrl+Enter)">
          {isRunning ? <Loader2 className="spin" size={16} /> : <Play size={16} />} Run
        </button>
      </div>
    </header>
  );
}
