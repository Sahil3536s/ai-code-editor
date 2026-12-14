import React, { useState, useEffect, useCallback, useMemo } from "react";
import Editor from "@monaco-editor/react";
import { Bot, Folder, FileCode, X, ArrowLeft, Sun, Moon } from "lucide-react";
import {
  LANGUAGE_CONFIG,
  inferLanguageFromFilename,
  buildRenamedFilePath,
  formatExecutionResult,
} from "./ideHelpers";
import { editorStyles as s } from "./ideStyles";
import AuthModal from "./components/AuthModal";
import LandingPage from "./components/LandingPage";
import ProjectExplorer from "./components/ProjectExplorer";
import AiAssistantPanel from "./components/AiAssistantPanel";
import EditorToolbar from "./components/EditorToolbar";
import OutputPanel from "./components/OutputPanel";

const API_BASE = import.meta.env.VITE_API_BASE_URL || "";
const TOKEN_STORAGE_KEY = "codeanywhere_jwt";
const SESSION_STORAGE_KEY = "codeanywhere_session";

function loadSavedSession() {
  try {
    const raw = sessionStorage.getItem(SESSION_STORAGE_KEY);
    if (!raw) return null;
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

function saveSession(session) {
  try {
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(session));
  } catch {
    // Ignore storage quota errors
  }
}

export default function App() {
  const initialSession = loadSavedSession();
  const initialLang = initialSession?.langId && LANGUAGE_CONFIG[initialSession.langId]
    ? LANGUAGE_CONFIG[initialSession.langId]
    : null;

  const [view, setView] = useState(initialSession?.view === "editor" && initialLang ? "editor" : "landing");
  const [theme, setTheme] = useState(() => localStorage.getItem("codeanywhere_theme") || "light");
  const [activeLang, setActiveLang] = useState(initialLang);
  const [authToken, setAuthToken] = useState(() => localStorage.getItem(TOKEN_STORAGE_KEY) || "");
  const [currentUser, setCurrentUser] = useState(null);
  const [showAuthModal, setShowAuthModal] = useState(false);

  useEffect(() => {
    document.documentElement.setAttribute("data-theme", theme);
    localStorage.setItem("codeanywhere_theme", theme);
  }, [theme]);

  useEffect(() => {
    if (!authToken) {
      return;
    }
    let cancelled = false;
    fetch(`${API_BASE}/api/auth/me`, {
      headers: { Authorization: `Bearer ${authToken}` },
    })
      .then((res) => (res.ok ? res.json() : Promise.reject(new Error("invalid"))))
      .then((user) => {
        if (!cancelled) setCurrentUser(user);
      })
      .catch(() => {
        if (!cancelled) {
          localStorage.removeItem(TOKEN_STORAGE_KEY);
          setAuthToken("");
          setCurrentUser(null);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [authToken]);

  const effectiveUser = authToken ? currentUser : null;

  const handleAuthSuccess = (token, user) => {
    localStorage.setItem(TOKEN_STORAGE_KEY, token);
    setAuthToken(token);
    setCurrentUser(user);
    setShowAuthModal(false);
  };

  const handleLogout = useCallback(() => {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    setAuthToken("");
    setCurrentUser(null);
  }, []);

  const startCoding = (langKey) => {
    const tmpl = LANGUAGE_CONFIG[langKey];
    if (!tmpl) return;
    setActiveLang(tmpl);
    setView("editor");
    saveSession({ view: "editor", langId: tmpl.id, projectId: null, fileId: null });
  };

  const goBackHome = () => {
    setView("landing");
    saveSession({ view: "landing", langId: null, projectId: null, fileId: null });
  };

  const toggleTheme = () => setTheme(theme === "light" ? "dark" : "light");

  return (
    <>
      {view === "landing" ? (
        <LandingPage
          onSelectLang={startCoding}
          theme={theme}
          toggleTheme={toggleTheme}
          currentUser={effectiveUser}
          onOpenAuth={() => setShowAuthModal(true)}
          onLogout={handleLogout}
        />
      ) : (
        <EditorPage
          langConfig={activeLang}
          initialProjectId={initialSession?.projectId || null}
          initialFileId={initialSession?.fileId || null}
          theme={theme}
          toggleTheme={toggleTheme}
          authToken={authToken}
          currentUser={effectiveUser}
          onOpenAuth={() => setShowAuthModal(true)}
          onSessionExpired={handleLogout}
          onLogout={handleLogout}
          goBack={goBackHome}
        />
      )}

      {showAuthModal && (
        <AuthModal
          apiBase={API_BASE}
          onClose={() => setShowAuthModal(false)}
          onAuthSuccess={handleAuthSuccess}
        />
      )}
    </>
  );
}

function EditorPage({
  langConfig,
  initialProjectId,
  initialFileId,
  theme,
  toggleTheme,
  authToken,
  currentUser,
  onOpenAuth,
  onSessionExpired,
  onLogout,
  goBack,
}) {
  const [activeLangConfig, setActiveLangConfig] = useState(langConfig);
  const [code, setCode] = useState(langConfig.code);
  const [draftContents, setDraftContents] = useState({});
  const [dirtyFiles, setDirtyFiles] = useState({});
  const [stdinInput, setStdinInput] = useState("");
  const [showStdin, setShowStdin] = useState(false);
  const [output, setOutput] = useState("Ready to run...");
  const [execStatus, setExecStatus] = useState("idle");
  const [lastError, setLastError] = useState("");
  const [isRunning, setIsRunning] = useState(false);
  const [activeSidebar, setActiveSidebar] = useState("explorer");
  const [execEngine, setExecEngine] = useState(null);
  const [previewNonce, setPreviewNonce] = useState(0);

  const [aiPrompt, setAiPrompt] = useState("");
  const [aiResponse, setAiResponse] = useState("");
  const [isAiLoading, setIsAiLoading] = useState(false);

  const [projects, setProjects] = useState([]);
  const [activeProject, setActiveProject] = useState(null);
  const [activeFile, setActiveFile] = useState(null);
  const [openTabs, setOpenTabs] = useState([]);
  const [newProjectName, setNewProjectName] = useState("");
  const [newFileName, setNewFileName] = useState("");
  const [renamingFileId, setRenamingFileId] = useState(null);
  const [renameFileInput, setRenameFileInput] = useState("");
  const [renamingProjectId, setRenamingProjectId] = useState(null);
  const [renameProjectInput, setRenameProjectInput] = useState("");
  const [projectStatus, setProjectStatus] = useState("");
  const [projectError, setProjectError] = useState("");
  const [isProjectLoading, setIsProjectLoading] = useState(false);

  const authHeaders = useMemo(
    () => (authToken
      ? { "Content-Type": "application/json", Authorization: `Bearer ${authToken}` }
      : { "Content-Type": "application/json" }),
    [authToken]
  );

  useEffect(() => {
    saveSession({
      view: "editor",
      langId: activeLangConfig.id,
      projectId: activeProject?.id || null,
      fileId: activeFile?.id || null,
    });
  }, [activeLangConfig.id, activeProject?.id, activeFile?.id]);

  const openProject = useCallback(async (projectId, preferredFileId = null) => {
    if (!authToken || !projectId) return;
    setIsProjectLoading(true);
    setProjectError("");
    setProjectStatus("");
    try {
      const res = await fetch(`${API_BASE}/api/projects/${projectId}`, {
        headers: { Authorization: `Bearer ${authToken}` },
      });
      if (res.status === 401) {
        onSessionExpired();
        setProjectError("Session expired. Please sign in again.");
        return;
      }
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setProjectError(data.error || "Failed to load project.");
        return;
      }
      setActiveProject(data);
      const files = data.files || [];
      setDraftContents({});
      setDirtyFiles({});
      setOpenTabs(files);
      if (files.length > 0) {
        const target = (preferredFileId && files.find((f) => f.id === preferredFileId)) || files[0];
        setActiveFile(target);
        setCode(target.content || "");
        setActiveLangConfig(inferLanguageFromFilename(target.fileName, langConfig).config);
      } else {
        setActiveFile(null);
      }
    } catch {
      setProjectError("Unable to reach project API.");
    } finally {
      setIsProjectLoading(false);
    }
  }, [authToken, langConfig, onSessionExpired]);

  useEffect(() => {
    if (!authToken) {
      setProjects([]);
      setActiveProject(null);
      setActiveFile(null);
      setOpenTabs([]);
      return;
    }
    let cancelled = false;
    setIsProjectLoading(true);
    setProjectError("");
    fetch(`${API_BASE}/api/projects`, {
      headers: { Authorization: `Bearer ${authToken}` },
    })
      .then(async (res) => {
        if (res.status === 401) {
          onSessionExpired();
          throw new Error("Session expired. Please sign in again.");
        }
        if (!res.ok) throw new Error("Failed to load projects.");
        return res.json();
      })
      .then((list) => {
        if (cancelled) return;
        const arr = Array.isArray(list) ? list : [];
        setProjects(arr);
        if (initialProjectId && arr.some((p) => p.id === initialProjectId)) {
          openProject(initialProjectId, initialFileId);
        }
      })
      .catch((err) => {
        if (!cancelled) setProjectError(err.message);
      })
      .finally(() => {
        if (!cancelled) setIsProjectLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [authToken, initialProjectId, initialFileId, openProject, onSessionExpired]);

  const selectProjectFile = (fileObj) => {
    if (!fileObj) return;
    if (activeFile && activeFile.id !== fileObj.id) {
      setDraftContents((prev) => ({ ...prev, [activeFile.id]: code }));
    }
    setActiveFile(fileObj);
    setCode(draftContents[fileObj.id] ?? fileObj.content ?? "");
    setActiveLangConfig(inferLanguageFromFilename(fileObj.fileName, langConfig).config);
    setOpenTabs((prev) => (prev.some((t) => t.id === fileObj.id) ? prev : [...prev, fileObj]));
  };

  const closeTab = (fileId, e) => {
    e.stopPropagation();
    const nextTabs = openTabs.filter((t) => t.id !== fileId);
    setOpenTabs(nextTabs);
    if (activeFile?.id === fileId) {
      if (nextTabs.length > 0) {
        const next = nextTabs[nextTabs.length - 1];
        setActiveFile(next);
        setCode(draftContents[next.id] ?? next.content ?? "");
        setActiveLangConfig(inferLanguageFromFilename(next.fileName, langConfig).config);
      } else {
        setActiveFile(null);
      }
    }
  };

  const handleLanguageSwitch = (newLangId) => {
    const nextCfg = LANGUAGE_CONFIG[newLangId];
    if (!nextCfg) return;
    setActiveLangConfig(nextCfg);
    if (!activeFile) {
      setCode(nextCfg.code);
      setOutput("Ready to run...");
      setExecStatus("idle");
      setExecEngine(null);
    }
  };

  const handleCreateProject = async (e) => {
    e.preventDefault();
    if (!authToken || !newProjectName.trim() || isProjectLoading) return;
    setIsProjectLoading(true);
    setProjectError("");
    setProjectStatus("");
    try {
      const res = await fetch(`${API_BASE}/api/projects`, {
        method: "POST",
        headers: authHeaders,
        body: JSON.stringify({ name: newProjectName.trim(), description: "Created in CodeAnywhere" }),
      });
      if (res.status === 401) {
        onSessionExpired();
        setProjectError("Session expired. Please sign in again.");
        return;
      }
      const created = await res.json().catch(() => ({}));
      if (!res.ok) {
        setProjectError(created.error || "Failed to create project.");
        return;
      }
      const initialName = activeLangConfig.filename || `main${activeLangConfig.extension || ".txt"}`;
      const fileRes = await fetch(`${API_BASE}/api/projects/${created.id}/files`, {
        method: "POST",
        headers: authHeaders,
        body: JSON.stringify({ fileName: initialName, filePath: initialName, content: code }),
      });
      const createdFile = await fileRes.json().catch(() => null);
      const files = fileRes.ok && createdFile ? [createdFile] : [];
      const projectDetail = { ...created, files };

      setProjects((prev) => [created, ...prev]);
      setActiveProject(projectDetail);
      setOpenTabs(files);
      setDraftContents({});
      setDirtyFiles({});
      if (files.length > 0) {
        setActiveFile(files[0]);
      }
      setNewProjectName("");
      setProjectStatus("Project created.");
    } catch {
      setProjectError("Unable to create project.");
    } finally {
      setIsProjectLoading(false);
    }
  };

  const handleRenameProject = async (projectId) => {
    if (!authToken || !renameProjectInput.trim() || isProjectLoading) return;
    setIsProjectLoading(true);
    setProjectError("");
    setProjectStatus("");
    try {
      const target = projects.find((p) => p.id === projectId);
      const res = await fetch(`${API_BASE}/api/projects/${projectId}`, {
        method: "PUT",
        headers: authHeaders,
        body: JSON.stringify({
          name: renameProjectInput.trim(),
          description: target?.description || "Created in CodeAnywhere",
        }),
      });
      if (res.status === 401) {
        onSessionExpired();
        setProjectError("Session expired. Please sign in again.");
        return;
      }
      const updated = await res.json().catch(() => ({}));
      if (!res.ok) {
        setProjectError(updated.error || "Failed to rename project.");
        return;
      }
      setProjects((prev) => prev.map((p) => (p.id === projectId ? { ...p, name: updated.name } : p)));
      if (activeProject?.id === projectId) {
        setActiveProject((prev) => ({ ...prev, name: updated.name }));
      }
      setRenamingProjectId(null);
      setRenameProjectInput("");
      setProjectStatus("Project renamed.");
    } catch {
      setProjectError("Unable to rename project.");
    } finally {
      setIsProjectLoading(false);
    }
  };

  const handleAddFile = async (e) => {
    e.preventDefault();
    if (!authToken || !activeProject || !newFileName.trim() || isProjectLoading) return;
    setIsProjectLoading(true);
    setProjectError("");
    setProjectStatus("");
    try {
      const cleanName = newFileName.trim();
      const inferred = inferLanguageFromFilename(cleanName, activeLangConfig);
      const targetLang = inferred.config;
      const initialContent = inferred.matched ? (targetLang.code || "") : "";
      const res = await fetch(`${API_BASE}/api/projects/${activeProject.id}/files`, {
        method: "POST",
        headers: authHeaders,
        body: JSON.stringify({
          fileName: cleanName,
          filePath: cleanName,
          content: initialContent,
        }),
      });
      if (res.status === 401) {
        onSessionExpired();
        setProjectError("Session expired. Please sign in again.");
        return;
      }
      const created = await res.json().catch(() => ({}));
      if (!res.ok) {
        setProjectError(created.error || "Failed to create file.");
        return;
      }
      if (activeFile) {
        setDraftContents((prev) => ({ ...prev, [activeFile.id]: code }));
      }
      setActiveProject((prev) => ({ ...prev, files: [...(prev.files || []), created] }));
      setOpenTabs((prev) => [...prev, created]);
      setActiveFile(created);
      setCode(created.content || "");
      setActiveLangConfig(targetLang);
      setNewFileName("");
      setProjectStatus(`Added ${created.fileName}`);
    } catch {
      setProjectError("Unable to create file.");
    } finally {
      setIsProjectLoading(false);
    }
  };

  const handleRenameFile = async (fileObj) => {
    if (!authToken || !activeProject || !renameFileInput.trim() || isProjectLoading) return;
    setIsProjectLoading(true);
    setProjectError("");
    setProjectStatus("");
    try {
      const nextName = renameFileInput.trim();
      const nextPath = buildRenamedFilePath(fileObj.filePath, nextName);
      const currentContent = activeFile?.id === fileObj.id
        ? code
        : (draftContents[fileObj.id] ?? fileObj.content ?? "");

      const res = await fetch(`${API_BASE}/api/projects/${activeProject.id}/files/${fileObj.id}`, {
        method: "PUT",
        headers: authHeaders,
        body: JSON.stringify({
          fileName: nextName,
          filePath: nextPath,
          content: currentContent,
        }),
      });
      if (res.status === 401) {
        onSessionExpired();
        setProjectError("Session expired. Please sign in again.");
        return;
      }
      const updated = await res.json().catch(() => ({}));
      if (!res.ok) {
        setProjectError(updated.error || "Failed to rename file.");
        return;
      }
      setActiveProject((prev) => ({
        ...prev,
        files: (prev.files || []).map((f) => (f.id === updated.id ? updated : f)),
      }));
      setOpenTabs((prev) => prev.map((t) => (t.id === updated.id ? updated : t)));
      setDraftContents((prev) => ({ ...prev, [updated.id]: updated.content || "" }));
      setDirtyFiles((prev) => ({ ...prev, [updated.id]: false }));
      if (activeFile?.id === updated.id) {
        setActiveFile(updated);
        setActiveLangConfig(inferLanguageFromFilename(updated.fileName, activeLangConfig).config);
      }
      setRenamingFileId(null);
      setRenameFileInput("");
      setProjectStatus(`Renamed to ${updated.fileName}`);
    } catch {
      setProjectError("Unable to rename file.");
    } finally {
      setIsProjectLoading(false);
    }
  };

  const handleSaveActiveFile = useCallback(async () => {
    if (!authToken || !activeProject || !activeFile || isProjectLoading) return;
    setIsProjectLoading(true);
    setProjectError("");
    setProjectStatus("");
    try {
      const res = await fetch(`${API_BASE}/api/projects/${activeProject.id}/files/${activeFile.id}`, {
        method: "PUT",
        headers: authHeaders,
        body: JSON.stringify({
          fileName: activeFile.fileName,
          filePath: activeFile.filePath,
          content: code,
        }),
      });
      if (res.status === 401) {
        onSessionExpired();
        setProjectError("Session expired. Please sign in again.");
        return;
      }
      const updated = await res.json().catch(() => ({}));
      if (!res.ok) {
        setProjectError(updated.error || "Failed to save file.");
        return;
      }
      setActiveFile(updated);
      setDraftContents((prev) => ({ ...prev, [updated.id]: updated.content || "" }));
      setDirtyFiles((prev) => ({ ...prev, [updated.id]: false }));
      setActiveProject((prev) => ({
        ...prev,
        files: (prev.files || []).map((f) => (f.id === updated.id ? updated : f)),
      }));
      setOpenTabs((prev) => prev.map((t) => (t.id === updated.id ? updated : t)));
      setProjectStatus(`Saved ${updated.fileName}`);
    } catch {
      setProjectError("Unable to save file.");
    } finally {
      setIsProjectLoading(false);
    }
  }, [authToken, activeProject, activeFile, isProjectLoading, authHeaders, code, onSessionExpired]);

  const handleDeleteFile = async (fileId) => {
    if (!authToken || !activeProject || isProjectLoading) return;
    setIsProjectLoading(true);
    setProjectError("");
    try {
      const res = await fetch(`${API_BASE}/api/projects/${activeProject.id}/files/${fileId}`, {
        method: "DELETE",
        headers: { Authorization: `Bearer ${authToken}` },
      });
      if (res.status === 401) {
        onSessionExpired();
        setProjectError("Session expired. Please sign in again.");
        return;
      }
      if (!res.ok) {
        const data = await res.json().catch(() => ({}));
        setProjectError(data.error || "Failed to delete file.");
        return;
      }
      const remaining = (activeProject.files || []).filter((f) => f.id !== fileId);
      setActiveProject((prev) => ({ ...prev, files: remaining }));
      setOpenTabs((prev) => prev.filter((t) => t.id !== fileId));
      if (activeFile?.id === fileId) {
        if (remaining.length > 0) {
          const next = remaining[0];
          setActiveFile(next);
          setCode(draftContents[next.id] ?? next.content ?? "");
          setActiveLangConfig(inferLanguageFromFilename(next.fileName, langConfig).config);
        } else {
          setActiveFile(null);
        }
      }
      setProjectStatus("File deleted.");
    } catch {
      setProjectError("Unable to delete file.");
    } finally {
      setIsProjectLoading(false);
    }
  };

  const handleDeleteProject = async (projectId) => {
    if (!authToken || isProjectLoading) return;
    setIsProjectLoading(true);
    setProjectError("");
    try {
      const res = await fetch(`${API_BASE}/api/projects/${projectId}`, {
        method: "DELETE",
        headers: { Authorization: `Bearer ${authToken}` },
      });
      if (res.status === 401) {
        onSessionExpired();
        setProjectError("Session expired. Please sign in again.");
        return;
      }
      if (!res.ok) {
        const data = await res.json().catch(() => ({}));
        setProjectError(data.error || "Failed to delete project.");
        return;
      }
      setProjects((prev) => prev.filter((p) => p.id !== projectId));
      if (activeProject?.id === projectId) {
        setActiveProject(null);
        setActiveFile(null);
        setOpenTabs([]);
      }
      setProjectStatus("Project deleted.");
    } catch {
      setProjectError("Unable to delete project.");
    } finally {
      setIsProjectLoading(false);
    }
  };

  const handleRun = useCallback(async () => {
    if (isRunning) return;

    if (activeLangConfig.isWeb) {
      setOutput("preview");
      setExecStatus("success");
      setLastError("");
      setExecEngine(null);
      setPreviewNonce((n) => n + 1);
      return;
    }

    setIsRunning(true);
    setExecStatus("running");
    setOutput("Running...");
    setLastError("");
    setExecEngine(null);

    try {
      const execRes = await fetch(`${API_BASE}/api/execute`, {
        method: "POST",
        headers: authHeaders,
        body: JSON.stringify({ code, language: activeLangConfig.id, input: stdinInput }),
        signal: AbortSignal.timeout(30_000),
      });

      const data = await execRes.json().catch(() => ({}));

      if (execRes.status === 401) {
        onSessionExpired();
        setOutput("Authentication required: Please sign in to execute code.");
        setExecStatus("error");
        setExecEngine(null);
        return;
      }

      if (execRes.status === 400) {
        setOutput(`Error: ${data.error || "Bad request."}`);
        setExecStatus("error");
        setExecEngine(null);
        return;
      }

      if (execRes.status === 429) {
        setOutput(`Rate limit / queue busy: ${data.error || "Too many requests. Please wait a moment."}`);
        setExecStatus("error");
        setExecEngine(null);
        return;
      }

      if (execRes.status === 503 && data.dockerUnavailable) {
        setOutput(`Execution unavailable: ${data.error || "Docker and Piston fallback are currently unavailable."}`);
        setExecStatus("error");
        setExecEngine(null);
        return;
      }

      if (!execRes.ok) {
        setOutput(`Server error: ${data.error || execRes.statusText}`);
        setExecStatus("error");
        setExecEngine(null);
        return;
      }

      const formatted = formatExecutionResult(data);
      setOutput(formatted.text);
      setExecStatus(formatted.status);
      setLastError(formatted.lastError);
      setExecEngine(formatted.engine);
    } catch (err) {
      if (err?.name === "TimeoutError") {
        setOutput("Error: Execution request timed out waiting for the backend.");
        setExecStatus("timeout");
      } else {
        setOutput("Error: Unable to connect to the CodeAnywhere Spring Boot backend.");
        setExecStatus("error");
      }
      setExecEngine(null);
    } finally {
      setIsRunning(false);
    }
  }, [isRunning, activeLangConfig, authHeaders, code, stdinInput, onSessionExpired]);

  useEffect(() => {
    const onKeyDown = (e) => {
      if (!(e.ctrlKey || e.metaKey)) return;
      if (e.key.toLowerCase() === "s") {
        e.preventDefault();
        handleSaveActiveFile();
      } else if (e.key === "Enter") {
        e.preventDefault();
        handleRun();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [handleSaveActiveFile, handleRun]);

  const hasUnsavedChanges = useMemo(
    () => Object.values(dirtyFiles).some(Boolean),
    [dirtyFiles]
  );

  useEffect(() => {
    if (!hasUnsavedChanges) return;
    const onBeforeUnload = (e) => {
      e.preventDefault();
      e.returnValue = "";
    };
    window.addEventListener("beforeunload", onBeforeUnload);
    return () => window.removeEventListener("beforeunload", onBeforeUnload);
  }, [hasUnsavedChanges]);

  const callAiEndpoint = async (endpoint, customPrompt = null) => {
    if (isAiLoading) return;
    if (endpoint === "chat" && !(customPrompt ?? aiPrompt).trim()) return;

    setIsAiLoading(true);
    setAiResponse("Thinking...");
    try {
      const res = await fetch(`${API_BASE}/api/ai/${endpoint}`, {
        method: "POST",
        headers: authHeaders,
        body: JSON.stringify({
          code,
          language: activeLangConfig.id,
          prompt: (customPrompt ?? aiPrompt).trim(),
          errorOutput: endpoint === "debug" ? lastError : undefined,
        }),
        signal: AbortSignal.timeout(35_000),
      });

      const data = await res.json().catch(() => ({}));
      if (res.status === 401) {
        onSessionExpired();
        setAiResponse("Authentication required: Please sign in to use the AI assistant.");
        return;
      }
      if (!res.ok || !data.success) {
        setAiResponse(`Error: ${data.error || res.statusText || "Failed to reach AI service."}`);
        return;
      }
      setAiResponse(data.response || "No response returned.");
      if (endpoint === "chat") {
        setAiPrompt("");
      }
    } catch (error) {
      if (error?.name === "TimeoutError") {
        setAiResponse("Error: AI request timed out. Please try again.");
      } else {
        setAiResponse("Error: Unable to reach backend AI service.");
      }
    } finally {
      setIsAiLoading(false);
    }
  };

  const handleAskAI = () => callAiEndpoint("chat");

  const statusBadge = (() => {
    switch (execStatus) {
      case "running":
        return { label: "Running", color: "#3b82f6", bg: "rgba(59,130,246,0.14)" };
      case "success":
        return { label: "Success", color: "#22c55e", bg: "rgba(34,197,94,0.14)" };
      case "timeout":
        return { label: "Timeout", color: "#f59e0b", bg: "rgba(245,158,11,0.14)" };
      case "error":
        return { label: "Error", color: "#ef4444", bg: "rgba(239,68,68,0.14)" };
      default:
        return { label: "Ready", color: "var(--text-secondary)", bg: "rgba(148,163,184,0.14)" };
    }
  })();

  return (
    <div className="ide-container" style={s.editorContainer}>
      <div className="ide-activity-bar" style={s.activityBar}>
        <button
          type="button"
          onClick={() => {
            if (hasUnsavedChanges && !window.confirm("You have unsaved changes. Leave the editor?")) {
              return;
            }
            goBack();
          }}
          aria-label="Back Home"
          style={{ ...s.navBtn, marginBottom: 20 }}
          title="Back Home"
        >
          <ArrowLeft size={20} />
        </button>
        <NavBtn icon={<Folder />} active={activeSidebar === "explorer"} onClick={() => setActiveSidebar(activeSidebar === "explorer" ? null : "explorer")} title="Explorer" />
        <NavBtn icon={<Bot />} active={activeSidebar === "ai"} onClick={() => setActiveSidebar(activeSidebar === "ai" ? null : "ai")} title="Gemini AI" />
        <div style={{ flex: 1 }}></div>
        <button type="button" onClick={toggleTheme} aria-label="Toggle Theme" style={s.navBtn} title="Toggle Theme">
          {theme === "light" ? <Moon size={20} /> : <Sun size={20} />}
        </button>
      </div>

      {activeSidebar && (
        <div className="ide-sidebar-panel" style={s.sidebarPanel}>
          <div style={s.sidebarHeader}>
            {activeSidebar.toUpperCase()}
            <button type="button" onClick={() => setActiveSidebar(null)} aria-label="Close sidebar" style={s.iconCloseBtn}>
              <X size={16} />
            </button>
          </div>

          {activeSidebar === "explorer" && (
            <ProjectExplorer
              activeFile={activeFile}
              activeLangConfig={activeLangConfig}
              dirtyFiles={dirtyFiles}
              currentUser={currentUser}
              onOpenAuth={onOpenAuth}
              projects={projects}
              activeProject={activeProject}
              projectError={projectError}
              projectStatus={projectStatus}
              isProjectLoading={isProjectLoading}
              newProjectName={newProjectName}
              setNewProjectName={setNewProjectName}
              onCreateProject={handleCreateProject}
              renamingProjectId={renamingProjectId}
              setRenamingProjectId={setRenamingProjectId}
              renameProjectInput={renameProjectInput}
              setRenameProjectInput={setRenameProjectInput}
              onRenameProject={handleRenameProject}
              onOpenProject={openProject}
              onDeleteProject={handleDeleteProject}
              newFileName={newFileName}
              setNewFileName={setNewFileName}
              onAddFile={handleAddFile}
              renamingFileId={renamingFileId}
              setRenamingFileId={setRenamingFileId}
              renameFileInput={renameFileInput}
              setRenameFileInput={setRenameFileInput}
              onRenameFile={handleRenameFile}
              onSelectFile={selectProjectFile}
              onDeleteFile={handleDeleteFile}
            />
          )}

          {activeSidebar === "ai" && (
            <AiAssistantPanel
              isAiLoading={isAiLoading}
              aiResponse={aiResponse}
              aiPrompt={aiPrompt}
              setAiPrompt={setAiPrompt}
              onCallAction={callAiEndpoint}
              onAskAi={handleAskAI}
            />
          )}
        </div>
      )}

      <div style={{ flex: 1, display: "flex", flexDirection: "column", minWidth: 0, minHeight: 0 }}>
        <EditorToolbar
          activeLangConfig={activeLangConfig}
          onLanguageSwitch={handleLanguageSwitch}
          activeFile={activeFile}
          currentUser={currentUser}
          onLogout={onLogout}
          onOpenAuth={onOpenAuth}
          onSaveActiveFile={handleSaveActiveFile}
          isProjectLoading={isProjectLoading}
          dirtyFiles={dirtyFiles}
          onRun={handleRun}
          isRunning={isRunning}
        />

        {openTabs.length > 0 && (
          <div style={s.tabsBar}>
            {openTabs.map((tab) => {
              const isActive = activeFile?.id === tab.id;
              return (
                <div
                  key={tab.id}
                  onClick={() => selectProjectFile(tab)}
                  style={{
                    ...s.tabItem,
                    background: isActive ? "var(--bg-primary)" : "transparent",
                    color: isActive ? "var(--text-primary)" : "var(--text-secondary)",
                    borderBottom: isActive ? "2px solid var(--accent)" : "2px solid transparent",
                  }}
                >
                  <FileCode size={12} />
                  <span>{tab.fileName}{dirtyFiles[tab.id] ? " *" : ""}</span>
                  <X size={12} style={{ opacity: 0.7 }} onClick={(e) => closeTab(tab.id, e)} />
                </div>
              );
            })}
          </div>
        )}

        <div style={{ flex: 1, display: "flex", flexDirection: "column", minHeight: 0 }}>
          <div style={{ flex: "0 0 65%", minHeight: 180 }}>
            <Editor
              height="100%"
              theme={theme === "dark" ? "vs-dark" : "light"}
              language={activeLangConfig.monacoLanguage || "javascript"}
              value={code}
              loading={<div style={{ padding: 20, color: "var(--text-secondary)", fontSize: 13 }}>Loading editor...</div>}
              onChange={(v) => {
                const nextVal = v ?? "";
                setCode(nextVal);
                if (activeFile) {
                  setDraftContents((prev) => ({ ...prev, [activeFile.id]: nextVal }));
                  setDirtyFiles((prev) => ({ ...prev, [activeFile.id]: nextVal !== (activeFile.content ?? "") }));
                }
              }}
              options={{
                fontSize: 14,
                fontFamily: "'JetBrains Mono', monospace",
                fontLigatures: true,
                minimap: { enabled: false },
                padding: { top: 16 },
                automaticLayout: true,
                scrollBeyondLastLine: false,
                smoothScrolling: true,
                wordWrap: "on",
                cursorBlinking: "smooth",
                scrollbar: {
                  vertical: "auto",
                  horizontal: "auto",
                  verticalScrollbarSize: 10,
                  horizontalScrollbarSize: 10,
                  useShadows: false,
                },
              }}
            />
          </div>

          <OutputPanel
            statusBadge={statusBadge}
            activeLangConfig={activeLangConfig}
            showStdin={showStdin}
            onToggleStdin={() => setShowStdin(!showStdin)}
            stdinInput={stdinInput}
            onChangeStdin={setStdinInput}
            execEngine={execEngine}
            onClearOutput={() => {
              setOutput("Ready to run...");
              setExecStatus("idle");
              setExecEngine(null);
            }}
            output={output}
            execStatus={execStatus}
            previewNonce={previewNonce}
            code={code}
          />
        </div>
      </div>
    </div>
  );
}

const NavBtn = ({ icon, active, onClick, title }) => (
  <button
    type="button"
    title={title}
    aria-label={title}
    aria-pressed={active}
    onClick={onClick}
    style={{ ...s.navBtn, color: active ? "var(--accent)" : "var(--text-secondary)", borderLeft: active ? "3px solid var(--accent)" : "3px solid transparent" }}
  >
    {icon}
  </button>
);
