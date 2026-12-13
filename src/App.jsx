import React, { useState, useEffect, useCallback, useMemo } from "react";
import Editor from "@monaco-editor/react";
import {
  Play, Bot, Folder, FileCode, X,
  ArrowLeft, Send, Sun, Moon, Loader2,
  Plus, Save, Trash2, FolderOpen, Pencil, Check, Eraser
} from "lucide-react";
import {
  LANGUAGE_CONFIG,
  inferLanguageFromFilename,
  buildRenamedFilePath,
  formatExecutionResult,
  buildReactPreviewHtml,
} from "./ideHelpers";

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

// --- SPLASH BUTTON COMPONENT ---
const SplashButton = ({ children, onClick, className, style }) => {
  const canvasRef = React.useRef(null);
  const splatsRef = React.useRef([]);

  const handleMouseMove = (e) => {
    const rect = e.currentTarget.getBoundingClientRect();
    const x = e.clientX - rect.left;
    const y = e.clientY - rect.top;

    splatsRef.current.push({
      x, y,
      color: `hsla(${Math.random() * 60 + 200}, 100%, 75%, 0.6)`,
      size: Math.random() * 15 + 5,
      life: 1
    });
  };

  React.useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    let animationId;

    const resize = () => {
      if (!canvas.parentElement) return;
      canvas.width = canvas.parentElement.offsetWidth;
      canvas.height = canvas.parentElement.offsetHeight;
    };
    resize();
    window.addEventListener("resize", resize);

    const draw = () => {
      ctx.clearRect(0, 0, canvas.width, canvas.height);
      const splats = splatsRef.current;

      for (let i = splats.length - 1; i >= 0; i--) {
        const s = splats[i];
        ctx.globalAlpha = s.life;
        ctx.fillStyle = s.color;
        ctx.beginPath();
        ctx.arc(s.x, s.y, s.size, 0, Math.PI * 2);
        ctx.fill();

        s.life -= 0.05;
        s.size += 0.5;
        if (s.life <= 0) splats.splice(i, 1);
      }
      ctx.globalAlpha = 1;
      animationId = requestAnimationFrame(draw);
    };
    draw();

    return () => {
      window.removeEventListener("resize", resize);
      cancelAnimationFrame(animationId);
    };
  }, []);

  return (
    <div
      style={{ position: "relative", display: "inline-block", overflow: "hidden", borderRadius: style?.borderRadius || 30, ...style }}
      onMouseMove={handleMouseMove}
    >
      <canvas ref={canvasRef} style={{ position: "absolute", top: 0, left: 0, pointerEvents: "none", zIndex: 1 }} />
      <button className={className} onClick={onClick} style={{ margin: 0, position: "relative", zIndex: 5 }}>
        {children}
      </button>
    </div>
  );
};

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
          onClose={() => setShowAuthModal(false)}
          onAuthSuccess={handleAuthSuccess}
        />
      )}
    </>
  );
}

