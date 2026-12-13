import React, { useState, useEffect } from "react";
import { Play, ArrowLeft, Sun, Moon } from "lucide-react";
import { editorStyles as s } from "../ideStyles";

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

  useEffect(() => {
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
        const sp = splats[i];
        ctx.globalAlpha = sp.life;
        ctx.fillStyle = sp.color;
        ctx.beginPath();
        ctx.arc(sp.x, sp.y, sp.size, 0, Math.PI * 2);
        ctx.fill();

        sp.life -= 0.05;
        sp.size += 0.5;
        if (sp.life <= 0) splats.splice(i, 1);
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
      <button type="button" className={className} onClick={onClick} style={{ margin: 0, position: "relative", zIndex: 5 }}>
        {children}
      </button>
    </div>
  );
};

const AntigravityParticleField = () => {
  const canvasRef = React.useRef(null);

  useEffect(() => {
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

export default function LandingPage({ onSelectLang, theme, toggleTheme, currentUser, onOpenAuth, onLogout }) {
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
        <div style={{ fontWeight: "bold", fontSize: 24, letterSpacing: "-0.5px" }}>CodeAnywhere</div>
        <div className="nav-links">
          <a href="#" className={activeTab === "home" ? "nav-active" : ""} onClick={(e) => { e.preventDefault(); setActiveTab("home"); }}>Home</a>
          <a href="#" className={activeTab === "features" ? "nav-active" : ""} onClick={(e) => { e.preventDefault(); setActiveTab("features"); }}>Features</a>
          <a href="#" className={activeTab === "languages" ? "nav-active" : ""} onClick={(e) => { e.preventDefault(); setActiveTab("languages"); }}>Languages</a>
          <a href="#" className={activeTab === "about" ? "nav-active" : ""} onClick={(e) => { e.preventDefault(); setActiveTab("about"); }}>About</a>
        </div>
        <div style={{ display: "flex", alignItems: "center", gap: 15 }}>
          <button type="button" onClick={toggleTheme} style={s.iconBtn} title="Toggle theme" aria-label="Toggle theme">
            {theme === "light" ? <Moon size={20} /> : <Sun size={20} />}
          </button>
          {currentUser ? (
            <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
              <span style={{ fontSize: "0.9rem", fontWeight: 600, color: "var(--text-primary)" }}>
                {currentUser.username}
              </span>
              <button type="button" className="sign-in-btn" onClick={onLogout} title="Sign Out">
                Sign Out
              </button>
            </div>
          ) : (
            <button type="button" className="sign-in-btn" onClick={onOpenAuth}>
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

          <button type="button" className="cta-btn pulse-glow-btn" onClick={() => onSelectLang("javascript")}>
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
              Revolutionary capabilities<br />
              <span className="shimmer-text" style={{ position: "relative", display: "inline-block", marginTop: "10px" }}>Coming Soon</span>
            </h1>
            <p style={{ fontSize: "1.15rem", color: "var(--text-secondary)", maxWidth: 600, margin: "20px auto 40px", lineHeight: 1.6, animation: "fadeInUp 0.8s ease forwards", animationDelay: "0.2s", opacity: 0 }}>
              We're building the ultimate cloud developer experience. Soon, you'll be able to collaborate with multi-player editing, deploy to the edge in seconds, and utilize personalized AI agents completely natively.
            </p>
            <button type="button" className="cta-btn pulse-glow-btn" onClick={() => setActiveTab("home")} style={{ padding: "14px 32px", fontSize: "1rem", animation: "fadeInUp 0.8s ease forwards", animationDelay: "0.4s", opacity: 0 }}>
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

          <button type="button" className="cta-btn" onClick={() => setActiveTab("home")} style={{ marginTop: 20, marginBottom: 60 }}>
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
