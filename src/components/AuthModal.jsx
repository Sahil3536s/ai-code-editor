import React, { useState, useEffect, useRef, useCallback } from "react";
import { X } from "lucide-react";
import { editorStyles as s } from "../ideStyles";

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
  const [authError, setAuthError] = useState("");
  const [isAuthLoading, setIsAuthLoading] = useState(false);
  const [googleConfig, setGoogleConfig] = useState({ loaded: false, enabled: false, clientId: null });
  const [googleButtonReady, setGoogleButtonReady] = useState(false);
  const [googleSdkError, setGoogleSdkError] = useState(false);
  const googleBtnRef = useRef(null);

  useEffect(() => {
    const onKeyDown = (e) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [onClose]);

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
          width: Math.min(356, Math.max(240, googleBtnRef.current.clientWidth || 356)),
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

        <div style={{ display: "flex", alignItems: "center", gap: 12, margin: "18px 0 14px", color: "var(--text-secondary)", fontSize: "0.8rem" }}>
          <div style={{ flex: 1, height: 1, background: "var(--border)" }} />
          <span>or</span>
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
            style={{
              width: "100%",
              display: "flex",
              alignItems: "center",
              justifyContent: "center",
              gap: 10,
              padding: "12px 16px",
              borderRadius: 12,
              border: "1px solid var(--border)",
              background: "var(--bg-secondary, transparent)",
              color: "var(--text-primary)",
              fontSize: "0.95rem",
              fontWeight: "600",
              cursor: isAuthLoading ? "not-allowed" : "pointer",
              opacity: isAuthLoading ? 0.7 : 1,
            }}
          >
            <GoogleLogoIcon />
            <span>{authMode === "login" ? "Sign in with Google" : "Sign up with Google"}</span>
          </button>
        )}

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
