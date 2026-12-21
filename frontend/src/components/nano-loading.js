"use client";

import { useEffect, useRef, useState } from "react";

function cn(...values) {
  return values.filter(Boolean).join(" ");
}

const PARTICLE_COLORS = [
  "#34d399", // emerald-400
  "#38bdf8", // sky-400
  "#6ee7b7", // emerald-300
  "#a5f3fc", // cyan-200
  "#fbbf24", // amber-400 (arc spark)
  "#f0fdfa", // pure photon core
];

function createParticles(count, width, height) {
  const cx = width / 2;
  const cy = height / 2;
  const maxR = Math.max(width, height) * 0.55;
  return Array.from({ length: count }, (_, index) => {
    const angle = (index / count) * Math.PI * 2 + (Math.random() - 0.5) * 0.5;
    const dist = 28 + Math.random() * maxR;
    return {
      x: cx + Math.cos(angle) * dist,
      y: cy + Math.sin(angle) * dist,
      prevX: cx + Math.cos(angle) * dist,
      prevY: cy + Math.sin(angle) * dist,
      angle,
      baseRadius: dist,
      angularSpeed: (0.008 + Math.random() * 0.016) * (index % 2 === 0 ? 1 : -1),
      size: 1.2 + Math.random() * 2.1,
      color: PARTICLE_COLORS[index % PARTICLE_COLORS.length],
      phaseOffset: Math.random() * Math.PI * 2,
      burstAngle: angle + (Math.random() - 0.5) * 0.4,
      burstSpeed: 6 + Math.random() * 14,
      alpha: 0.45 + Math.random() * 0.55,
    };
  });
}

/**
 * Interactive 60fps particle field simulating:
 * 1) "loading": dispersed spirit/nano particles orbiting & rhythmically breathing inward
 * 2) "compressing": extreme inward implosion into a critical atomic core
 * 3) "exploded": Big Bang supersonic radial detonation from critical singularity
 */
