import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs/promises";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import React from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { build } from "esbuild";
import { LANGUAGE_CONFIG } from "./ideHelpers.js";

const srcDir = path.dirname(fileURLToPath(import.meta.url));
const cacheParent = path.resolve(srcDir, "..", "node_modules");
await fs.mkdir(cacheParent, { recursive: true });
const tmpBundleDir = await fs.mkdtemp(path.join(cacheParent, ".codeanywhere-ui-test-"));

async function loadComponent(relPath) {
  const entryPath = path.resolve(srcDir, relPath);
  const outPath = path.join(tmpBundleDir, path.basename(relPath, ".jsx") + ".mjs");
  await build({
    entryPoints: [entryPath],
    outfile: outPath,
    bundle: true,
    format: "esm",
    platform: "neutral",
    mainFields: ["module", "main"],
    external: ["react", "react-dom", "lucide-react"],
  });
  const mod = await import(pathToFileURL(outPath).href);
  return mod.default;
}

const AuthModal = await loadComponent("components/AuthModal.jsx");
const ProjectExplorer = await loadComponent("components/ProjectExplorer.jsx");
const EditorToolbar = await loadComponent("components/EditorToolbar.jsx");
const OutputPanel = await loadComponent("components/OutputPanel.jsx");
const AiAssistantPanel = await loadComponent("components/AiAssistantPanel.jsx");
const LandingPage = await loadComponent("components/LandingPage.jsx");

test.after(async () => {
  await fs.rm(tmpBundleDir, { recursive: true, force: true });
});

test("AuthModal renders login dialog, accessible fields, and registration toggle", () => {
  const html = renderToStaticMarkup(
    React.createElement(AuthModal, {
      onClose: () => {},
      onAuthSuccess: () => {},
    })
  );
  assert.match(html, /role="dialog"/);
  assert.match(html, /role="tablist"/);
  assert.match(html, /Welcome Back/);
  assert.match(html, /CodeAnywhere Cloud/);
  assert.match(html, /aria-label="Email or username"/);
  assert.match(html, /aria-label="Password"/);
  assert.match(html, /aria-label="Show password"/);
  assert.match(html, /aria-label="Close authentication modal"/);
  assert.match(html, /aria-label="Sign in with Google"/);
  assert.match(html, /Sign up/);
});

test("ProjectExplorer renders unauthenticated prompt vs authenticated project tree and unsaved marker", () => {
  const guestHtml = renderToStaticMarkup(
    React.createElement(ProjectExplorer, {
      activeFile: null,
      activeLangConfig: LANGUAGE_CONFIG.java,
      dirtyFiles: {},
      currentUser: null,
      onOpenAuth: () => {},
      projects: [],
      activeProject: null,
    })
  );
  assert.match(guestHtml, /Main\.java/);
  assert.match(guestHtml, /Sign in to save multi-file projects/);
  assert.match(guestHtml, /Sign In \/ Register/);

  const project = {
    id: "proj-1",
    name: "AlgoDemo",
    files: [
      { id: "file-1", fileName: "Main.java", filePath: "src/Main.java", content: "class Main {}" },
      { id: "file-2", fileName: "calc.py", filePath: "calc.py", content: "print(1)" },
    ],
  };

  const authedHtml = renderToStaticMarkup(
    React.createElement(ProjectExplorer, {
      activeFile: project.files[0],
      activeLangConfig: LANGUAGE_CONFIG.java,
      dirtyFiles: { "file-1": true, "file-2": false },
      currentUser: { username: "sahil_dev" },
      projects: [project],
      activeProject: project,
      projectStatus: "Saved Main.java",
      newProjectName: "",
      newFileName: "",
      setNewProjectName: () => {},
      setNewFileName: () => {},
      setRenamingProjectId: () => {},
      setRenameProjectInput: () => {},
      setRenamingFileId: () => {},
      setRenameFileInput: () => {},
      renamingFileId: "file-2",
      renameFileInput: "math.py",
    })
  );
  assert.match(authedHtml, /SAVED PROJECTS \(1\)/);
  assert.match(authedHtml, /AlgoDemo/);
  assert.match(authedHtml, /Main\.java \*/);
  assert.match(authedHtml, /Saved Main\.java/);
  assert.match(authedHtml, /aria-label="Rename file"/);
  assert.match(authedHtml, /value="math\.py"/);
});