// --- AUTH MODAL ---
function AuthModal({ onClose, onAuthSuccess }) {
  const [authMode, setAuthMode] = useState("login");
  const [usernameInput, setUsernameInput] = useState("");
  const [identifierInput, setIdentifierInput] = useState("");
  const [passwordInput, setPasswordInput] = useState("");
  const [authError, setAuthError] = useState("");
  const [isAuthLoading, setIsAuthLoading] = useState(false);

  useEffect(() => {
    const onKeyDown = (e) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [onClose]);

  const handleAuthSubmit = async (e) => {
    e.preventDefault();
    if (isAuthLoading) return;
    setAuthError("");
    setIsAuthLoading(true);
    try {
      const endpoint = authMode === "login" ? "/api/auth/login" : "/api/auth/register";
      const payload =
        authMode === "login"
          ? { identifier: identifierInput.trim(), password: passwordInput }
          : {
              username: usernameInput.trim(),
              email: identifierInput.trim(),
              password: passwordInput,
            };

      const res = await fetch(`${API_BASE}${endpoint}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setAuthError(data.error || "Authentication failed.");
        return;
      }
      onAuthSuccess(data.token, data.user);
    } catch {
      setAuthError("Unable to connect to authentication server.");
    } finally {
      setIsAuthLoading(false);
    }
  };

  return (
    <div style={{ position: "fixed", top: 0, left: 0, width: "100%", height: "100%", zIndex: 9999, display: "flex", justifyContent: "center", alignItems: "center", background: "rgba(0,0,0,0.6)", backdropFilter: "blur(10px)", WebkitBackdropFilter: "blur(10px)", padding: 16 }}>
      <div role="dialog" aria-modal="true" aria-labelledby="auth-modal-title" style={{ background: "var(--card-bg)", padding: "36px 32px", borderRadius: 24, width: "100%", maxWidth: 420, border: "1px solid var(--border)", boxShadow: "0 25px 50px -12px rgba(0,0,0,0.5)", position: "relative" }}>
        <button type="button" onClick={onClose} aria-label="Close authentication modal" style={{ position: "absolute", top: 20, right: 20, background: "transparent", border: "none", color: "var(--text-secondary)", cursor: "pointer" }}><X size={20} /></button>
        <h2 id="auth-modal-title" style={{ marginBottom: 8, fontSize: "1.75rem", color: "var(--text-primary)", fontWeight: "800", letterSpacing: "-0.5px" }}>
          {authMode === "login" ? "Welcome Back" : "Create Account"}
        </h2>
        <p style={{ color: "var(--text-secondary)", marginBottom: 22, fontSize: "0.95rem" }}>
          {authMode === "login" ? "Sign in to sync your workspaces and multi-file projects." : "Register to save and manage your projects."}
        </p>

        {authError && (
          <div style={{ marginBottom: 16, padding: "10px 12px", borderRadius: 10, background: "rgba(239,68,68,0.12)", border: "1px solid rgba(239,68,68,0.35)", color: "#ef4444", fontSize: "0.85rem" }}>
            {authError}
          </div>
        )}

        <form onSubmit={handleAuthSubmit} style={{ display: "flex", flexDirection: "column", gap: 14 }}>
          {authMode === "register" && (
            <input
              type="text"
              required
              minLength={3}
              maxLength={50}
              aria-label="Username"
              placeholder="Username (letters, digits, _ or -)"
              value={usernameInput}
              onChange={(e) => setUsernameInput(e.target.value)}
              style={s.authInput}
            />
          )}
          <input
            type={authMode === "register" ? "email" : "text"}
            required
            aria-label={authMode === "register" ? "Email address" : "Email or username"}
            placeholder={authMode === "register" ? "Email address" : "Email or username"}
            value={identifierInput}
            onChange={(e) => setIdentifierInput(e.target.value)}
            style={s.authInput}
          />
          <input
            type="password"
            required
            minLength={8}
            aria-label="Password"
            placeholder="Password (min 8 chars)"
            value={passwordInput}
            onChange={(e) => setPasswordInput(e.target.value)}
            style={s.authInput}
          />
          <button type="submit" disabled={isAuthLoading} className="cta-btn pulse-glow-btn" style={{ width: "100%", justifyContent: "center", padding: 15, marginTop: 8, borderRadius: 12, border: "none", fontSize: "1rem", fontWeight: "600", opacity: isAuthLoading ? 0.7 : 1 }}>
            {isAuthLoading ? "Please wait..." : (authMode === "login" ? "Sign In" : "Create Account")}
          </button>
        </form>
        <p style={{ color: "var(--text-secondary)", marginTop: 22, fontSize: "0.85rem", textAlign: "center" }}>
          {authMode === "login" ? "Don't have an account? " : "Already have an account? "}
          <a
            href="#"
            style={{ color: "#3b82f6", textDecoration: "none", fontWeight: "600" }}
            onClick={(e) => {
              e.preventDefault();
              setAuthError("");
              setAuthMode(authMode === "login" ? "register" : "login");
            }}
          >
            {authMode === "login" ? "Sign up" : "Sign in"}
          </a>
        </p>
      </div>
    </div>
  );
}

// --- LANDING PAGE ---
function LandingPage({ onSelectLang, theme, toggleTheme, currentUser, onOpenAuth, onLogout }) {
  const [text, setText] = useState("");
  const [activeTab, setActiveTab] = useState("home");
  const fullText = "Code online with CodeAnywhere!";

  useEffect(() => {
    let i = 0;
    const timer = setInterval(() => {
      setText(fullText.slice(0, i));
      i++;
      if (i > fullText.length) clearInterval(timer);
    }, 100);
    return () => clearInterval(timer);
  }, []);

  return (
    <div className="landing-container" style={s.landingContainer}>
      <div className="bg-glow-1"></div>
      <div className="bg-glow-2"></div>

      <div style={s.topNav}>
         <div style={{fontWeight: "bold", fontSize: 24, letterSpacing: "-0.5px"}}>CodeAnywhere</div>
         <div className="nav-links">
            <a href="#" className={activeTab === "home" ? "nav-active" : ""} onClick={(e) => { e.preventDefault(); setActiveTab("home"); }}>Home</a>
            <a href="#" className={activeTab === "features" ? "nav-active" : ""} onClick={(e) => { e.preventDefault(); setActiveTab("features"); }}>Features</a>
            <a href="#" className={activeTab === "languages" ? "nav-active" : ""} onClick={(e) => { e.preventDefault(); setActiveTab("languages"); }}>Languages</a>
            <a href="#" className={activeTab === "about" ? "nav-active" : ""} onClick={(e) => { e.preventDefault(); setActiveTab("about"); }}>About</a>
         </div>
         <div style={{ display: "flex", alignItems: "center", gap: 15 }}>
            <button onClick={toggleTheme} style={s.iconBtn} title="Toggle theme">
               {theme === "light" ? <Moon size={20} /> : <Sun size={20} />}
            </button>
            {currentUser ? (
              <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
                <span style={{ fontSize: "0.9rem", fontWeight: 600, color: "var(--text-primary)" }}>
                  {currentUser.username}
                </span>
                <button className="sign-in-btn" onClick={onLogout} title="Sign Out">
                  Sign Out
                </button>
              </div>
            ) : (
              <button className="sign-in-btn" onClick={onOpenAuth}>
                Sign In
              </button>
            )}
         </div>
      </div>

      {activeTab === "home" && (
        <div style={{ textAlign: "center", marginTop: 60, padding: "0 16px" }}>
          <h1 style={{ fontSize: "2.5rem", marginBottom: 10 }}>
            <span className="typewriter">{text}</span>
          </h1>
          <p style={{ fontSize: "1.25rem", fontWeight: "500", textShadow: "0 2px 10px rgba(0,0,0,0.15)", color: "var(--text-secondary)", marginBottom: 30 }}>
            A powerful, simple, and fast online compiler for everyone.
          </p>

          <button className="cta-btn pulse-glow-btn" onClick={() => onSelectLang("javascript")}>
            <Play size={18} fill="currentColor" /> Start Coding
          </button>

          <div style={{ marginTop: 80, marginBottom: 20, fontSize: "0.85rem", textTransform: "uppercase", letterSpacing: "1.5px", fontWeight: "700", color: "var(--text-secondary)", opacity: 0.8 }}>
            Choose your language
          </div>

          <div className="card-grid">
            <LangCard id="python" name="Python" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/python/python-original.svg" onClick={onSelectLang} />
            <LangCard id="javascript" name="JavaScript" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/javascript/javascript-original.svg" onClick={onSelectLang} />
            <LangCard id="java" name="Java" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/java/java-original.svg" onClick={onSelectLang} />
            <LangCard id="cpp" name="C++" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/cplusplus/cplusplus-original.svg" onClick={onSelectLang} />
            <LangCard id="react" name="React" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/react/react-original.svg" onClick={onSelectLang} />
          </div>
        </div>
      )}

      {activeTab === "features" && (
        <div className="features-view" style={{ textAlign: "center", marginTop: 80, padding: "0 20px", position: "relative", minHeight: "60vh", overflow: "hidden" }}>
          <AntigravityParticleField />
          <div className="coming-blob-1"></div>
          <div className="coming-blob-2"></div>

          <div style={{ position: "relative", zIndex: 10 }}>
            <h1 className="feature-title" style={{ animation: "scaleIn 1s cubic-bezier(0.16, 1, 0.3, 1) forwards", opacity: 0 }}>
              Revolutionary capabilities<br/>
              <span className="shimmer-text" style={{ position: "relative", display: "inline-block", marginTop: "10px" }}>Coming Soon</span>
            </h1>
            <p style={{ fontSize: "1.15rem", color: "var(--text-secondary)", maxWidth: 600, margin: "20px auto 40px", lineHeight: 1.6, animation: "fadeInUp 0.8s ease forwards", animationDelay: "0.2s", opacity: 0 }}>
              We're building the ultimate cloud developer experience. Soon, you'll be able to collaborate with multi-player editing, deploy to the edge in seconds, and utilize personalized AI agents completely natively.
            </p>
            <button className="cta-btn pulse-glow-btn" onClick={() => setActiveTab("home")} style={{ padding: "14px 32px", fontSize: "1rem", animation: "fadeInUp 0.8s ease forwards", animationDelay: "0.4s", opacity: 0 }}>
              <ArrowLeft size={16} /> Return to Home
            </button>
          </div>
        </div>
      )}

      {activeTab === "languages" && (
        <div style={{ textAlign: "center", marginTop: 70, position: "relative", minHeight: "60vh", animation: "pageFadeIn 0.8s ease-out forwards" }}>
          <div style={{ marginBottom: 15, fontSize: "0.8rem", textTransform: "uppercase", letterSpacing: "1.5px", fontWeight: "700", color: "var(--text-secondary)", opacity: 0.8 }}>
            Ecosystem
          </div>
          <h1 className="about-title" style={{ fontSize: "3.5rem", marginBottom: 15 }}>
            Supported Languages
          </h1>
          <p style={{ fontSize: "1.15rem", color: "var(--text-secondary)", marginBottom: 50, maxWidth: 600, margin: "0 auto 50px", lineHeight: 1.6, opacity: 0.85 }}>
            Compile, run, and ship applications directly in the browser. Powered by instant edge containers and deep intelligence.
          </p>

          <div className="card-grid" style={{ marginTop: 0 }}>
            <LangCard id="python" name="Python" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/python/python-original.svg" onClick={onSelectLang} />
            <LangCard id="javascript" name="JavaScript" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/javascript/javascript-original.svg" onClick={onSelectLang} />
            <LangCard id="typescript" name="TypeScript" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/typescript/typescript-original.svg" onClick={onSelectLang} />
            <LangCard id="java" name="Java" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/java/java-original.svg" onClick={onSelectLang} />
            <LangCard id="cpp" name="C++" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/cplusplus/cplusplus-original.svg" onClick={onSelectLang} />
            <LangCard id="c" name="C" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/c/c-original.svg" onClick={onSelectLang} />
            <LangCard id="go" name="Go" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/go/go-original.svg" onClick={onSelectLang} />
            <LangCard id="rust" name="Rust" icon="https://cdn.jsdelivr.net/gh/devicons/devicon@latest/icons/rust/rust-original.svg" onClick={onSelectLang} />
            <LangCard id="ruby" name="Ruby" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/ruby/ruby-original.svg" onClick={onSelectLang} />
            <LangCard id="php" name="PHP" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/php/php-original.svg" onClick={onSelectLang} />
            <LangCard id="react" name="React" icon="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/react/react-original.svg" onClick={onSelectLang} />
          </div>

          <button className="cta-btn" onClick={() => setActiveTab("home")} style={{ marginTop: 20, marginBottom: 60 }}>
             <ArrowLeft size={16} /> Return home
          </button>
        </div>
      )}

      {activeTab === "about" && (
        <div className="about-view" style={{ textAlign: "center", marginTop: 40, padding: "0 20px", position: "relative", minHeight: "60vh", display: "flex", justifyContent: "center", alignItems: "center" }}>
          <div style={{ position: "absolute", top: "50%", left: "50%", transform: "translate(-50%, -50%)", width: 600, height: 600, background: "radial-gradient(circle, rgba(139, 92, 246, 0.12) 0%, transparent 60%)", filter: "blur(70px)", pointerEvents: "none", zIndex: 0 }}></div>

          <div className="about-card" style={{ position: "relative", zIndex: 10, background: "var(--card-bg)", padding: "40px 30px", borderRadius: 24, maxWidth: 650, margin: "0 auto", backdropFilter: "blur(20px)", WebkitBackdropFilter: "blur(20px)", border: "1px solid var(--glass-border)", boxShadow: "0 20px 50px rgba(0, 0, 0, 0.08)", overflow: "hidden", animation: "pageFadeIn 0.8s ease-out forwards", opacity: 0 }}>
            <AntigravityParticleField />

            <div style={{ position: "relative", zIndex: 5, display: "flex", flexDirection: "column", alignItems: "center" }}>
              <div style={{ marginBottom: 15, fontSize: "0.8rem", textTransform: "uppercase", letterSpacing: "1.5px", fontWeight: "700", color: "var(--text-secondary)", opacity: 0.8 }}>
                About
              </div>
              <h1 className="about-title">CodeAnywhere</h1>

              <p style={{ fontSize: "1.1rem", color: "var(--text-secondary)", lineHeight: 1.9, marginBottom: 20, textAlign: "center", maxWidth: 550, opacity: 0.85 }}>
                 CodeAnywhere is a next-generation, lightning-fast cloud IDE designed to break down the barriers of software development. Our mission is to provide developers with a frictionless, instantaneously available coding environment accessible from any browser.
              </p>

              <p style={{ fontSize: "1.1rem", color: "var(--text-secondary)", lineHeight: 1.9, marginBottom: 40, textAlign: "center", maxWidth: 550, opacity: 0.85 }}>
                 Powered by advanced AI pair programming via Google's Gemini API, secure edge-containers, and an obsessively refined user interface, CodeAnywhere lets you compile, run, and ship code at anti-gravity speeds. Welcome to the future of development.
              </p>

              <SplashButton className="cta-btn" onClick={() => setActiveTab("home")} style={{ marginTop: 10 }}>
                <ArrowLeft size={18} /> Return home
              </SplashButton>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

// --- ANTIGRAVITY PARTICLE SYSTEM ---
const AntigravityParticleField = () => {
  const canvasRef = React.useRef(null);

  React.useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    let animationFrameId;

    const resize = () => {
      if (canvas.parentElement) {
        canvas.width = canvas.parentElement.clientWidth;
        canvas.height = canvas.parentElement.clientHeight;
      }
    };
    window.addEventListener("resize", resize);
    setTimeout(resize, 0);

    const particles = [];
    const numParticles = 250;
    const colors = ["#fca5a5", "#fde047", "#86efac", "#93c5fd", "#c4b5fd", "#f9a8d4", "#5eead4"];

    for (let i = 0; i < numParticles; i++) {
      const angle = Math.random() * Math.PI * 2;
      const radius = Math.random() * 400;

      particles.push({
        x: canvas.width / 2 + Math.cos(angle) * radius,
        y: canvas.height / 2 + Math.sin(angle) * radius,
        vx: (Math.random() - 0.5) * 0.3 + Math.cos(angle) * (0.1 + Math.random() * 0.2),
        vy: (Math.random() - 0.5) * 0.3 + Math.sin(angle) * (0.1 + Math.random() * 0.2),
        color: colors[Math.floor(Math.random() * colors.length)],
        size: Math.random() * 2 + 0.5,
        alpha: Math.random() * 0.4 + 0.1
      });
    }

    const render = () => {
      ctx.clearRect(0, 0, canvas.width, canvas.height);

      const cx = canvas.width / 2;
      const cy = canvas.height / 2;

      particles.forEach((p) => {
        p.x += p.vx;
        p.y += p.vy;

        const dx = p.x - cx;
        const dy = p.y - cy;
        const dist = Math.sqrt(dx * dx + dy * dy);
        if (dist > Math.max(canvas.width, canvas.height)) {
          p.x = cx;
          p.y = cy;
        }

        ctx.beginPath();
        ctx.arc(p.x, p.y, p.size, 0, Math.PI * 2);
        ctx.fillStyle = p.color;

        const fade = Math.max(0, 1 - dist / Math.max(canvas.width, canvas.height));
        ctx.globalAlpha = p.alpha * fade;

        ctx.fill();
      });

      animationFrameId = window.requestAnimationFrame(render);
    };

    render();

    return () => {
      window.removeEventListener("resize", resize);
      window.cancelAnimationFrame(animationFrameId);
    };
  }, []);

  return (
    <canvas
      ref={canvasRef}
      style={{
        position: "absolute",
        top: 0,
        left: 0,
        width: "100%",
        height: "100%",
        pointerEvents: "none",
        zIndex: -1,
        opacity: 0.45
      }}
    />
  );
};

function LangCard({ id, name, icon, onClick }) {
  return (
    <div className={`lang-card ${id}`} onClick={() => onClick(id)}>
      {id === "python" && <div className="badge popular">Popular</div>}
      {id === "react" && <div className="badge trending">Trending</div>}
      <img src={icon} alt={name} width={40} height={40} />
      <div style={{ display: "flex", flexDirection: "column", alignItems: "flex-start", gap: 2, paddingRight: 64 }}>
        <span style={{ fontSize: "1.1rem", fontWeight: "600", color: "var(--text-primary)" }}>{name}</span>
        <span className="card-subtitle" style={{ color: "var(--text-primary)", opacity: 0.85 }}>Click to open editor</span>
      </div>
    </div>
  );
}

// --- EDITOR PAGE ---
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
  const [execStatus, setExecStatus] = useState("idle"); // idle | running | success | error | timeout
  const [lastError, setLastError] = useState("");
  const [isRunning, setIsRunning] = useState(false);
  const [activeSidebar, setActiveSidebar] = useState("explorer");
  const [execEngine, setExecEngine] = useState(null);
  const [previewNonce, setPreviewNonce] = useState(0);

  const [aiPrompt, setAiPrompt] = useState("");
  const [aiResponse, setAiResponse] = useState("");
  const [isAiLoading, setIsAiLoading] = useState(false);

  // Saved projects & multi-file workspace state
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

  // Keep sessionStorage synced so refresh restores language, project, and active file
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

  // --- RUN LOGIC ---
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

  // Keyboard shortcuts: Ctrl/Cmd+S to save, Ctrl/Cmd+Enter to run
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

  // Warn user before leaving/reloading with unsaved changes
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

  // --- AI LOGIC (routed through Spring Boot /api/ai/* endpoints) ---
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
      {/* ACTIVITY BAR */}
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
          style={{...s.navBtn, marginBottom: 20}}
          title="Back Home"
        >
          <ArrowLeft size={20} />
        </button>
        <NavBtn icon={<Folder />} active={activeSidebar === "explorer"} onClick={() => setActiveSidebar(activeSidebar === "explorer" ? null : "explorer")} title="Explorer" />
        <NavBtn icon={<Bot />} active={activeSidebar === "ai"} onClick={() => setActiveSidebar(activeSidebar === "ai" ? null : "ai")} title="Gemini AI" />
        <div style={{flex: 1}}></div>
        <button type="button" onClick={toggleTheme} aria-label="Toggle Theme" style={s.navBtn} title="Toggle Theme">
          {theme === "light" ? <Moon size={20} /> : <Sun size={20} />}
        </button>
      </div>

      {/* SIDEBAR PANEL */}
      {activeSidebar && (
        <div className="ide-sidebar-panel" style={s.sidebarPanel}>
          <div style={s.sidebarHeader}>
            {activeSidebar.toUpperCase()}
            <button type="button" onClick={() => setActiveSidebar(null)} aria-label="Close sidebar" style={s.iconCloseBtn}>
              <X size={16} />
            </button>
          </div>

          {activeSidebar === "explorer" && (
            <div style={{padding: 10, overflowY: "auto", flex: 1, display: "flex", flexDirection: "column", gap: 10}}>
              <div style={s.fileItem} className="active">
                <FileCode size={16} color="var(--accent)"/>
                <span style={{overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap"}}>
                  {activeFile ? `${activeFile.fileName}${dirtyFiles[activeFile.id] ? " *" : ""}` : (activeLangConfig.filename || `main${activeLangConfig.extension || ""}`)}
                </span>
              </div>

              {!currentUser ? (
                <div style={{fontSize: 12, color: "var(--text-secondary)", padding: "10px", borderTop: "1px solid var(--border)", lineHeight: 1.5, display: "flex", flexDirection: "column", gap: 8}}>
                  <span>Sign in to save multi-file projects to your account.</span>
                  <button type="button" onClick={onOpenAuth} style={s.sidebarAuthBtn}>
                    Sign In / Register
                  </button>
                </div>
              ) : (
                <div style={{borderTop: "1px solid var(--border)", paddingTop: 10, display: "flex", flexDirection: "column", gap: 8}}>
                  <div style={{fontSize: 11, fontWeight: "bold", color: "var(--text-secondary)", letterSpacing: "0.5px"}}>
                    SAVED PROJECTS ({projects.length})
                  </div>

                  {projectError && (
                    <div style={{fontSize: 11, color: "#ef4444", background: "rgba(239,68,68,0.1)", padding: "6px 8px", borderRadius: 6}}>
                      {projectError}
                    </div>
                  )}
                  {projectStatus && (
                    <div style={{fontSize: 11, color: "#22c55e", background: "rgba(34,197,94,0.1)", padding: "6px 8px", borderRadius: 6}}>
                      {projectStatus}
                    </div>
                  )}

                  <form onSubmit={handleCreateProject} style={{display: "flex", gap: 4}}>
                    <input
                      aria-label="New project name"
                      style={{...s.input, fontSize: 12, padding: 6}}
                      value={newProjectName}
                      onChange={(e) => setNewProjectName(e.target.value)}
                      placeholder="New project..."
                    />
                    <button type="submit" disabled={isProjectLoading} style={s.smallIconBtn} title="Create Project" aria-label="Create Project">
                      <Plus size={14}/>
                    </button>
                  </form>

                  <div style={{display: "flex", flexDirection: "column", gap: 4}}>
                    {projects.map((p) => (
                      <div key={p.id} style={{display: "flex", alignItems: "center", justifyContent: "space-between", gap: 4, padding: "5px 8px", borderRadius: 6, background: activeProject?.id === p.id ? "rgba(59,130,246,0.14)" : "transparent"}}>
                        {renamingProjectId === p.id ? (
                          <div style={{display: "flex", alignItems: "center", gap: 4, flex: 1}}>
                            <input
                              autoFocus
                              aria-label="Rename project"
                              style={{...s.input, fontSize: 12, padding: "3px 6px"}}
                              value={renameProjectInput}
                              onChange={(e) => setRenameProjectInput(e.target.value)}
                              onKeyDown={(e) => {
                                if (e.key === "Enter") handleRenameProject(p.id);
                                if (e.key === "Escape") setRenamingProjectId(null);
                              }}
                            />
                            <button type="button" aria-label="Confirm rename project" style={{...s.tinyActionBtn, color: "#22c55e"}} onClick={() => handleRenameProject(p.id)}>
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
                              onClick={() => openProject(p.id)}
                              style={s.explorerItemBtn}
                              title={`Open project ${p.name}`}
                            >
                              <FolderOpen size={13}/> {p.name}
                            </button>
                            <div style={{display: "flex", alignItems: "center", gap: 6}}>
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
                                onClick={() => handleDeleteProject(p.id)}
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
                    <div style={{borderTop: "1px solid var(--border)", paddingTop: 8, display: "flex", flexDirection: "column", gap: 6}}>
                      <div style={{fontSize: 11, fontWeight: "bold", color: "var(--text-secondary)", overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap"}}>
                        FILES — {activeProject.name}
                      </div>
                      <form onSubmit={handleAddFile} style={{display: "flex", gap: 4}}>
                        <input
                          aria-label="New file name"
                          style={{...s.input, fontSize: 12, padding: 6}}
                          value={newFileName}
                          onChange={(e) => setNewFileName(e.target.value)}
                          placeholder="Add file (e.g. app.py)"
                        />
                        <button type="submit" disabled={isProjectLoading} style={s.smallIconBtn} title="Add File" aria-label="Add File">
                          <Plus size={14}/>
                        </button>
                      </form>
                      {(activeProject.files || []).map((f) => (
                        <div key={f.id} style={{display: "flex", alignItems: "center", justifyContent: "space-between", gap: 4, padding: "4px 8px", borderRadius: 6, background: activeFile?.id === f.id ? "rgba(59,130,246,0.14)" : "transparent"}}>
                          {renamingFileId === f.id ? (
                            <div style={{display: "flex", alignItems: "center", gap: 4, flex: 1}}>
                              <input
                                autoFocus
                                aria-label="Rename file"
                                style={{...s.input, fontSize: 12, padding: "3px 6px"}}
                                value={renameFileInput}
                                onChange={(e) => setRenameFileInput(e.target.value)}
                                onKeyDown={(e) => {
                                  if (e.key === "Enter") handleRenameFile(f);
                                  if (e.key === "Escape") setRenamingFileId(null);
                                }}
                              />
                              <button type="button" aria-label="Confirm rename file" style={{...s.tinyActionBtn, color: "#22c55e"}} onClick={() => handleRenameFile(f)}>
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
                                onClick={() => selectProjectFile(f)}
                                style={s.explorerItemBtn}
                                title={`Open ${f.fileName}`}
                              >
                                <FileCode size={13}/> {f.fileName}{dirtyFiles[f.id] ? " *" : ""}
                              </button>
                              <div style={{display: "flex", alignItems: "center", gap: 6}}>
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
                                  onClick={() => handleDeleteFile(f.id)}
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
          )}

          {activeSidebar === "ai" && (
            <div style={{display: "flex", flexDirection: "column", height: "100%", minHeight: 0}}>
               <div style={{display: "flex", flexWrap: "wrap", gap: 6, padding: "8px 10px", borderBottom: "1px solid var(--border)"}}>
                 <button type="button" disabled={isAiLoading} onClick={() => callAiEndpoint("explain")} style={s.aiChipBtn}>Explain</button>
                 <button type="button" disabled={isAiLoading} onClick={() => callAiEndpoint("debug")} style={s.aiChipBtn}>Debug</button>
                 <button type="button" disabled={isAiLoading} onClick={() => callAiEndpoint("optimize")} style={s.aiChipBtn}>Optimize</button>
                 <button type="button" disabled={isAiLoading} onClick={() => callAiEndpoint("generate-tests")} style={s.aiChipBtn}>Tests</button>
               </div>
               <div style={{flex: 1, padding: 15, overflowY: "auto", fontSize: 13, whiteSpace: "pre-wrap", lineHeight: 1.5}}>
                 {aiResponse || "Ask Gemini anything about your code, or use a quick action above."}
               </div>
               <div style={{padding: 10, borderTop: "1px solid var(--border)"}}>
                 <div style={{display: "flex", gap: 5}}>
                    <input style={s.input} value={aiPrompt} onChange={(e) => setAiPrompt(e.target.value)} placeholder="Ask..." onKeyDown={(e) => e.key === "Enter" && handleAskAI()}/>
                    <button onClick={handleAskAI} disabled={isAiLoading} style={s.sendBtn}>{isAiLoading ? <Loader2 className="spin" size={14}/> : <Send size={14}/>}</button>
                 </div>
               </div>
            </div>
          )}
        </div>
      )}

      {/* MAIN EDITOR AREA */}
      <div style={{flex: 1, display: "flex", flexDirection: "column", minWidth: 0, minHeight: 0}}>
        <header className="ide-header" style={s.header}>
           <div style={{display: "flex", alignItems: "center", gap: 10, minWidth: 0}}>
             <select
               aria-label="Language"
               value={activeLangConfig.id}
               onChange={(e) => handleLanguageSwitch(e.target.value)}
               style={s.langSelect}
             >
               {Object.values(LANGUAGE_CONFIG).map((cfg) => (
                 <option key={cfg.id} value={cfg.id}>
                   {cfg.name}
                 </option>
               ))}
             </select>
             {activeFile && (
               <span style={{fontSize: 12, color: "var(--text-secondary)", overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap"}}>
                 {activeFile.filePath}
               </span>
             )}
           </div>
           <div style={{display: "flex", alignItems: "center", gap: 8}}>
             {currentUser ? (
               <>
                 <span style={{fontSize: 12, color: "var(--text-secondary)"}}>{currentUser.username}</span>
                 <button onClick={onLogout} style={s.saveBtn} title="Sign Out">Sign Out</button>
               </>
             ) : (
               <button onClick={onOpenAuth} style={s.saveBtn} title="Sign In">Sign In</button>
             )}
             {activeFile && (
               <button onClick={handleSaveActiveFile} disabled={isProjectLoading} style={s.saveBtn} title="Save (Ctrl+S)">
                 <Save size={14}/> {dirtyFiles[activeFile.id] ? "Save *" : "Save"}
               </button>
             )}
             <button onClick={handleRun} disabled={isRunning} style={s.runBtn} title="Run (Ctrl+Enter)">
               {isRunning ? <Loader2 className="spin" size={16}/> : <Play size={16}/>} Run
             </button>
           </div>
        </header>

        {/* EDITOR TABS BAR */}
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
                  <X size={12} style={{opacity: 0.7}} onClick={(e) => closeTab(tab.id, e)} />
                </div>
              );
            })}
          </div>
        )}

        <div style={{flex: 1, display: "flex", flexDirection: "column", minHeight: 0}}>
          <div style={{flex: "0 0 65%", minHeight: 180}}>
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
              }}
            />
          </div>

          <div style={s.outputPanel}>
            <div style={s.outputHeader}>
              <div style={{display: "flex", alignItems: "center", gap: 10}}>
                <span>Output</span>
                <span style={{fontSize: 11, fontWeight: 600, padding: "2px 8px", borderRadius: 999, color: statusBadge.color, background: statusBadge.bg}}>
                  {statusBadge.label}
                </span>
                {!activeLangConfig.isWeb && (
                  <button
                    type="button"
                    onClick={() => setShowStdin(!showStdin)}
                    style={s.stdinToggleBtn}
                    title="Provide standard input (stdin) to your program"
                  >
                    {showStdin ? "Hide Stdin" : "Stdin"}
                  </button>
                )}
              </div>
              <div style={{display: "flex", alignItems: "center", gap: 8}}>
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
                  onClick={() => {
                    setOutput("Ready to run...");
                    setExecStatus("idle");
                    setExecEngine(null);
                  }}
                  style={s.stdinToggleBtn}
                  title="Clear output"
                >
                  <Eraser size={12} /> Clear
                </button>
              </div>
            </div>
            {showStdin && !activeLangConfig.isWeb && (
              <textarea
                value={stdinInput}
                onChange={(e) => setStdinInput(e.target.value)}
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
                style={{width: "100%", height: "100%", border: "none", background: "white"}}
              />
            ) : (
              <pre style={{...s.terminal, color: execStatus === "error" ? "#ef4444" : "var(--text-primary)"}}>{output}</pre>
            )}
          </div>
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
    style={{...s.navBtn, color: active ? "var(--accent)" : "var(--text-secondary)", borderLeft: active ? "3px solid var(--accent)" : "3px solid transparent"}}
  >
    {icon}
  </button>
);

// --- STYLES ---
const s = {
  landingContainer: { minHeight: "100vh", display: "flex", flexDirection: "column", background: "var(--bg-primary)" },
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
  tabsBar: { display: "flex", alignItems: "center", overflowX: "auto", background: "var(--bg-secondary)", borderBottom: "1px solid var(--border)", flexShrink: 0, height: 34 },
  tabItem: { display: "flex", alignItems: "center", gap: 6, padding: "0 12px", height: "100%", fontSize: 12, cursor: "pointer", borderRight: "1px solid var(--border)", whiteSpace: "nowrap" },
  runBtn: { background: "var(--accent)", color: "white", border: "none", padding: "7px 16px", borderRadius: 6, cursor: "pointer", display: "flex", gap: 6, alignItems: "center", fontWeight: "600", fontSize: 13 },
  outputPanel: { flex: 1, minHeight: 140, borderTop: "1px solid var(--border)", display: "flex", flexDirection: "column", background: "var(--bg-primary)", overflow: "hidden" },
  outputHeader: { padding: "6px 15px", flexShrink: 0, fontSize: 12, fontWeight: "bold", background: "var(--bg-secondary)", borderBottom: "1px solid var(--border)", display: "flex", alignItems: "center", justifyContent: "space-between" },
  engineBadgeDocker: { fontSize: 11, fontWeight: 600, padding: "2px 8px", borderRadius: 999, background: "rgba(56,189,248,0.15)", color: "#0ea5e9", border: "1px solid rgba(56,189,248,0.3)", letterSpacing: "0.2px" },
  engineBadgePiston: { fontSize: 11, fontWeight: 600, padding: "2px 8px", borderRadius: 999, background: "rgba(139,92,246,0.15)", color: "var(--accent-secondary)", border: "1px solid rgba(139,92,246,0.3)", letterSpacing: "0.2px" },
  terminal: { flex: 1, margin: 0, padding: 15, fontFamily: "'JetBrains Mono', monospace", fontSize: 13, lineHeight: 1.5, overflow: "auto", whiteSpace: "pre-wrap" },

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