export function NanoParticleCanvas({
  phase = "loading",
  particleCount = 78,
  className = "",
}) {
  const canvasRef = useRef(null);
  const phaseRef = useRef(phase);

  useEffect(() => {
    phaseRef.current = phase;
  }, [phase]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return undefined;

    if (
      typeof window !== "undefined" &&
      window.matchMedia?.("(prefers-reduced-motion: reduce)").matches
    ) {
      return undefined;
    }

    const ctx = canvas.getContext("2d");
    if (!ctx) return undefined;

    let width = Math.max(240, canvas.clientWidth || 640);
    let height = Math.max(96, canvas.clientHeight || 160);
    const dpr = Math.min(window.devicePixelRatio || 1, 2);

    const resize = () => {
      width = Math.max(240, canvas.clientWidth || 640);
      height = Math.max(96, canvas.clientHeight || 160);
      canvas.width = Math.floor(width * dpr);
      canvas.height = Math.floor(height * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };

    resize();
    let particles = createParticles(particleCount, width, height);
    let lastPhase = phaseRef.current;
    let phaseStartedAt = performance.now();
    let rafId = 0;

    const ro = typeof ResizeObserver !== "undefined" ? new ResizeObserver(resize) : null;
    if (ro) ro.observe(canvas);

    const draw = (now) => {
      const activePhase = phaseRef.current;
      if (activePhase !== lastPhase) {
        lastPhase = activePhase;
        phaseStartedAt = now;
        if (activePhase === "exploded") {
          const cx = width / 2;
          const cy = height / 2;
          particles.forEach((p, idx) => {
            p.x = cx;
            p.y = cy;
            p.prevX = cx;
            p.prevY = cy;
            p.burstAngle = (idx / particles.length) * Math.PI * 2 + (Math.random() - 0.5) * 0.28;
            p.burstSpeed = 5.5 + Math.random() * 14.5;
          });
        }
      }

      const elapsed = now - phaseStartedAt;
      const cx = width / 2;
      const cy = height / 2;

      ctx.clearRect(0, 0, width, height);

      if (activePhase === "loading") {
        // Breathing dispersion -> pre-compression -> re-dispersion wave (~3.4s cycle)
        const cycle = (now % 3400) / 3400;
        const compressionFactor =
          cycle < 0.52
            ? 1 - Math.sin((cycle / 0.52) * Math.PI) * 0.15
            : cycle < 0.84
              ? 1 - ((cycle - 0.52) / 0.32) * 0.72
              : 0.28 + ((cycle - 0.84) / 0.16) * 0.72;

        // Soft core aura scales inversely with compression
        const coreGlow = ctx.createRadialGradient(
          cx,
          cy,
          2,
          cx,
          cy,
          44 + (1 - compressionFactor) * 42,
        );
        coreGlow.addColorStop(0, `rgba(224, 242, 254, ${0.42 + (1 - compressionFactor) * 0.45})`);
        coreGlow.addColorStop(0.38, "rgba(16, 185, 129, 0.28)");
        coreGlow.addColorStop(1, "rgba(16, 185, 129, 0)");
        ctx.fillStyle = coreGlow;
        ctx.beginPath();
        ctx.arc(cx, cy, 86, 0, Math.PI * 2);
        ctx.fill();

        for (const p of particles) {
          p.prevX = p.x;
          p.prevY = p.y;
          p.angle += p.angularSpeed * (1 + (1 - compressionFactor) * 2.2);
          const wobble = Math.sin(now * 0.003 + p.phaseOffset) * 10 * compressionFactor;
          const targetR = Math.max(8, p.baseRadius * compressionFactor + wobble);
          const targetX = cx + Math.cos(p.angle) * targetR;
          const targetY = cy + Math.sin(p.angle) * (targetR * (height / Math.max(width, 280)) * 1.35);

          p.x += (targetX - p.x) * 0.14;
          p.y += (targetY - p.y) * 0.14;

          ctx.strokeStyle = p.color;
          ctx.globalAlpha = p.alpha * 0.45;
          ctx.lineWidth = Math.max(0.8, p.size * 0.65);
          ctx.beginPath();
          ctx.moveTo(p.prevX, p.prevY);
          ctx.lineTo(p.x, p.y);
          ctx.stroke();

          ctx.fillStyle = p.color;
          ctx.globalAlpha = p.alpha;
          ctx.beginPath();
          ctx.arc(p.x, p.y, p.size, 0, Math.PI * 2);
          ctx.fill();
        }
        ctx.globalAlpha = 1;
      } else if (activePhase === "compressing") {
        // Extreme implosion into critical atomic point
        const progress = Math.min(1, elapsed / 210);
        const pull = 0.26 + progress * 0.55;

        const coreRadius = Math.max(6, 54 * (1 - progress * 0.72));
        const coreGlow = ctx.createRadialGradient(cx, cy, 1, cx, cy, coreRadius * 2);
        coreGlow.addColorStop(0, "rgba(255, 255, 255, 0.98)");
        coreGlow.addColorStop(0.25, "rgba(125, 211, 252, 0.85)");
        coreGlow.addColorStop(0.65, "rgba(16, 185, 129, 0.45)");
        coreGlow.addColorStop(1, "rgba(16, 185, 129, 0)");
        ctx.fillStyle = coreGlow;
        ctx.beginPath();
        ctx.arc(cx, cy, coreRadius * 2, 0, Math.PI * 2);
        ctx.fill();

        for (const p of particles) {
          p.prevX = p.x;
          p.prevY = p.y;
          p.angle += p.angularSpeed * 6;
          p.x += (cx - p.x) * pull;
          p.y += (cy - p.y) * pull;

          ctx.strokeStyle = "#e0f2fe";
          ctx.globalAlpha = 0.85;
          ctx.lineWidth = p.size * 0.85;
          ctx.beginPath();
          ctx.moveTo(p.prevX, p.prevY);
          ctx.lineTo(p.x, p.y);
          ctx.stroke();

          ctx.fillStyle = "#ffffff";
          ctx.beginPath();
          ctx.arc(p.x, p.y, p.size * (1 - progress * 0.35), 0, Math.PI * 2);
          ctx.fill();
        }
        ctx.globalAlpha = 1;
      } else if (activePhase === "exploded") {
        // Big Bang detonation outward
        const progress = Math.min(1, elapsed / 440);
        const fade = Math.max(0, 1 - progress);

        const shockR = Math.max(
          1,
          14 + progress * Math.max(1, width, height) * 0.78,
        );
        const glowRadius = Math.max(0.5, Number.isFinite(shockR) ? shockR * 0.65 : 1);
        const burstGlow = ctx.createRadialGradient(cx, cy, 0, cx, cy, glowRadius);
        burstGlow.addColorStop(0, `rgba(255, 255, 255, ${fade * 0.85})`);
        burstGlow.addColorStop(0.35, `rgba(56, 189, 248, ${fade * 0.45})`);
        burstGlow.addColorStop(0.7, `rgba(16, 185, 129, ${fade * 0.22})`);
        burstGlow.addColorStop(1, "rgba(16, 185, 129, 0)");
        ctx.fillStyle = burstGlow;
        ctx.beginPath();
        ctx.arc(cx, cy, shockR * 0.65, 0, Math.PI * 2);
        ctx.fill();

        for (const p of particles) {
          p.prevX = p.x;
          p.prevY = p.y;
          p.x += Math.cos(p.burstAngle) * p.burstSpeed;
          p.y += Math.sin(p.burstAngle) * p.burstSpeed;
          p.burstSpeed *= 0.96;

          ctx.strokeStyle = p.color;
          ctx.globalAlpha = fade * 0.78;
          ctx.lineWidth = Math.max(0.8, p.size * 0.9);
          ctx.beginPath();
          ctx.moveTo(p.prevX, p.prevY);
          ctx.lineTo(p.x, p.y);
          ctx.stroke();

          ctx.fillStyle = "#ffffff";
          ctx.globalAlpha = fade;
          ctx.beginPath();
          ctx.arc(p.x, p.y, p.size * (0.7 + fade * 0.6), 0, Math.PI * 2);
          ctx.fill();
        }
        ctx.globalAlpha = 1;
      }

      rafId = window.requestAnimationFrame(draw);
    };

    rafId = window.requestAnimationFrame(draw);
    return () => {
      window.cancelAnimationFrame(rafId);
      ro?.disconnect();
    };
  }, [particleCount]);

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className={cn("pointer-events-none block h-full w-full", className)}
    />
  );
}

/**
 * Iron Man Arc Reactor segmented SVG reticle
 */
