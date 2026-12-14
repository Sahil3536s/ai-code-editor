export const editorStyles = {
  landingContainer: { height: "100vh", display: "flex", flexDirection: "column", background: "var(--bg-primary)", overflowY: "auto", overflowX: "hidden" },
  topNav: { display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 12, padding: "16px 28px" },
  iconBtn: { background: "transparent", border: "1px solid var(--border)", padding: 10, borderRadius: "50%", cursor: "pointer", color: "var(--text-primary)" },
  authInput: { width: "100%", padding: "13px 16px", borderRadius: 12, background: "var(--bg-primary)", border: "2px solid var(--border)", color: "var(--text-primary)", outline: "none", fontSize: "0.95rem" },

  editorContainer: { display: "flex", height: "100vh", width: "100vw", overflow: "hidden", background: "var(--bg-primary)" },
  activityBar: { width: 50, flexShrink: 0, background: "var(--bg-secondary)", borderRight: "1px solid var(--border)", display: "flex", flexDirection: "column", alignItems: "center", paddingTop: 20, paddingBottom: 20 },
  navBtn: { width: 50, height: 50, display: "flex", justifyContent: "center", alignItems: "center", cursor: "pointer", transition: "0.2s", background: "transparent", border: "none", padding: 0, color: "var(--text-secondary)" },
  iconCloseBtn: { background: "transparent", border: "none", padding: 2, cursor: "pointer", color: "var(--text-primary)", display: "inline-flex", alignItems: "center" },

  sidebarPanel: { width: 250, flexShrink: 0, background: "var(--bg-secondary)", borderRight: "1px solid var(--border)", display: "flex", flexDirection: "column", minHeight: 0 },
  sidebarHeader: { height: 40, flexShrink: 0, borderBottom: "1px solid var(--border)", display: "flex", alignItems: "center", justifyContent: "space-between", padding: "0 15px", fontSize: 12, fontWeight: "bold" },
  sidebarAuthBtn: { background: "var(--accent)", color: "white", border: "none", padding: "8px 12px", borderRadius: 6, cursor: "pointer", fontWeight: 600, fontSize: 12 },

  header: { height: 50, flexShrink: 0, background: "var(--bg-secondary)", borderBottom: "1px solid var(--border)", display: "flex", alignItems: "center", justifyContent: "space-between", padding: "0 16px", gap: 10 },
  langSelect: { background: "var(--bg-primary)", color: "var(--text-primary)", border: "1px solid var(--border)", borderRadius: 6, padding: "5px 10px", fontSize: 13, fontWeight: 600, cursor: "pointer", outline: "none" },
  tabsBar: { display: "flex", alignItems: "center", overflowX: "auto", overflowY: "hidden", scrollbarWidth: "thin", background: "var(--bg-secondary)", borderBottom: "1px solid var(--border)", flexShrink: 0, height: 34 },
  tabItem: { display: "flex", alignItems: "center", gap: 6, padding: "0 12px", height: "100%", fontSize: 12, cursor: "pointer", borderRight: "1px solid var(--border)", whiteSpace: "nowrap" },
  runBtn: { background: "var(--accent)", color: "white", border: "none", padding: "7px 16px", borderRadius: 6, cursor: "pointer", display: "flex", gap: 6, alignItems: "center", fontWeight: "600", fontSize: 13 },
  outputPanel: { flex: 1, minHeight: 140, borderTop: "1px solid var(--border)", display: "flex", flexDirection: "column", background: "var(--bg-primary)", overflow: "hidden" },
  outputHeader: { padding: "6px 15px", flexShrink: 0, fontSize: 12, fontWeight: "bold", background: "var(--bg-secondary)", borderBottom: "1px solid var(--border)", display: "flex", alignItems: "center", justifyContent: "space-between" },
  engineBadgeDocker: { fontSize: 11, fontWeight: 600, padding: "2px 8px", borderRadius: 999, background: "rgba(56,189,248,0.15)", color: "#0ea5e9", border: "1px solid rgba(56,189,248,0.3)", letterSpacing: "0.2px" },
  engineBadgePiston: { fontSize: 11, fontWeight: 600, padding: "2px 8px", borderRadius: 999, background: "rgba(139,92,246,0.15)", color: "var(--accent-secondary)", border: "1px solid rgba(139,92,246,0.3)", letterSpacing: "0.2px" },
  terminal: { flex: 1, minHeight: 0, margin: 0, padding: 15, fontFamily: "'JetBrains Mono', monospace", fontSize: 13, lineHeight: 1.5, overflow: "auto", whiteSpace: "pre-wrap" },

  input: { flex: 1, padding: 8, borderRadius: 4, border: "1px solid var(--border)", outline: "none", background: "var(--bg-primary)", color: "var(--text-primary)", minWidth: 0 },
  sendBtn: { background: "var(--accent)", color: "white", border: "none", width: 35, borderRadius: 4, cursor: "pointer", display: "flex", justifyContent: "center", alignItems: "center" },
  smallIconBtn: { background: "var(--accent)", color: "white", border: "none", width: 28, flexShrink: 0, borderRadius: 4, cursor: "pointer", display: "flex", justifyContent: "center", alignItems: "center" },
  tinyActionBtn: { background: "transparent", border: "none", padding: 2, cursor: "pointer", color: "var(--text-secondary)", opacity: 0.85, display: "inline-flex", alignItems: "center" },
  explorerItemBtn: { background: "transparent", border: "none", padding: 0, cursor: "pointer", color: "inherit", display: "flex", alignItems: "center", gap: 6, fontSize: 12, overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap", flex: 1, textAlign: "left" },
  saveBtn: { background: "transparent", color: "var(--text-primary)", border: "1px solid var(--border)", padding: "6px 12px", borderRadius: 6, cursor: "pointer", display: "flex", gap: 6, alignItems: "center", fontWeight: "600", fontSize: 12 },
  aiChipBtn: { fontSize: 11, fontWeight: 600, padding: "4px 8px", borderRadius: 6, border: "1px solid var(--border)", background: "var(--bg-primary)", color: "var(--text-primary)", cursor: "pointer" },
  stdinToggleBtn: { fontSize: 11, fontWeight: 600, padding: "2px 8px", borderRadius: 4, border: "1px solid var(--border)", background: "var(--bg-primary)", color: "var(--text-secondary)", cursor: "pointer", display: "inline-flex", alignItems: "center", gap: 4 },
  stdinTextarea: { width: "100%", flexShrink: 0, padding: "8px 15px", fontFamily: "'JetBrains Mono', monospace", fontSize: 12, border: "none", borderBottom: "1px solid var(--border)", outline: "none", resize: "vertical", background: "var(--bg-secondary)", color: "var(--text-primary)" },
  fileItem: { display: "flex", gap: 8, padding: "8px 10px", alignItems: "center", fontSize: 13, cursor: "pointer", color: "var(--text-primary)" }
};