test("EditorToolbar renders language selector, dirty Save *, user session, and running lock", () => {
  const dirtyHtml = renderToStaticMarkup(
    React.createElement(EditorToolbar, {
      activeLangConfig: LANGUAGE_CONFIG.python,
      onLanguageSwitch: () => {},
      activeFile: { id: "f1", filePath: "src/app.py" },
      currentUser: { username: "alice" },
      onLogout: () => {},
      onOpenAuth: () => {},
      onSaveActiveFile: () => {},
      isProjectLoading: false,
      dirtyFiles: { f1: true },
      onRun: () => {},
      isRunning: false,
    })
  );
  assert.match(dirtyHtml, /src\/app\.py/);
  assert.match(dirtyHtml, /alice/);
  assert.match(dirtyHtml, /Sign Out/);
  assert.match(dirtyHtml, /Save \*/);
  assert.match(dirtyHtml, /Python/);
  assert.match(dirtyHtml, /TypeScript/);

  const guestRunningHtml = renderToStaticMarkup(
    React.createElement(EditorToolbar, {
      activeLangConfig: LANGUAGE_CONFIG.java,
      onLanguageSwitch: () => {},
      activeFile: null,
      currentUser: null,
      dirtyFiles: {},
      isRunning: true,
    })
  );
  assert.match(guestRunningHtml, /Sign In/);
  assert.match(guestRunningHtml, /disabled=""/);
});

test("OutputPanel renders stdin, engine badges, and opaque sandboxed React preview iframe", () => {
  const dockerHtml = renderToStaticMarkup(
    React.createElement(OutputPanel, {
      statusBadge: { label: "Success", color: "#22c55e", bg: "rgba(34,197,94,0.14)" },
      activeLangConfig: LANGUAGE_CONFIG.java,
      showStdin: true,
      onToggleStdin: () => {},
      stdinInput: "Recruiter",
      onChangeStdin: () => {},
      execEngine: "docker",
      onClearOutput: () => {},
      output: "JAVA:Recruiter",
      execStatus: "success",
      previewNonce: 0,
      code: "",
    })
  );
  assert.match(dockerHtml, /Success/);
  assert.match(dockerHtml, /Hide Stdin/);
  assert.match(dockerHtml, /🐳 Docker/);
  assert.match(dockerHtml, />Recruiter<\/textarea>/);
  assert.match(dockerHtml, /JAVA:Recruiter/);

  const previewHtml = renderToStaticMarkup(
    React.createElement(OutputPanel, {
      statusBadge: { label: "Success", color: "#22c55e", bg: "rgba(34,197,94,0.14)" },
      activeLangConfig: LANGUAGE_CONFIG.react,
      showStdin: false,
      execEngine: null,
      output: "preview",
      execStatus: "success",
      previewNonce: 1,
      code: LANGUAGE_CONFIG.react.code,
    })
  );
  assert.match(previewHtml, /<iframe[^>]*sandbox="allow-scripts"/);
  assert.doesNotMatch(previewHtml, /allow-same-origin/);
  assert.doesNotMatch(previewHtml, /Stdin/);
});

test("AiAssistantPanel renders action chips, response text, and disabled loading state", () => {
  const html = renderToStaticMarkup(
    React.createElement(AiAssistantPanel, {
      isAiLoading: true,
      aiResponse: "Time complexity is O(n).",
      aiPrompt: "Explain loop",
      setAiPrompt: () => {},
      onCallAction: () => {},
      onAskAi: () => {},
    })
  );
  assert.match(html, /Explain/);
  assert.match(html, /Debug/);
  assert.match(html, /Optimize/);
  assert.match(html, /Tests/);
  assert.match(html, /Time complexity is O\(n\)\./);
  assert.match(html, /aria-label="Send prompt to Gemini"[^>]*disabled/);
});

test("LandingPage exposes navigation links and supported language cards", () => {
  const html = renderToStaticMarkup(
    React.createElement(LandingPage, {
      onSelectLang: () => {},
      theme: "dark",
      toggleTheme: () => {},
      currentUser: null,
      onOpenAuth: () => {},
      onLogout: () => {},
    })
  );
  assert.match(html, /CodeAnywhere/);
  assert.match(html, /Start Coding/);
  assert.match(html, /Python/);
  assert.match(html, /Java/);
  assert.match(html, /React/);
  assert.match(html, /Sign In/);
});