function ArcReactorReticle({ size = 56, imploding = false }) {
  return (
    <div
      className={cn(
        "relative flex shrink-0 items-center justify-center",
        imploding && "nano-core-implode",
      )}
      style={{ width: size, height: size }}
      aria-hidden="true"
    >
      <svg
        viewBox="0 0 100 100"
        className="nano-hud-spin absolute inset-0 h-full w-full text-emerald-400/90"
        fill="none"
      >
        <circle
          cx="50"
          cy="50"
          r="45"
          stroke="currentColor"
          strokeWidth="2"
          strokeDasharray="22 8 10 8 28 10"
          strokeLinecap="round"
        />
        <circle
          cx="50"
          cy="50"
          r="38"
          stroke="rgba(56, 189, 248, 0.55)"
          strokeWidth="1.2"
          strokeDasharray="3 5"
        />
      </svg>
      <svg
        viewBox="0 0 100 100"
        className="nano-hud-spin-reverse absolute inset-0 h-full w-full text-sky-300/90"
        fill="none"
      >
        <circle
          cx="50"
          cy="50"
          r="29"
          stroke="currentColor"
          strokeWidth="2.4"
          strokeDasharray="16 14 24 12"
          strokeLinecap="round"
        />
      </svg>
      <span className="h-4 w-4 rounded-full bg-gradient-to-br from-white via-sky-200 to-emerald-400 shadow-[0_0_18px_rgba(56,189,248,0.95)]" />
    </div>
  );
}

/**
 * High-tech Iron Man HUD banner embedded at the top of page skeletons.
 */
export function NanoHudBanner({
  label = "Đang đồng bộ dữ liệu hệ thống…",
  sublabel = "NANOTECH HUD · PHÂN TÁN TINH LINH → HỘI TỤ LÕI TỚI HẠN",
  compact = false,
  className = "",
}) {
  return (
    <div
      role="status"
      aria-busy="true"
      aria-label={label}
      className={cn(
        "nano-hud-frame",
        compact ? "px-4 py-3.5" : "px-5 py-5 sm:px-6",
        className,
      )}
    >
      <div className="absolute inset-0">
        <NanoParticleCanvas phase="loading" particleCount={compact ? 42 : 76} />
      </div>
      <div className="nano-hud-scan" />

      {/* Precision HUD corner brackets */}
      <span className="pointer-events-none absolute left-2 top-2 h-3 w-3 border-l-2 border-t-2 border-emerald-400/70" />
      <span className="pointer-events-none absolute right-2 top-2 h-3 w-3 border-r-2 border-t-2 border-sky-400/70" />
      <span className="pointer-events-none absolute bottom-2 left-2 h-3 w-3 border-b-2 border-l-2 border-sky-400/70" />
      <span className="pointer-events-none absolute bottom-2 right-2 h-3 w-3 border-b-2 border-r-2 border-emerald-400/70" />

      <div className="relative flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3.5">
          <ArcReactorReticle size={compact ? 40 : 52} />
          <div className="min-w-0">
            <div className="flex items-center gap-2">
              <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-400/30 bg-emerald-400/10 px-2 py-0.5 text-[10px] font-bold uppercase tracking-[0.18em] text-emerald-300">
                <span className="h-1.5 w-1.5 animate-ping rounded-full bg-emerald-400" />
                MARK-85 SYNC
              </span>
              {!compact && (
                <span className="hidden text-[10px] font-mono tracking-wider text-sky-300/80 sm:inline">
                  {sublabel}
                </span>
              )}
            </div>
            <div className={cn("mt-1 font-bold tracking-tight text-white", compact ? "text-sm" : "text-base")}>
              {label}
            </div>
          </div>
        </div>

        <div className="hidden items-center gap-2 font-mono text-[11px] text-emerald-200/80 md:flex">
          <span className="rounded-lg border border-white/10 bg-white/5 px-2.5 py-1">
            PARTICLES: ACTIVE
          </span>
          <span className="rounded-lg border border-sky-400/20 bg-sky-400/10 px-2.5 py-1 text-sky-200">
            CORE: CONVERGING
          </span>
        </div>
      </div>
    </div>
  );
}

/**
 * Wraps any loading area to render structured skeleton + Iron Man Nano HUD while loading,
 * then plays Critical Compression -> Big Bang Shockwave -> UI Materialization on arrival.
 */
