export const LANGUAGE_CONFIG = {
  python: {
    id: "python", name: "Python", icon: "🐍",
    extension: ".py", filename: "main.py", monacoLanguage: "python",
    piston: { lang: "python", ver: "3.10.0" },
    code: `def main():\n    print('Hello from Python!')\n    for i in range(3):\n        print(f'  Loop {i + 1}')\n\nmain()`,
  },
  javascript: {
    id: "javascript", name: "JavaScript", icon: "📜",
    extension: ".js", filename: "main.js", monacoLanguage: "javascript",
    piston: { lang: "javascript", ver: "18.15.0" },
    code: `console.log('Hello from JavaScript!');\n\nconst greet = (name) => {\n  return \`Welcome back, \${name}!\`;\n};\n\nconsole.log(greet('Developer'));`,
  },
  typescript: {
    id: "typescript", name: "TypeScript", icon: "🔷",
    extension: ".ts", filename: "main.ts", monacoLanguage: "typescript",
    piston: { lang: "typescript", ver: "5.0.3" },
    code: `const greet = (name: string): string => {\n  return \`Hello, \${name}! Welcome to TypeScript.\`;\n};\n\nconst result: string = greet('Developer');\nconsole.log(result);`,
  },
  java: {
    id: "java", name: "Java", icon: "☕",
    extension: ".java", filename: "Main.java", monacoLanguage: "java",
    piston: { lang: "java", ver: "15.0.2" },
    code: `public class Main {\n    public static void main(String[] args) {\n        System.out.println("Hello from Java!");\n        for (int i = 1; i <= 3; i++) {\n            System.out.println("  Iteration " + i);\n        }\n    }\n}`,
  },
  cpp: {
    id: "cpp", name: "C++", icon: "⚙️",
    extension: ".cpp", filename: "main.cpp", monacoLanguage: "cpp",
    piston: { lang: "c++", ver: "10.2.0" },
    code: `#include <iostream>\n\nint main() {\n    std::cout << "Hello from C++!" << std::endl;\n    for (int i = 1; i <= 3; i++) {\n        std::cout << "  Loop " << i << std::endl;\n    }\n    return 0;\n}`,
  },
  c: {
    id: "c", name: "C", icon: "⚡",
    extension: ".c", filename: "main.c", monacoLanguage: "c",
    piston: { lang: "c", ver: "10.2.0" },
    code: `#include <stdio.h>\n\nint main() {\n    printf("Hello from C!\\n");\n    for (int i = 1; i <= 3; i++) {\n        printf("  Loop %d\\n", i);\n    }\n    return 0;\n}`,
  },
  go: {
    id: "go", name: "Go", icon: "🐹",
    extension: ".go", filename: "main.go", monacoLanguage: "go",
    piston: { lang: "go", ver: "1.16.2" },
    code: `package main\n\nimport "fmt"\n\nfunc main() {\n    fmt.Println("Hello from Go!")\n    for i := 1; i <= 3; i++ {\n        fmt.Printf("  Loop %d\\n", i)\n    }\n}`,
  },
  rust: {
    id: "rust", name: "Rust", icon: "🦀",
    extension: ".rs", filename: "main.rs", monacoLanguage: "rust",
    piston: { lang: "rust", ver: "1.50.0" },
    code: `fn main() {\n    println!("Hello from Rust!");\n    for i in 1..=3 {\n        println!("  Loop {}", i);\n    }\n}`,
  },
  ruby: {
    id: "ruby", name: "Ruby", icon: "💎",
    extension: ".rb", filename: "main.rb", monacoLanguage: "ruby",
    piston: { lang: "ruby", ver: "3.0.1" },
    code: `def greet(name)\n  "Hello, #{name}! Welcome to Ruby."\nend\n\nputs greet('Developer')\n(1..3).each { |i| puts "  Loop #{i}" }`,
  },
  php: {
    id: "php", name: "PHP", icon: "🐘",
    extension: ".php", filename: "main.php", monacoLanguage: "php",
    piston: { lang: "php", ver: "8.2.3" },
    code: `<?php\n\nfunction greet(string $name): string {\n    return "Hello, $name! Welcome to PHP.";\n}\n\necho greet('Developer') . PHP_EOL;\nfor ($i = 1; $i <= 3; $i++) {\n    echo "  Loop $i" . PHP_EOL;\n}`,
  },
  react: {
    id: "react", name: "React / HTML", icon: "⚛️",
    extension: ".jsx", filename: "App.jsx", monacoLanguage: "javascript",
    isWeb: true,
    piston: null,
    code: `import React, { useState } from 'react';\n\nexport default function App() {\n  const [count, setCount] = useState(0);\n  return (\n    <div style={{ textAlign: 'center', marginTop: '50px', fontFamily: 'sans-serif' }}>\n      <h1 style={{ color: '#3b82f6' }}>Hello React!</h1>\n      <p>Count: <strong>{count}</strong></p>\n      <button onClick={() => setCount(count + 1)}>Increment</button>\n    </div>\n  );\n}`,
  },
};

