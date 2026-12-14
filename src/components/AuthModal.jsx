import React, { useState, useEffect, useRef, useCallback } from "react";
import { AlertCircle, CheckCircle2, Eye, EyeOff, Loader2, Lock, Mail, Terminal, User, X } from "lucide-react";

const GOOGLE_GSI_SRC = "https://accounts.google.com/gsi/client";

function GoogleLogoIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true" style={{ flexShrink: 0 }}>
      <path
        fill="#4285F4"
        d="M23.745 12.27c0-.7-.06-1.4-.19-2.07H12v4.51h6.6c-.29 1.52-1.14 2.82-2.4 3.68v3.05h3.88c2.27-2.09 3.665-5.17 3.665-9.17z"
      />
      <path
        fill="#34A853"
        d="M12 24c3.24 0 5.95-1.08 7.93-2.91l-3.88-3.05c-1.08.72-2.45 1.16-4.05 1.16-3.12 0-5.77-2.11-6.72-4.96H1.29v3.14C3.26 21.3 7.31 24 12 24z"
      />
      <path
        fill="#FBBC05"
        d="M5.28 14.24c-.24-.72-.38-1.49-.38-2.24s.14-1.52.38-2.24V6.62H1.29C.47 8.24 0 10.06 0 12s.47 3.76 1.29 5.38l3.99-3.14z"
      />
      <path
        fill="#EA4335"
        d="M12 4.75c1.77 0 3.35.61 4.6 1.8l3.42-3.42C17.95 1.19 15.24 0 12 0 7.31 0 3.26 2.7 1.29 6.62l3.99 3.14c.95-2.85 3.6-4.96 6.72-4.96z"
      />
    </svg>
  );
}