export function NanoReveal({
  loading,
  skeleton,
  children,
  label = "Đang nạp giao diện…",
  className = "",
}) {
  const [stage, setStage] = useState(loading ? "loading" : "idle");
  const [hasLoaded, setHasLoaded] = useState(!loading);
  const prevLoadingRef = useRef(loading);
  const hasLoadedRef = useRef(!loading);

  useEffect(() => {
    let compressTimer;
    let explodeTimer;
    const wasLoading = prevLoadingRef.current;
    prevLoadingRef.current = loading;

    if (loading) {
      setStage(hasLoadedRef.current ? "refreshing" : "loading");
      return undefined;
    }

    if (wasLoading && !loading && !hasLoadedRef.current) {
      hasLoadedRef.current = true;
      setHasLoaded(true);
      const reduced =
        typeof window !== "undefined" &&
        window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
      if (reduced) {
        setStage("idle");
        return undefined;
      }

      setStage("compressing");
      compressTimer = window.setTimeout(() => {
        setStage("exploded");
        explodeTimer = window.setTimeout(() => {
          setStage("idle");
        }, 450);
      }, 190);
    } else {
      setStage("idle");
    }

    return () => {
      window.clearTimeout(compressTimer);
      window.clearTimeout(explodeTimer);
    };
  }, [loading]);

  if (loading && !hasLoaded) {
    return (
      <div className={cn("space-y-4", className)} aria-busy="true" aria-label={label}>
        {skeleton}
      </div>
    );
  }

  return (
    <div className={cn("relative", className)} aria-busy={loading || undefined}>
      {loading && hasLoaded && (
        <div className="nano-refresh-progress absolute inset-x-0 top-0 z-20 h-0.5 overflow-hidden rounded-full bg-emerald-100" aria-hidden="true">
          <span className="block h-full w-1/3 rounded-full bg-gradient-to-r from-emerald-500 via-sky-400 to-emerald-500" />
        </div>
      )}
      {stage === "compressing" && (
        <div className="relative">
          <div className="pointer-events-none opacity-45 blur-[1px] transition duration-200">
            {skeleton}
          </div>
          <div className="pointer-events-none absolute inset-0 z-20 flex items-center justify-center rounded-2xl bg-slate-950/35 backdrop-blur-[2px]">
            <div className="nano-hud-frame flex h-44 w-full max-w-md flex-col items-center justify-center gap-2 p-6">
              <div className="absolute inset-0">
                <NanoParticleCanvas phase="compressing" particleCount={92} />
              </div>
              <ArcReactorReticle size={60} imploding />
              <div className="relative text-xs font-bold uppercase tracking-[0.2em] text-sky-200">
                Đạt khối lượng tới hạn…
              </div>
            </div>
          </div>
        </div>
      )}

      {stage !== "compressing" && (
        <div className={stage === "exploded" ? "nano-ui-materialize" : undefined}>
          {children}
        </div>
      )}

      {stage === "exploded" && (
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-30 overflow-hidden rounded-2xl"
        >
          <div className="absolute inset-0">
            <NanoParticleCanvas phase="exploded" particleCount={96} />
          </div>
          <div className="nano-bigbang-flash absolute inset-0 bg-[radial-gradient(circle_at_center,rgba(255,255,255,0.92)_0%,rgba(56,189,248,0.45)_26%,rgba(16,185,129,0.22)_50%,transparent_75%)]" />
          <div className="nano-bigbang-wave absolute left-1/2 top-1/2 h-48 w-48 rounded-full border border-sky-300/90 shadow-[0_0_32px_rgba(56,189,248,0.75)]" />
          <div className="nano-bigbang-wave-secondary absolute left-1/2 top-1/2 h-36 w-36 rounded-full border border-emerald-300/90 shadow-[0_0_24px_rgba(16,185,129,0.75)]" />
        </div>
      )}
    </div>
  );
}

/* ------------------------------------------------------------------ */
/* Reusable Nanotech Skeleton Primitives                              */
/* ------------------------------------------------------------------ */

export function SkeletonLine({ className = "h-4 w-full" }) {
  return <div className={cn("nano-skeleton", className)} />;
}

export function HudCardSkeleton({ children, className = "p-5" }) {
  return (
    <div
      className={cn(
        "relative overflow-hidden rounded-2xl border border-slate-200/90 bg-white shadow-sm",
        className,
      )}
    >
      <span className="pointer-events-none absolute left-1.5 top-1.5 h-2 w-2 border-l border-t border-emerald-500/40" />
      <span className="pointer-events-none absolute right-1.5 top-1.5 h-2 w-2 border-r border-t border-sky-500/40" />
      {children}
    </div>
  );
}

/* ------------------------------------------------------------------ */
/* Auth / Shell / Route Full Reactor Skeleton                         */
/* ------------------------------------------------------------------ */

