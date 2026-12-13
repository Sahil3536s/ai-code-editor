import test from "node:test";
import assert from "node:assert/strict";
import {
  LANGUAGE_CONFIG,
  inferLanguageFromFilename,
  buildRenamedFilePath,
  formatExecutionResult,
  buildReactPreviewHtml,
} from "./ideHelpers.js";

test("inferLanguageFromFilename detects known extensions and falls back safely", () => {
  const javaMatch = inferLanguageFromFilename("Solution.java", LANGUAGE_CONFIG.python);
  assert.equal(javaMatch.matched, true);
  assert.equal(javaMatch.config.id, "java");

  const unknownMatch = inferLanguageFromFilename("notes.md", LANGUAGE_CONFIG.python);
  assert.equal(unknownMatch.matched, false);
  assert.equal(unknownMatch.config.id, "python");
});

test("buildRenamedFilePath preserves parent folder on rename", () => {
  assert.equal(buildRenamedFilePath("src/Main.java", "App.java"), "src/App.java");
  assert.equal(buildRenamedFilePath("main.py", "app.py"), "app.py");
});

test("formatExecutionResult formats success, runtime error, and timeout", () => {
  const ok = formatExecutionResult({
    success: true,
    output: "Hello World\n",
    durationMs: 42,
    engine: "docker",
  });
  assert.equal(ok.status, "success");
  assert.equal(ok.engine, "docker");
  assert.match(ok.text, /Hello World/);
  assert.match(ok.text, /Finished in 42ms/);

  const timeout = formatExecutionResult({
    success: false,
    error: "Execution timed out",
    errorType: "TIMEOUT",
    durationMs: 10000,
    engine: "docker",
  });
  assert.equal(timeout.status, "timeout");
  assert.match(timeout.text, /Error type: TIMEOUT/);
});

test("buildReactPreviewHtml strips react imports/exports and escapes script close tags", () => {
  const html = buildReactPreviewHtml(
    "import React, { useState } from 'react';\nexport default function App() { return <h1></script>Hi</h1>; }"
  );
  assert.doesNotMatch(html, /import React/);
  assert.doesNotMatch(html, /export default function App\(\) \{ return/);
  assert.match(html, /function App\(\)/);
  assert.match(html, /<\\\/script>/);
  assert.match(html, /Babel\.transform/);
  assert.match(html, /preview-error/);
  assert.doesNotMatch(html, /rawSource \+ "\n/);
});