export default function AuthModal({ onClose, onAuthSuccess, apiBase = "" }) {
  const [authMode, setAuthMode] = useState("login");
  const [usernameInput, setUsernameInput] = useState("");
  const [identifierInput, setIdentifierInput] = useState("");
  const [passwordInput, setPasswordInput] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [authError, setAuthError] = useState("");
  const [isAuthLoading, setIsAuthLoading] = useState(false);
  const [googleConfig, setGoogleConfig] = useState({ loaded: false, enabled: false, clientId: null });
  const [googleButtonReady, setGoogleButtonReady] = useState(false);
  const [googleSdkError, setGoogleSdkError] = useState(false);
  const googleBtnRef = useRef(null);

  const switchMode = (nextMode) => {
    if (nextMode === authMode || isAuthLoading) return;
    setAuthError("");
    setAuthMode(nextMode);
  };

  useEffect(() => {
    const onKeyDown = (e) => {
      if (e.key === "Escape" && !isAuthLoading) onClose();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [onClose, isAuthLoading]);

  useEffect(() => {
    let cancelled = false;
    fetch(`${apiBase}/api/auth/providers`)
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        if (cancelled) return;
        const enabled = Boolean(data?.google?.enabled && data?.google?.clientId);
        setGoogleConfig({
          loaded: true,
          enabled,
          clientId: enabled ? data.google.clientId : null,
        });
      })
      .catch(() => {
        if (!cancelled) {
          setGoogleConfig({ loaded: true, enabled: false, clientId: null });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [apiBase]);

  const handleGoogleCredential = useCallback(
    async (response) => {
      const idToken = response?.credential;
      if (!idToken) {
        setAuthError("Google Sign-In did not return an identity token.");
        return;
      }
      setAuthError("");
      setIsAuthLoading(true);
      try {
        const res = await fetch(`${apiBase}/api/auth/google`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ idToken }),
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
          setAuthError(data.error || "Google Sign-In failed.");
          return;
        }
        onAuthSuccess(data.token, data.user);
      } catch {
        setAuthError("Unable to connect to authentication server.");
      } finally {
        setIsAuthLoading(false);
      }
    },
    [apiBase, onAuthSuccess]
  );

  useEffect(() => {
    if (!googleConfig.enabled || !googleConfig.clientId) {
      setGoogleButtonReady(false);
      return;
    }

    let cancelled = false;

    const renderGoogleButton = () => {
      if (cancelled || !googleBtnRef.current || !window.google?.accounts?.id) return;
      try {
        window.google.accounts.id.initialize({
          client_id: googleConfig.clientId,
          callback: handleGoogleCredential,
        });
        googleBtnRef.current.innerHTML = "";
        const theme = document.documentElement.getAttribute("data-theme") === "dark" ? "filled_black" : "outline";
        window.google.accounts.id.renderButton(googleBtnRef.current, {
          theme,
          size: "large",
          width: Math.min(384, Math.max(240, googleBtnRef.current.clientWidth || 380)),
          text: authMode === "login" ? "signin_with" : "signup_with",
          shape: "rectangular",
          logo_alignment: "left",
        });
        setGoogleButtonReady(true);
        setGoogleSdkError(false);
      } catch {
        setGoogleButtonReady(false);
        setGoogleSdkError(true);
      }
    };

    if (window.google?.accounts?.id) {
      renderGoogleButton();
      return () => {
        cancelled = true;
      };
    }

    let script = document.querySelector(`script[src="${GOOGLE_GSI_SRC}"]`);
    const onLoad = () => renderGoogleButton();
    const onError = () => {
      if (!cancelled) {
        setGoogleButtonReady(false);
        setGoogleSdkError(true);
      }
    };

    if (!script) {
      script = document.createElement("script");
      script.src = GOOGLE_GSI_SRC;
      script.async = true;
      script.defer = true;
      document.head.appendChild(script);
    }

    script.addEventListener("load", onLoad);
    script.addEventListener("error", onError);

    return () => {
      cancelled = true;
      script.removeEventListener("load", onLoad);
      script.removeEventListener("error", onError);
    };
  }, [googleConfig.enabled, googleConfig.clientId, authMode, handleGoogleCredential]);

  const handleFallbackGoogleClick = () => {
    if (isAuthLoading) return;
    if (googleSdkError) {
      setAuthError("Unable to load Google Sign-In script. Check network access or disable blockers and try again.");
      return;
    }
    if (!googleConfig.loaded) {
      setAuthError("Checking Google Sign-In availability. Please try again in a moment.");
      return;
    }
    setAuthError("Google Sign-In is not configured on this server yet. Set GOOGLE_CLIENT_ID in the server environment to enable it.");
  };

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

      const res = await fetch(`${apiBase}${endpoint}`, {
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

  const passwordValid = passwordInput.length >= 8;

  return (
    <div
      className="auth-modal-backdrop"
      onClick={(e) => {
        if (e.target === e.currentTarget && !isAuthLoading) onClose();
      }}
    >
      <div role="dialog" aria-modal="true" aria-labelledby="auth-modal-title" className="auth-modal-card">
        <button
          type="button"
          onClick={onClose}
          disabled={isAuthLoading}
          aria-label="Close authentication modal"
          className="auth-close-btn"
        >
          <X size={18} />
        </button>

        <div className="auth-brand-pill">
          <Terminal size={13} />
          <span>CodeAnywhere Cloud</span>
        </div>

        <h2
          id="auth-modal-title"
          style={{ margin: "0 0 6px", fontSize: "1.65rem", color: "var(--text-primary)", fontWeight: "800", letterSpacing: "-0.5px" }}
        >
          {authMode === "login" ? "Welcome Back" : "Create Account"}
        </h2>
        <p style={{ color: "var(--text-secondary)", margin: "0 0 18px", fontSize: "0.9rem", lineHeight: 1.45 }}>
          {authMode === "login"
            ? "Sign in to sync your workspaces, multi-file projects, and runs."
            : "Create a free workspace account to save and run projects."}
        </p>

        <div role="tablist" aria-label="Authentication mode" className="auth-mode-tabs">
          <button
            type="button"
            role="tab"
            aria-selected={authMode === "login"}
            className={`auth-mode-tab ${authMode === "login" ? "active" : ""}`}
            onClick={() => switchMode("login")}
          >
            Sign In
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={authMode === "register"}
            className={`auth-mode-tab ${authMode === "register" ? "active" : ""}`}
            onClick={() => switchMode("register")}
          >
            Create Account
          </button>
        </div>

        {authError && (
          <div
            role="alert"
            style={{
              display: "flex",
              alignItems: "flex-start",
              gap: 9,
              marginBottom: 16,
              padding: "11px 13px",
              borderRadius: 12,
              background: "rgba(239,68,68,0.12)",
              border: "1px solid rgba(239,68,68,0.35)",
              color: "#f87171",
              fontSize: "0.84rem",
              lineHeight: 1.45,
            }}
          >
            <AlertCircle size={16} style={{ flexShrink: 0, marginTop: 1 }} />
            <span>{authError}</span>
          </div>
        )}

        <form onSubmit={handleAuthSubmit} style={{ display: "flex", flexDirection: "column", gap: 14 }}>
          {authMode === "register" && (
            <div className="auth-field-group">
              <label htmlFor="auth-username" className="auth-field-label">Username</label>
              <div className="auth-field-wrap">
                <span className="auth-field-icon"><User size={16} /></span>
                <input
                  id="auth-username"
                  type="text"
                  required
                  minLength={3}
                  maxLength={50}
                  autoComplete="username"
                  aria-label="Username"
                  placeholder="e.g. sahil_dev"
                  value={usernameInput}
                  onChange={(e) => setUsernameInput(e.target.value)}
                  className="auth-field-input"
                />
              </div>
              <span style={{ fontSize: "0.74rem", color: "var(--text-secondary)" }}>
                3–50 characters: letters, digits, _ or -
              </span>
            </div>
          )}

          <div className="auth-field-group">
            <label htmlFor="auth-identifier" className="auth-field-label">
              {authMode === "register" ? "Email address" : "Email or username"}
            </label>
            <div className="auth-field-wrap">
              <span className="auth-field-icon"><Mail size={16} /></span>
              <input
                id="auth-identifier"
                type={authMode === "register" ? "email" : "text"}
                required
                autoComplete={authMode === "register" ? "email" : "username"}
                aria-label={authMode === "register" ? "Email address" : "Email or username"}
                placeholder={authMode === "register" ? "you@example.com" : "you@example.com or username"}
                value={identifierInput}
                onChange={(e) => setIdentifierInput(e.target.value)}
                className="auth-field-input"
              />
            </div>
          </div>

          <div className="auth-field-group">
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
              <label htmlFor="auth-password" className="auth-field-label">Password</label>
              {authMode === "register" && passwordInput.length > 0 && (
                <span
                  style={{
                    display: "inline-flex",
                    alignItems: "center",
                    gap: 4,
                    fontSize: "0.74rem",
                    fontWeight: 600,
                    color: passwordValid ? "#10b981" : "#f59e0b",
                  }}
                >
                  {passwordValid && <CheckCircle2 size={12} />}
                  {passwordValid ? "8+ chars ready" : `${8 - passwordInput.length} more chars needed`}
                </span>
              )}
            </div>
            <div className="auth-field-wrap">
              <span className="auth-field-icon"><Lock size={16} /></span>
              <input
                id="auth-password"
                type={showPassword ? "text" : "password"}
                required
                minLength={8}
                autoComplete={authMode === "register" ? "new-password" : "current-password"}
                aria-label="Password"
                placeholder="Min 8 characters"
                value={passwordInput}
                onChange={(e) => setPasswordInput(e.target.value)}
                className="auth-field-input has-trailing"
              />
              <button
                type="button"
                onClick={() => setShowPassword((prev) => !prev)}
                aria-label={showPassword ? "Hide password" : "Show password"}
                className="auth-eye-btn"
              >
                {showPassword ? <EyeOff size={16} /> : <Eye size={16} />}
              </button>
            </div>
          </div>

          <button
            type="submit"
            disabled={isAuthLoading}
            className="cta-btn pulse-glow-btn"
            style={{
              width: "100%",
              justifyContent: "center",
              padding: "13px 16px",
              marginTop: 4,
              borderRadius: 12,
              border: "none",
              fontSize: "0.96rem",
              fontWeight: "600",
              opacity: isAuthLoading ? 0.72 : 1,
            }}
          >
            {isAuthLoading && <Loader2 size={16} className="spin" />}
            <span>{isAuthLoading ? "Please wait..." : (authMode === "login" ? "Sign In" : "Create Account")}</span>
          </button>
        </form>

        <div style={{ display: "flex", alignItems: "center", gap: 12, margin: "18px 0 14px", color: "var(--text-secondary)", fontSize: "0.78rem" }}>
          <div style={{ flex: 1, height: 1, background: "var(--border)" }} />
          <span>or continue with</span>
          <div style={{ flex: 1, height: 1, background: "var(--border)" }} />
        </div>

        <div
          ref={googleBtnRef}
          style={{
            display: googleButtonReady ? "flex" : "none",
            justifyContent: "center",
            width: "100%",
            minHeight: 44,
          }}
        />
        {!googleButtonReady && (
          <button
            type="button"
            disabled={isAuthLoading}
            onClick={handleFallbackGoogleClick}
            aria-label={authMode === "login" ? "Sign in with Google" : "Sign up with Google"}
            className="auth-google-btn"
            style={{ opacity: isAuthLoading ? 0.7 : 1, cursor: isAuthLoading ? "not-allowed" : "pointer" }}
          >
            <GoogleLogoIcon />
            <span>{authMode === "login" ? "Sign in with Google" : "Sign up with Google"}</span>
          </button>
        )}

        <p style={{ color: "var(--text-secondary)", margin: "18px 0 6px", fontSize: "0.85rem", textAlign: "center" }}>
          {authMode === "login" ? "Don't have an account? " : "Already have an account? "}
          <a
            href="#"
            style={{ color: "var(--accent)", textDecoration: "none", fontWeight: "600" }}
            onClick={(e) => {
              e.preventDefault();
              switchMode(authMode === "login" ? "register" : "login");
            }}
          >
            {authMode === "login" ? "Sign up" : "Sign in"}
          </a>
        </p>

        <p style={{ color: "var(--text-secondary)", margin: 0, fontSize: "0.72rem", textAlign: "center", opacity: 0.78 }}>
          Secured with JWT + BCrypt · Isolated Docker Workspaces
        </p>
      </div>
    </div>
  );
}
