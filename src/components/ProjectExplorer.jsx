import React from "react";
import { FileCode, Plus, FolderOpen, Pencil, Trash2, Check, X } from "lucide-react";
import { editorStyles as s } from "../ideStyles";

export default function ProjectExplorer({
  activeFile,
  activeLangConfig,
  dirtyFiles,
  currentUser,
  onOpenAuth,
  projects,
  activeProject,
  projectError,
  projectStatus,
  isProjectLoading,
  newProjectName,
  setNewProjectName,
  onCreateProject,
  renamingProjectId,
  setRenamingProjectId,
  renameProjectInput,
  setRenameProjectInput,
  onRenameProject,
  onOpenProject,
  onDeleteProject,
  newFileName,
  setNewFileName,
  onAddFile,
  renamingFileId,
  setRenamingFileId,
  renameFileInput,
  setRenameFileInput,
  onRenameFile,
  onSelectFile,
  onDeleteFile,
}) {
  return (
    <div style={{ padding: 10, overflowY: "auto", minHeight: 0, flex: 1, display: "flex", flexDirection: "column", gap: 10 }}>
      <div style={s.fileItem} className="active">
        <FileCode size={16} color="var(--accent)" />
        <span style={{ overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>
          {activeFile ? `${activeFile.fileName}${dirtyFiles[activeFile.id] ? " *" : ""}` : (activeLangConfig.filename || `main${activeLangConfig.extension || ""}`)}
        </span>
      </div>

      {!currentUser ? (
        <div style={{ fontSize: 12, color: "var(--text-secondary)", padding: "10px", borderTop: "1px solid var(--border)", lineHeight: 1.5, display: "flex", flexDirection: "column", gap: 8 }}>
          <span>Sign in to save multi-file projects to your account.</span>
          <button type="button" onClick={onOpenAuth} style={s.sidebarAuthBtn}>
            Sign In / Register
          </button>
        </div>
      ) : (
        <div style={{ borderTop: "1px solid var(--border)", paddingTop: 10, display: "flex", flexDirection: "column", gap: 8 }}>
          <div style={{ fontSize: 11, fontWeight: "bold", color: "var(--text-secondary)", letterSpacing: "0.5px" }}>
            SAVED PROJECTS ({projects.length})
          </div>

          {projectError && (
            <div style={{ fontSize: 11, color: "#ef4444", background: "rgba(239,68,68,0.1)", padding: "6px 8px", borderRadius: 6 }}>
              {projectError}
            </div>
          )}
          {projectStatus && (
            <div style={{ fontSize: 11, color: "#22c55e", background: "rgba(34,197,94,0.1)", padding: "6px 8px", borderRadius: 6 }}>
              {projectStatus}
            </div>
          )}

          <form onSubmit={onCreateProject} style={{ display: "flex", gap: 4 }}>
            <input
              aria-label="New project name"
              style={{ ...s.input, fontSize: 12, padding: 6 }}
              value={newProjectName}
              onChange={(e) => setNewProjectName(e.target.value)}
              placeholder="New project..."
            />
            <button type="submit" disabled={isProjectLoading} style={s.smallIconBtn} title="Create Project" aria-label="Create Project">
              <Plus size={14} />
            </button>
          </form>

          <div style={{ display: "flex", flexDirection: "column", gap: 4 }}>
            {projects.map((p) => (
              <div key={p.id} style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 4, padding: "5px 8px", borderRadius: 6, background: activeProject?.id === p.id ? "rgba(59,130,246,0.14)" : "transparent" }}>
                {renamingProjectId === p.id ? (
                  <div style={{ display: "flex", alignItems: "center", gap: 4, flex: 1 }}>
                    <input
                      autoFocus
                      aria-label="Rename project"
                      style={{ ...s.input, fontSize: 12, padding: "3px 6px" }}
                      value={renameProjectInput}
                      onChange={(e) => setRenameProjectInput(e.target.value)}
                      onKeyDown={(e) => {
                        if (e.key === "Enter") onRenameProject(p.id);
                        if (e.key === "Escape") setRenamingProjectId(null);
                      }}
                    />
                    <button type="button" aria-label="Confirm rename project" style={{ ...s.tinyActionBtn, color: "#22c55e" }} onClick={() => onRenameProject(p.id)}>
                      <Check size={13} />
                    </button>
                    <button type="button" aria-label="Cancel rename project" style={s.tinyActionBtn} onClick={() => setRenamingProjectId(null)}>
                      <X size={13} />
                    </button>
                  </div>
                ) : (
                  <>
                    <button
                      type="button"
                      onClick={() => onOpenProject(p.id)}
                      style={s.explorerItemBtn}
                      title={`Open project ${p.name}`}
                    >
                      <FolderOpen size={13} /> {p.name}
                    </button>
                    <div style={{ display: "flex", alignItems: "center", gap: 6 }}>
                      <button
                        type="button"
                        style={s.tinyActionBtn}
                        title="Rename project"
                        aria-label={`Rename project ${p.name}`}
                        onClick={() => {
                          setRenamingProjectId(p.id);
                          setRenameProjectInput(p.name);
                        }}
                      >
                        <Pencil size={12} />
                      </button>
                      <button
                        type="button"
                        style={s.tinyActionBtn}
                        onClick={() => onDeleteProject(p.id)}
                        title="Delete project"
                        aria-label={`Delete project ${p.name}`}
                      >
                        <Trash2 size={13} />
                      </button>
                    </div>
                  </>
                )}
              </div>
            ))}
          </div>

          {activeProject && (
            <div style={{ borderTop: "1px solid var(--border)", paddingTop: 8, display: "flex", flexDirection: "column", gap: 6 }}>
              <div style={{ fontSize: 11, fontWeight: "bold", color: "var(--text-secondary)", overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>
                FILES — {activeProject.name}
              </div>
              <form onSubmit={onAddFile} style={{ display: "flex", gap: 4 }}>
                <input
                  aria-label="New file name"
                  style={{ ...s.input, fontSize: 12, padding: 6 }}
                  value={newFileName}
                  onChange={(e) => setNewFileName(e.target.value)}
                  placeholder="Add file (e.g. app.py)"
                />
                <button type="submit" disabled={isProjectLoading} style={s.smallIconBtn} title="Add File" aria-label="Add File">
                  <Plus size={14} />
                </button>
              </form>
              {(activeProject.files || []).map((f) => (
                <div key={f.id} style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 4, padding: "4px 8px", borderRadius: 6, background: activeFile?.id === f.id ? "rgba(59,130,246,0.14)" : "transparent" }}>
                  {renamingFileId === f.id ? (
                    <div style={{ display: "flex", alignItems: "center", gap: 4, flex: 1 }}>
                      <input
                        autoFocus
                        aria-label="Rename file"
                        style={{ ...s.input, fontSize: 12, padding: "3px 6px" }}
                        value={renameFileInput}
                        onChange={(e) => setRenameFileInput(e.target.value)}
                        onKeyDown={(e) => {
                          if (e.key === "Enter") onRenameFile(f);
                          if (e.key === "Escape") setRenamingFileId(null);
                        }}
                      />
                      <button type="button" aria-label="Confirm rename file" style={{ ...s.tinyActionBtn, color: "#22c55e" }} onClick={() => onRenameFile(f)}>
                        <Check size={13} />
                      </button>
                      <button type="button" aria-label="Cancel rename file" style={s.tinyActionBtn} onClick={() => setRenamingFileId(null)}>
                        <X size={13} />
                      </button>
                    </div>
                  ) : (
                    <>
                      <button
                        type="button"
                        onClick={() => onSelectFile(f)}
                        style={s.explorerItemBtn}
                        title={`Open ${f.fileName}`}
                      >
                        <FileCode size={13} /> {f.fileName}{dirtyFiles[f.id] ? " *" : ""}
                      </button>
                      <div style={{ display: "flex", alignItems: "center", gap: 6 }}>
                        <button
                          type="button"
                          style={s.tinyActionBtn}
                          title="Rename file"
                          aria-label={`Rename file ${f.fileName}`}
                          onClick={() => {
                            setRenamingFileId(f.id);
                            setRenameFileInput(f.fileName);
                          }}
                        >
                          <Pencil size={12} />
                        </button>
                        <button
                          type="button"
                          style={s.tinyActionBtn}
                          onClick={() => onDeleteFile(f.id)}
                          title="Delete file"
                          aria-label={`Delete file ${f.fileName}`}
                        >
                          <Trash2 size={12} />
                        </button>
                      </div>
                    </>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