export function AuthSessionSkeleton({
  title = "Đang xác thực lõi bảo mật…",
  subtitle = "NANOTECH SECURITY · ĐỒNG BỘ JWT & QUYỀN TRUY CẬP",
  fullscreen = true,
}) {
  return (
    <div
      className={cn(
        "flex items-center justify-center bg-slate-50 px-4 py-12",
        fullscreen ? "min-h-screen" : "min-h-[55vh]",
      )}
    >
      <div className="w-full max-w-lg space-y-4">
        <div className="nano-hud-frame p-7 text-center">
          <div className="absolute inset-0">
            <NanoParticleCanvas phase="loading" particleCount={72} />
          </div>
          <div className="nano-hud-scan" />
          <span className="pointer-events-none absolute left-3 top-3 h-4 w-4 border-l-2 border-t-2 border-emerald-400/80" />
          <span className="pointer-events-none absolute right-3 top-3 h-4 w-4 border-r-2 border-t-2 border-sky-400/80" />
          <span className="pointer-events-none absolute bottom-3 left-3 h-4 w-4 border-b-2 border-l-2 border-sky-400/80" />
          <span className="pointer-events-none absolute bottom-3 right-3 h-4 w-4 border-b-2 border-r-2 border-emerald-400/80" />

          <div className="relative flex flex-col items-center">
            <ArcReactorReticle size={72} />
            <div className="mt-4 inline-flex items-center gap-2 rounded-full border border-emerald-400/30 bg-emerald-400/10 px-3 py-1 text-[10px] font-bold uppercase tracking-[0.18em] text-emerald-300">
              <span className="h-1.5 w-1.5 animate-ping rounded-full bg-emerald-400" />
              {subtitle}
            </div>
            <h2 className="mt-3 text-lg font-bold text-white">{title}</h2>
            <div className="mt-4 grid w-full grid-cols-3 gap-2">
              <div className="nano-skeleton-dark h-8" />
              <div className="nano-skeleton-dark h-8" />
              <div className="nano-skeleton-dark h-8" />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}

/* ------------------------------------------------------------------ */
/* Admin Page Skeletons                                               */
/* ------------------------------------------------------------------ */

export function AdminDashboardSkeleton({ label = "Đang tổng hợp dữ liệu điều khiển…" }) {
  return (
    <div className="space-y-6">
      <NanoHudBanner label={label} />

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-5">
        {Array.from({ length: 5 }).map((_, i) => (
          <HudCardSkeleton key={i}>
            <div className="flex items-start justify-between gap-3">
              <div className="flex-1 space-y-3">
                <SkeletonLine className="h-3.5 w-24" />
                <SkeletonLine className="h-8 w-20" />
                <SkeletonLine className="h-3 w-36" />
              </div>
              <SkeletonLine className="h-11 w-11 shrink-0 rounded-xl" />
            </div>
          </HudCardSkeleton>
        ))}
      </div>

      <div className="grid gap-5 xl:grid-cols-2">
        {Array.from({ length: 2 }).map((_, idx) => (
          <HudCardSkeleton key={idx}>
            <SkeletonLine className="h-5 w-48" />
            <SkeletonLine className="mt-2 h-3 w-72 max-w-full" />
            <div className="mt-4 space-y-3">
              {Array.from({ length: 4 }).map((__, row) => (
                <div key={row} className="rounded-xl border border-slate-100 p-3">
                  <div className="flex justify-between gap-4">
                    <SkeletonLine className="h-4 w-40" />
                    <SkeletonLine className="h-4 w-24" />
                  </div>
                  <SkeletonLine className="mt-2.5 h-2.5 w-full rounded-full" />
                </div>
              ))}
            </div>
          </HudCardSkeleton>
        ))}
      </div>

      <HudCardSkeleton>
        <div className="flex items-center justify-between">
          <SkeletonLine className="h-5 w-44" />
          <SkeletonLine className="h-4 w-24" />
        </div>
        <div className="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-3 xl:grid-cols-5">
          {Array.from({ length: 5 }).map((_, i) => (
            <SkeletonLine key={i} className="h-11 w-full rounded-xl" />
          ))}
        </div>
      </HudCardSkeleton>

      <div className="grid gap-5 xl:grid-cols-2">
        {Array.from({ length: 2 }).map((_, idx) => (
          <HudCardSkeleton key={idx} className="overflow-hidden p-0">
            <div className="flex items-center justify-between border-b border-slate-100 px-5 py-4">
              <SkeletonLine className="h-4 w-36" />
              <SkeletonLine className="h-3.5 w-20" />
            </div>
            <div className="divide-y divide-slate-100">
              {Array.from({ length: 4 }).map((__, row) => (
                <div key={row} className="flex items-center gap-3 px-5 py-3">
                  <SkeletonLine className="h-9 w-9 shrink-0 rounded-lg" />
                  <div className="flex-1 space-y-1.5">
                    <SkeletonLine className="h-3.5 w-44" />
                    <SkeletonLine className="h-3 w-28" />
                  </div>
                  <SkeletonLine className="h-6 w-20 rounded-full" />
                </div>
              ))}
            </div>
          </HudCardSkeleton>
        ))}
      </div>
    </div>
  );
}

export function AdminTableSkeleton({
  rows = 6,
  cols = 5,
  avatar = false,
  compactBanner = false,
  label = "Đang nạp dữ liệu bảng…",
}) {
  return (
    <div className="space-y-4">
      <NanoHudBanner label={label} compact={compactBanner} />
      <div className="overflow-hidden rounded-xl border border-slate-200/80 bg-white">
        <div className="grid gap-3 border-b border-slate-100 bg-slate-50/90 px-4 py-3" style={{ gridTemplateColumns: `repeat(${cols}, minmax(0, 1fr))` }}>
          {Array.from({ length: cols }).map((_, idx) => (
            <SkeletonLine key={idx} className="h-3 w-20" />
          ))}
        </div>
        <div className="divide-y divide-slate-100">
          {Array.from({ length: rows }).map((_, rowIdx) => (
            <div
              key={rowIdx}
              className="grid items-center gap-4 px-4 py-3.5"
              style={{ gridTemplateColumns: `repeat(${cols}, minmax(0, 1fr))` }}
            >
              {Array.from({ length: cols }).map((__, colIdx) => {
                if (colIdx === 0) {
                  return (
                    <div key={colIdx} className="flex items-center gap-3">
                      {avatar && <SkeletonLine className="h-9 w-9 shrink-0 rounded-full" />}
                      <div className="min-w-0 flex-1 space-y-1.5">
                        <SkeletonLine className="h-4 w-3/4" />
                        <SkeletonLine className="h-3 w-1/2" />
                      </div>
                    </div>
                  );
                }
                if (colIdx === cols - 1) {
                  return (
                    <div key={colIdx} className="flex justify-end gap-1.5">
                      <SkeletonLine className="h-7 w-16 rounded-lg" />
                      <SkeletonLine className="h-7 w-7 rounded-lg" />
                    </div>
                  );
                }
                return <SkeletonLine key={colIdx} className="h-4 w-4/5" />;
              })}
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}

export function AdminModerationSkeleton({ label = "Đang tải hàng chờ kiểm duyệt…" }) {
  return (
    <div className="space-y-4">
      <NanoHudBanner label={label} compact />
      <div className="divide-y divide-slate-100">
        {Array.from({ length: 4 }).map((_, i) => (
          <div key={i} className="grid gap-4 p-5 lg:grid-cols-[minmax(0,1fr)_minmax(280px,0.8fr)]">
            <div className="space-y-2.5">
              <div className="flex items-center gap-2">
                <SkeletonLine className="h-5 w-48" />
                <SkeletonLine className="h-6 w-24 rounded-full" />
              </div>
              <SkeletonLine className="h-4 w-full max-w-xl" />
              <div className="flex gap-4 pt-1">
                <SkeletonLine className="h-3 w-28" />
                <SkeletonLine className="h-3 w-36" />
              </div>
            </div>
            <div className="flex flex-wrap items-center justify-end gap-2">
              <SkeletonLine className="h-9 w-24 rounded-xl" />
              <SkeletonLine className="h-9 w-24 rounded-xl" />
              <SkeletonLine className="h-9 w-28 rounded-xl" />
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}

export function AdminOrdersSkeleton({
  rows = 3,
  label = "Đang tải đơn hàng & vận chuyển…",
}) {
  return (
    <div className="space-y-4">
      <NanoHudBanner label={label} compact />
      <div className="divide-y divide-slate-100">
        {Array.from({ length: rows }).map((_, i) => (
          <div key={i} className="space-y-3 p-4 sm:p-5">
            <div className="flex items-center justify-between gap-2">
              <div className="space-y-1.5">
                <SkeletonLine className="h-5 w-36" />
                <SkeletonLine className="h-3 w-52" />
              </div>
              <SkeletonLine className="h-6 w-28 rounded-full" />
            </div>
            <div className="space-y-2 rounded-xl bg-slate-50 p-3">
              <div className="flex justify-between">
                <SkeletonLine className="h-4 w-56" />
                <SkeletonLine className="h-4 w-24" />
              </div>
              <div className="flex justify-between">
                <SkeletonLine className="h-4 w-44" />
                <SkeletonLine className="h-4 w-20" />
              </div>
            </div>
            <div className="flex items-center justify-between gap-3 pt-1">
              <SkeletonLine className="h-4 w-48" />
              <div className="flex gap-2">
                <SkeletonLine className="h-8 w-24 rounded-lg" />
                <SkeletonLine className="h-8 w-28 rounded-lg" />
              </div>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}

export function AdminKafkaSkeleton({ label = "Đang kết nối Kafka Broker telemetry…" }) {
  return (
    <div className="mx-auto max-w-7xl space-y-6 px-4 py-8 sm:px-6">
      <NanoHudBanner label={label} />
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-6">
        {Array.from({ length: 6 }).map((_, i) => (
          <HudCardSkeleton key={i}>
            <SkeletonLine className="h-3 w-20" />
            <SkeletonLine className="mt-3 h-7 w-16" />
          </HudCardSkeleton>
        ))}
      </div>
      <AdminTableSkeleton rows={5} cols={6} compactBanner label="Đang đọc event streams & consumer lag…" />
    </div>
  );
}

export function AdminDetailSkeleton({ label = "Đang nạp hồ sơ chi tiết…" }) {
  return (
    <div className="space-y-6">
      <NanoHudBanner label={label} />
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div className="space-y-2.5">
          <SkeletonLine className="h-3.5 w-28" />
          <SkeletonLine className="h-8 w-64" />
          <SkeletonLine className="h-4 w-80 max-w-full" />
        </div>
        <div className="flex gap-2">
          <SkeletonLine className="h-10 w-28 rounded-xl" />
          <SkeletonLine className="h-10 w-32 rounded-xl" />
        </div>
      </div>
      <div className="grid gap-5 lg:grid-cols-2">
        {Array.from({ length: 2 }).map((_, i) => (
          <HudCardSkeleton key={i} className="space-y-3 p-5">
            <SkeletonLine className="h-5 w-40" />
            <SkeletonLine className="h-4 w-full" />
            <SkeletonLine className="h-4 w-5/6" />
            <SkeletonLine className="h-4 w-2/3" />
          </HudCardSkeleton>
        ))}
      </div>
      <AdminTableSkeleton rows={3} cols={4} compactBanner label="Đang nạp dữ liệu liên kết…" />
    </div>
  );
}

export function ListingWorkspaceSkeleton({ label = "Đang nạp workspace listing…" }) {
  return (
    <div className="space-y-6">
      <NanoHudBanner label={label} />
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="space-y-2">
          <SkeletonLine className="h-4 w-32" />
          <SkeletonLine className="h-8 w-72" />
        </div>
        <div className="flex gap-2">
          <SkeletonLine className="h-10 w-28 rounded-xl" />
          <SkeletonLine className="h-10 w-32 rounded-xl" />
        </div>
      </div>
      <div className="grid gap-6 lg:grid-cols-[1.2fr_0.8fr]">
        <HudCardSkeleton className="space-y-4 p-5">
          <SkeletonLine className="h-5 w-44" />
          <div className="grid grid-cols-3 gap-3">
            <SkeletonLine className="aspect-square rounded-xl" />
            <SkeletonLine className="aspect-square rounded-xl" />
            <SkeletonLine className="aspect-square rounded-xl" />
          </div>
          <SkeletonLine className="h-24 w-full rounded-xl" />
        </HudCardSkeleton>
        <HudCardSkeleton className="space-y-3 p-5">
          <SkeletonLine className="h-5 w-36" />
          <SkeletonLine className="h-14 w-full rounded-xl" />
          <SkeletonLine className="h-14 w-full rounded-xl" />
          <SkeletonLine className="h-14 w-full rounded-xl" />
        </HudCardSkeleton>
      </div>
    </div>
  );
}

/* ------------------------------------------------------------------ */
/* Shop / Seller / Communication Skeletons                            */
/* ------------------------------------------------------------------ */

export function ProductGridSkeleton({
  count = 8,
  cols = 4,
  variant = "product",
  label = "Đang tải danh sách…",
}) {
  const gridClass =
    cols === 3
      ? "grid gap-5 sm:grid-cols-2 lg:grid-cols-3"
      : "grid gap-5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4";

  return (
    <div className="space-y-5">
      <NanoHudBanner label={label} compact />
      <div className={gridClass}>
        {Array.from({ length: count }).map((_, i) =>
          variant === "seller" ? (
            <HudCardSkeleton key={i} className="space-y-4 p-5">
              <div className="flex items-start gap-3.5">
                <SkeletonLine className="h-13 w-13 shrink-0 rounded-2xl" />
                <div className="flex-1 space-y-2">
                  <SkeletonLine className="h-4 w-3/4" />
                  <SkeletonLine className="h-3 w-1/2" />
                  <SkeletonLine className="h-5 w-24 rounded-full" />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-2">
                <SkeletonLine className="h-14 rounded-xl" />
                <SkeletonLine className="h-14 rounded-xl" />
              </div>
              <SkeletonLine className="h-4 w-full" />
            </HudCardSkeleton>
          ) : (
            <HudCardSkeleton key={i} className="overflow-hidden p-0">
              <SkeletonLine className="aspect-[4/3] w-full rounded-none" />
              <div className="space-y-2.5 p-4">
                <div className="flex gap-1.5">
                  <SkeletonLine className="h-4 w-16 rounded-full" />
                  <SkeletonLine className="h-4 w-16 rounded-full" />
                </div>
                <SkeletonLine className="h-4 w-5/6" />
                <SkeletonLine className="h-3 w-2/3" />
                <div className="pt-2">
                  <SkeletonLine className="h-5 w-28" />
                </div>
              </div>
            </HudCardSkeleton>
          ),
        )}
      </div>
    </div>
  );
}

export function ProductDetailSkeleton({ label = "Đang nạp thông tin sản phẩm…" }) {
  return (
    <div className="shop-container space-y-8 py-10">
      <NanoHudBanner label={label} />
      <div className="grid gap-8 lg:grid-cols-[1.05fr_0.95fr]">
        <div className="space-y-3">
          <SkeletonLine className="aspect-square w-full rounded-3xl" />
          <div className="flex gap-2">
            {Array.from({ length: 4 }).map((_, i) => (
              <SkeletonLine key={i} className="h-16 w-16 rounded-xl" />
            ))}
          </div>
        </div>
        <HudCardSkeleton className="space-y-4 p-6">
          <div className="flex gap-2">
            <SkeletonLine className="h-6 w-24 rounded-full" />
            <SkeletonLine className="h-6 w-28 rounded-full" />
          </div>
          <SkeletonLine className="h-9 w-5/6" />
          <SkeletonLine className="h-8 w-44" />
          <SkeletonLine className="h-20 w-full rounded-xl" />
          <div className="grid grid-cols-2 gap-2 pt-2">
            <SkeletonLine className="h-12 rounded-xl" />
            <SkeletonLine className="h-12 rounded-xl" />
          </div>
          <SkeletonLine className="h-12 w-full rounded-2xl" />
        </HudCardSkeleton>
      </div>
    </div>
  );
}

export function SellerStorefrontSkeleton({ label = "Đang mở không gian gian hàng…" }) {
  return (
    <div className="shop-container space-y-6 py-8 lg:py-10">
      <NanoHudBanner label={label} />
      <HudCardSkeleton className="overflow-hidden p-0">
        <SkeletonLine className="h-36 w-full rounded-none" />
        <div className="px-6 pb-6">
          <div className="-mt-10 flex flex-wrap items-end gap-4">
            <SkeletonLine className="h-20 w-20 rounded-2xl ring-4 ring-white" />
            <div className="flex-1 space-y-2 pt-2">
              <SkeletonLine className="h-7 w-60" />
              <SkeletonLine className="h-4 w-40" />
            </div>
          </div>
        </div>
      </HudCardSkeleton>
      <ProductGridSkeleton count={6} cols={3} label="Đang tải sản phẩm của gian hàng…" />
    </div>
  );
}

export function CartSkeleton({ label = "Đang nạp giỏ hàng…" }) {
  return (
    <div className="space-y-4">
      <NanoHudBanner label={label} compact />
      <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
        <div className="space-y-3">
          {Array.from({ length: 3 }).map((_, i) => (
            <HudCardSkeleton key={i} className="flex items-center gap-4 p-4">
              <div className="flex-1 space-y-2">
                <SkeletonLine className="h-5 w-52" />
                <SkeletonLine className="h-3.5 w-36" />
                <SkeletonLine className="h-4 w-28" />
              </div>
              <SkeletonLine className="h-9 w-28 rounded-xl" />
              <SkeletonLine className="h-5 w-24" />
            </HudCardSkeleton>
          ))}
        </div>
        <HudCardSkeleton className="h-fit space-y-3 p-5">
          <SkeletonLine className="h-5 w-28" />
          <SkeletonLine className="h-4 w-full" />
          <SkeletonLine className="h-4 w-full" />
          <SkeletonLine className="h-11 w-full rounded-xl" />
        </HudCardSkeleton>
      </div>
    </div>
  );
}

export function CheckoutSkeleton({ label = "Đang nạp thông tin thanh toán…" }) {
  return (
    <div className="space-y-4">
      <NanoHudBanner label={label} compact />
      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_360px]">
        <div className="space-y-4">
          <HudCardSkeleton className="space-y-3 p-5">
            <SkeletonLine className="h-5 w-44" />
            <SkeletonLine className="h-11 w-full rounded-xl" />
            <SkeletonLine className="h-11 w-full rounded-xl" />
          </HudCardSkeleton>
          <HudCardSkeleton className="space-y-3 p-5">
            <SkeletonLine className="h-5 w-52" />
            <SkeletonLine className="h-16 w-full rounded-xl" />
            <SkeletonLine className="h-16 w-full rounded-xl" />
          </HudCardSkeleton>
        </div>
        <HudCardSkeleton className="h-fit space-y-3 p-5">
          <SkeletonLine className="h-6 w-36" />
          <SkeletonLine className="h-4 w-full" />
          <SkeletonLine className="h-4 w-full" />
          <SkeletonLine className="h-12 w-full rounded-xl" />
        </HudCardSkeleton>
      </div>
    </div>
  );
}

export function AccountSkeleton({ label = "Đang tải hồ sơ tài khoản…" }) {
  return (
    <div className="shop-container space-y-6 py-10">
      <NanoHudBanner label={label} />
      <HudCardSkeleton className="flex flex-wrap items-center gap-4 p-6">
        <SkeletonLine className="h-16 w-16 rounded-full" />
        <div className="flex-1 space-y-2">
          <SkeletonLine className="h-6 w-48" />
          <SkeletonLine className="h-4 w-64" />
        </div>
        <SkeletonLine className="h-10 w-32 rounded-xl" />
      </HudCardSkeleton>
      <div className="grid gap-4 md:grid-cols-2">
        <HudCardSkeleton className="space-y-3 p-5">
          <SkeletonLine className="h-5 w-36" />
          <SkeletonLine className="h-4 w-full" />
          <SkeletonLine className="h-4 w-3/4" />
        </HudCardSkeleton>
        <HudCardSkeleton className="space-y-3 p-5">
          <SkeletonLine className="h-5 w-36" />
          <SkeletonLine className="h-4 w-full" />
          <SkeletonLine className="h-4 w-2/3" />
        </HudCardSkeleton>
      </div>
    </div>
  );
}

export function ChatListSkeleton() {
  return (
    <div className="space-y-2 p-3">
      {Array.from({ length: 5 }).map((_, i) => (
        <div key={i} className="flex items-center gap-3 rounded-xl p-2.5">
          <SkeletonLine className="h-10 w-10 shrink-0 rounded-full" />
          <div className="flex-1 space-y-1.5">
            <SkeletonLine className="h-4 w-32" />
            <SkeletonLine className="h-3 w-44" />
          </div>
        </div>
      ))}
    </div>
  );
}

export function ChatMessagesSkeleton() {
  return (
    <div className="space-y-4 p-4 sm:p-6">
      <div className="flex justify-start">
        <SkeletonLine className="h-12 w-60 rounded-2xl" />
      </div>
      <div className="flex justify-end">
        <SkeletonLine className="h-14 w-64 rounded-2xl" />
      </div>
      <div className="flex justify-start">
        <SkeletonLine className="h-10 w-48 rounded-2xl" />
      </div>
      <div className="flex justify-end">
        <SkeletonLine className="h-12 w-52 rounded-2xl" />
      </div>
    </div>
  );
}

export function NotificationsSkeleton({ label = "Đang tải trung tâm thông báo…" }) {
  return (
    <div className="space-y-4 p-5">
      <NanoHudBanner label={label} compact />
      <div className="divide-y divide-slate-100">
        {Array.from({ length: 5 }).map((_, i) => (
          <div key={i} className="flex gap-3 py-4">
            <SkeletonLine className="h-9 w-9 shrink-0 rounded-xl" />
            <div className="flex-1 space-y-2">
              <SkeletonLine className="h-4 w-48" />
              <SkeletonLine className="h-3.5 w-full max-w-lg" />
              <SkeletonLine className="h-3 w-28" />
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