export function inferLanguageFromFilename(fileName, fallbackConfig) {
  const lower = (fileName || "").toLowerCase();
  const match = Object.values(LANGUAGE_CONFIG).find(
    (cfg) => cfg.extension && lower.endsWith(cfg.extension.toLowerCase())
  );
  return { config: match || fallbackConfig, matched: Boolean(match) };
}

export function buildRenamedFilePath(existingPath, newFileName) {
  const cleanName = (newFileName || "").trim();
  if (!existingPath) return cleanName;
  const normalized = existingPath.replace(/\\/g, "/");
  const lastSlash = normalized.lastIndexOf("/");
  if (lastSlash === -1) return cleanName;
  return `${normalized.slice(0, lastSlash + 1)}${cleanName}`;
}

export function formatExecutionResult(data) {
  const execTime = data?.durationMs ?? data?.executionTime;
  if (data?.success) {
    const outText = data.output || data.stdout || "";
    let combined = outText || "(No output)";
    if (execTime !== undefined) {
      combined += `\n\n✓ Finished in ${execTime}ms`;
    }
    return {
      text: combined,
      status: "success",
      lastError: "",
      engine: data.engine || "docker",
    };
  }

  const errText = data?.error || data?.stderr || data?.output || "Execution failed.";
  let combined = errText;
  if (data?.errorType) {
    combined += `\n\n[Error type: ${data.errorType}]`;
  }
  if (execTime !== undefined) {
    combined += `\n\n⏱ Total time: ${execTime}ms`;
  }
  return {
    text: combined,
    status: data?.errorType === "TIMEOUT" ? "timeout" : "error",
    lastError: errText,
    engine: data?.engine || null,
  };
}

export function buildReactPreviewHtml(rawCode) {
  const source = String(rawCode || "");
  const trimmed = source.trim();

  // If user pasted a full HTML document, render it safely with </script escaping
  if (/^<!doctype\s+html|^<html[\s>]/i.test(trimmed)) {
    return source;
  }

  // Transform ES module import/export statements into UMD React bindings for @babel/standalone
  const transformed = source
    .replace(/^\s*import\s+[^;]*?from\s+['"]react(?:-dom(?:\/client)?)?['"];?\s*$/gm, "")
    .replace(/^\s*import\s+['"][^'"]+['"];?\s*$/gm, "")
    .replace(/\bexport\s+default\s+function\s+([A-Za-z0-9_$]+)/g, "function $1")
    .replace(/\bexport\s+default\s+/g, "const App = ")
    .replace(/\bexport\s+(?=(?:function|const|let|var|class)\b)/g, "")
    .replace(/<\/script/gi, "<\\/script");

  return `<!DOCTYPE html>
<html>
<head>
  <meta charset="UTF-8" />
  <style>
    body { margin: 0; font-family: system-ui, -apple-system, sans-serif; }
    .preview-error { padding: 16px; color: #b91c1c; background: #fef2f2; font-family: monospace; white-space: pre-wrap; }
  </style>
</head>
<body>
  <div id="root"></div>
  <script src="https://unpkg.com/react@18.3.1/umd/react.production.min.js"></script>
  <script src="https://unpkg.com/react-dom@18.3.1/umd/react-dom.production.min.js"></script>
  <script src="https://unpkg.com/@babel/standalone@7.26.4/babel.min.js"></script>
  <script id="user-jsx-source" type="text/plain">${transformed}</script>
  <script>
    const { useState, useEffect, useRef, useMemo, useCallback, useContext, useReducer, Fragment } = React;
    const showPreviewError = (err) => {
      const rootEl = document.getElementById('root');
      rootEl.innerHTML = '';
      const box = document.createElement('div');
      box.className = 'preview-error';
      box.textContent = err && err.message ? err.message : String(err);
      rootEl.appendChild(box);
    };
    try {
      const rawSource = document.getElementById('user-jsx-source').textContent;
      const compiled = Babel.transform(
        rawSource + "\\n;const __CodeAnywhereRoot = (typeof App !== 'undefined') ? App : null;",
        { presets: ['react'] }
      ).code;
      const runFn = new Function(
        'React', 'ReactDOM', 'useState', 'useEffect', 'useRef', 'useMemo', 'useCallback', 'useContext', 'useReducer', 'Fragment',
        compiled + '\\nreturn __CodeAnywhereRoot;'
      );
      const RootComp = runFn(React, ReactDOM, useState, useEffect, useRef, useMemo, useCallback, useContext, useReducer, Fragment);
      const rootEl = document.getElementById('root');
      if (RootComp) {
        ReactDOM.createRoot(rootEl).render(React.createElement(RootComp));
      } else {
        showPreviewError('Define a component named App (e.g. export default function App() { ... }).');
      }
    } catch (err) {
      showPreviewError(err);
    }
  </script>
</body>
</html>`;
}
