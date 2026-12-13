import React, { useState, useEffect } from "react";
import { X } from "lucide-react";
import { editorStyles as s } from "../ideStyles";

export default function AuthModal({ onClose, onAuthSuccess, apiBase = "" }) {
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
