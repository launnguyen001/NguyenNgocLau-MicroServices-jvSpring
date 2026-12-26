"use client";

import Image from "next/image";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState } from "react";
import Icon from "@/components/icons";
import { AuthSessionSkeleton } from "@/components/nano-loading";
import { Avatar, Badge, Button, Card, buttonClass, cn } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";

const NAV_GROUPS = [
  {
    label: "Tổng quan",
    items: [{ href: "/admin", label: "Bảng điều khiển", icon: "dashboard" }],
  },
  {
    label: "Catalog",
    items: [
      { href: "/admin/products", label: "Sản phẩm", icon: "box" },
      { href: "/admin/flash-sales", label: "Flash Sale", icon: "calendar" },
      { href: "/admin/brands", label: "Thương hiệu", icon: "tag" },
      { href: "/admin/categories", label: "Danh mục", icon: "grid" },
      { href: "/admin/listings", label: "Listing", icon: "store" },
      { href: "/admin/moderation", label: "Kiểm duyệt", icon: "shieldCheck" },
    ],
  },
  {
    label: "Vận hành",
    items: [
      { href: "/admin/inventory", label: "Tồn kho", icon: "layers" },
      { href: "/admin/reservations", label: "Reservation", icon: "calendar" },
      { href: "/admin/reviews", label: "Đánh giá", icon: "star" },
      { href: "/admin/orders", label: "Đơn hàng", icon: "box" },
      { href: "/admin/revenue", label: "Quản trị doanh thu", icon: "chart" },
      { href: "/admin/shipments", label: "Quản lý vận chuyển", icon: "truck" },
      { href: "/admin/kafka", label: "Kafka broker", icon: "database" },
    ],
  },
  {
    label: "Giao tiếp",
    items: [
      { href: "/chat", label: "Tin nhắn", icon: "message-circle" },
      { href: "/notifications", label: "Thông báo", icon: "bell" },
    ],
  },
  {
    label: "Tổ chức",
    items: [
      { href: "/admin/users", label: "Người dùng", icon: "users" },
      { href: "/admin/sellers", label: "Nhà bán", icon: "shield" },
      { href: "/admin/payout-accounts", label: "Tài khoản nhận tiền", icon: "wallet" },
    ],
  },
];

const ALL_ITEMS = NAV_GROUPS.flatMap((group) => group.items);

function SidebarContent({ pathname, session, logout, onNavigate }) {
  return (
    <div className="flex h-full flex-col">
      <div className="flex h-16 items-center gap-3 px-5">
        <Link href="/admin" className="flex min-w-0 items-center gap-3 text-white" onClick={onNavigate}>
          <Image
            src="/images/silkroad-v3-logo.svg"
            alt="SilkRoad V3"
            width={520}
            height={190}
            className="block h-9 w-auto shrink-0"
          />
          <span className="min-w-0">
            <span className="block text-[10px] font-bold uppercase tracking-[0.18em] text-brand-300">
              SilkRoad V3
            </span>
            <span className="block truncate text-[13px] font-extrabold leading-tight tracking-tight">
              Admin Console
            </span>
          </span>
        </Link>
      </div>

      <nav className="flex-1 space-y-5 overflow-y-auto px-3 py-3">
        {NAV_GROUPS.map((group) => (
          <div key={group.label}>
            <div className="px-3 pb-1.5 text-[10px] font-bold uppercase tracking-[0.18em] text-slate-500">
              {group.label}
            </div>
            <div className="space-y-0.5">
              {group.items.map((item) => {
                const active =
                  item.href === "/admin"
                    ? pathname === "/admin"
                    : pathname === item.href || pathname.startsWith(`${item.href}/`);
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    onClick={onNavigate}
                    className={cn("admin-link", active && "admin-link-active")}
                  >
                    <Icon name={item.icon} size={18} className="shrink-0" />
                    <span className="flex-1">{item.label}</span>
                    {active && <span className="h-1.5 w-1.5 rounded-full bg-brand-400" />}
                  </Link>
                );
              })}
            </div>
          </div>
        ))}
      </nav>

      <div className="border-t border-white/10 p-3">
        <div className="rounded-xl bg-white/5 p-3">
          <div className="flex items-center gap-2.5">
            <Avatar name={session?.email} size={34} />
            <div className="min-w-0 flex-1">
              <div className="truncate text-xs font-semibold text-white">
                {session?.email}
              </div>
              <div className="mt-0.5 flex gap-1">
                {(session?.roles || []).slice(0, 2).map((role) => (
                  <Badge key={role} tone="green" className="bg-brand-400/15 px-1.5 py-0.5 text-[9px] text-brand-200 ring-brand-400/20">
                    {role}
                  </Badge>
                ))}
              </div>
            </div>
          </div>
          <div className="mt-3 grid grid-cols-2 gap-1.5">
            <Link href="/" className="btn btn-sm bg-white/10 text-slate-200 hover:bg-white/20">
              <Icon name="store" size={14} />
              Cửa hàng
            </Link>
            <button
              type="button"
              onClick={logout}
              className="btn btn-sm bg-white/10 text-slate-200 hover:bg-rose-500/20 hover:text-rose-100"
            >
              <Icon name="logout" size={14} />
              Đăng xuất
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}

function PirateSkull({ className = "" }) {
  return (
    <svg viewBox="0 0 120 120" className={className} aria-hidden="true" fill="none" xmlns="http://www.w3.org/2000/svg">
      <defs>
        <linearGradient id="bone" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#f5efe2" />
          <stop offset="100%" stopColor="#b8a88a" />
        </linearGradient>
        <linearGradient id="boneDark" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#d8ccb3" />
          <stop offset="100%" stopColor="#8f7f66" />
        </linearGradient>
        <filter id="glowRed" x="-20%" y="-20%" width="140%" height="140%">
          <feGaussianBlur stdDeviation="2" result="blur" />
          <feMerge>
            <feMergeNode in="blur" />
            <feMergeNode in="SourceGraphic" />
          </feMerge>
        </filter>
      </defs>
      <g transform="rotate(-28 28 95)">
        <rect x="10" y="90" width="52" height="9" rx="4.5" fill="url(#boneDark)" />
        <circle cx="12" cy="90" r="5.5" fill="url(#bone)" />
        <circle cx="12" cy="99" r="5.5" fill="url(#bone)" />
        <circle cx="60" cy="90" r="5.5" fill="url(#bone)" />
        <circle cx="60" cy="99" r="5.5" fill="url(#bone)" />
      </g>
      <g transform="rotate(28 92 95)">
        <rect x="58" y="90" width="52" height="9" rx="4.5" fill="url(#boneDark)" />
        <circle cx="60" cy="90" r="5.5" fill="url(#bone)" />
        <circle cx="60" cy="99" r="5.5" fill="url(#bone)" />
        <circle cx="108" cy="90" r="5.5" fill="url(#bone)" />
        <circle cx="108" cy="99" r="5.5" fill="url(#bone)" />
      </g>
      <path d="M60 14C39 14 24 29 24 49c0 11 4 19 10 25v11c0 3 2 5 5 6l4 1v7c0 2 2 4 4 4h26c2 0 4-2 4-4v-7l4-1c3-1 5-3 5-6V74c6-6 10-14 10-25 0-20-15-35-36-35Z" fill="url(#bone)" stroke="#7a6a52" strokeWidth="1.5" />
      <path d="M40 71h40v8c0 3-2 5-5 6l-4 1v5H49v-5l-4-1c-3-1-5-3-5-6v-8Z" fill="#d9ccb5" stroke="#8a7a62" strokeWidth="1" />
      <path d="M49 80v14M60 79v16M71 80v14" stroke="#6f5f4a" strokeWidth="1.6" strokeLinecap="round" />
      <ellipse cx="46" cy="52" rx="8.5" ry="9.5" fill="#120d0a" />
      <ellipse cx="74" cy="52" rx="8.5" ry="9.5" fill="#120d0a" />
      <ellipse cx="46" cy="52" rx="4" ry="4.5" fill="#dc2626" opacity="0.95" filter="url(#glowRed)" />
      <ellipse cx="74" cy="52" rx="4" ry="4.5" fill="#dc2626" opacity="0.95" filter="url(#glowRed)" />
      <path d="M56 57l4-8 4 8-4 2-4-2Z" fill="#2a1f18" />
      <path d="M41 71c4 3 10 5 19 5s15-2 19-5" stroke="#6f5f4a" strokeWidth="1.5" strokeLinecap="round" />
      <path d="M33 36c7-11 17-16 29-16 10 0 19 4 25 12" stroke="#fff7e8" strokeWidth="2.2" strokeLinecap="round" opacity="0.55" />
    </svg>
  );
}

export default function AdminShell({ children }) {
  const pathname = usePathname();
  const { session, ready, isAdmin, hasRole, logout } = useAuth();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [navigating, setNavigating] = useState(false);

  useEffect(() => {
    setMobileOpen(false);
    setNavigating(false);
  }, [pathname]);

  useEffect(() => {
    if (!navigating) return undefined;
    const timer = window.setTimeout(() => setNavigating(false), 3000);
    return () => window.clearTimeout(timer);
  }, [navigating]);

  if (!ready) {
    return (
      <AuthSessionSkeleton
        title="Đang xác thực quyền quản trị…"
        subtitle="ADMIN SECURITY · MARK-85 CORE"
      />
    );
  }

  if (!session) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10">
        <Card className="w-full max-w-lg p-8 text-center">
          <span className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-slate-900 text-white">
            <Icon name="shield" size={26} />
          </span>
          <h1 className="mt-4 text-2xl font-bold text-slate-900">
            Cần đăng nhập quản trị
          </h1>
          <p className="mt-2 text-sm leading-6 text-slate-500">
            Trang quản trị sử dụng JWT do User Service phát hành và yêu cầu
            authority tương ứng trên Product Service.
          </p>
          <div className="mt-6 flex flex-col gap-2 sm:flex-row sm:justify-center">
            <Link href="/login?next=%2Fadmin" className={buttonClass("dark", "lg")}>
              Đăng nhập
            </Link>
            <Link href="/" className={buttonClass("secondary", "lg")}>
              Về cửa hàng
            </Link>
          </div>
          <div className="mt-6 rounded-xl bg-slate-50 p-4 text-left text-xs leading-5 text-slate-500">
            Tài khoản demo: <span className="font-semibold text-slate-700">admin@example.test</span>{" "}
            / <span className="font-mono">demo-admin-123</span>
          </div>
        </Card>
      </div>
    );
  }

  if (!isAdmin) {
    const current = ALL_ITEMS.find(
      (item) => pathname === item.href || pathname.startsWith(`${item.href}/`),
    );
    const isSeller = hasRole("SELLER");
    const navLinks = [
      { href: "/", label: "Về cửa hàng", icon: "store", note: "Quay lại mặt tiền SilkRoad" },
      { href: "/account", label: "Tài khoản của tôi", icon: "user", note: "Hồ sơ, bảo mật, đơn hàng" },
      ...(isSeller ? [{ href: "/seller", label: "Kênh người bán", icon: "dashboard", note: "Khu vực dành cho seller" }] : []),
      { href: "/products", label: "Xem sản phẩm", icon: "box", note: "Tiếp tục khám phá marketplace" },
    ];

    return (
      <div className="relative flex min-h-screen items-center justify-center overflow-hidden bg-[#120b08] px-4 py-10 text-slate-100">
        <div className="pointer-events-none absolute inset-0 bg-[radial-gradient(circle_at_top,rgba(180,83,9,0.28),transparent_34%),radial-gradient(circle_at_20%_80%,rgba(127,29,29,0.28),transparent_28%),linear-gradient(180deg,#1a120d_0%,#0b0908_45%,#050505_100%)]" />
        <div className="pointer-events-none absolute inset-0 opacity-[0.12]" style={{ backgroundImage: "repeating-linear-gradient(135deg,#000 0,#000 14px,#2a1a12 14px,#2a1a12 28px)" }} />
        <div className="pointer-events-none absolute -left-16 top-10 h-56 w-56 rotate-12 rounded-full border border-amber-900/40 bg-amber-950/20 blur-sm" />
        <div className="pointer-events-none absolute -right-10 bottom-10 h-72 w-72 -rotate-12 rounded-full border border-red-900/40 bg-red-950/20 blur-sm" />

        <div className="relative w-full max-w-5xl overflow-hidden rounded-[28px] border border-amber-900/60 bg-[#17110d]/95 shadow-[0_30px_120px_rgba(0,0,0,0.75),0_0_0_1px_rgba(120,53,15,0.35)]">
          <div className="border-b border-amber-900/50 bg-[linear-gradient(90deg,rgba(69,10,10,0.65),rgba(23,17,13,0.2),rgba(69,10,10,0.65))] px-6 py-4 sm:px-8">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-3">
                <span className="inline-flex h-10 w-10 items-center justify-center rounded-full border border-red-700/60 bg-red-950/70 text-red-200 shadow-[0_0_18px_rgba(220,38,38,0.35)]">
                  <Icon name="alert" size={20} />
                </span>
                <div>
                  <p className="text-[11px] font-black uppercase tracking-[0.35em] text-amber-500/90">Vùng cấm · Admin Deck</p>
                  <p className="text-sm text-amber-100/70">Chỉ thuyền trưởng có huy hiệu ADMIN mới được qua.</p>
                </div>
              </div>
              <div className="rounded-full border border-amber-800/60 bg-black/30 px-3 py-1 text-[11px] font-semibold uppercase tracking-[0.2em] text-amber-300/80">
                Mã cảnh báo: 403-PRIVATEER
              </div>
            </div>
          </div>

          <div className="grid gap-0 lg:grid-cols-[minmax(0,1.05fr)_minmax(0,0.95fr)]">
            <div className="relative px-6 py-8 sm:px-8 sm:py-10">
              <div className="absolute left-6 top-6 text-4xl font-black tracking-[0.25em] text-red-900/30 select-none sm:text-5xl">DEAD MEN</div>
              <div className="absolute bottom-6 right-6 text-4xl font-black tracking-[0.25em] text-red-900/20 select-none sm:text-5xl">TELL NO TALES</div>

              <div className="relative">
                <div className="flex flex-col items-center gap-4 text-center sm:flex-row sm:items-start sm:text-left">
                  <div className="relative shrink-0">
                    <div className="absolute inset-0 rounded-full bg-red-700/20 blur-2xl" />
                    <PirateSkull className="relative h-40 w-40 drop-shadow-[0_10px_30px_rgba(0,0,0,0.8)] sm:h-44 sm:w-44" />
                  </div>
                  <div className="min-w-0 flex-1">
                    <p className="inline-flex rounded-md border border-red-800/70 bg-red-950/50 px-3 py-1 text-[11px] font-black uppercase tracking-[0.28em] text-red-300">
                      Không phận sự, cút khỏi boong tàu
                    </p>
                    <h1 className="mt-4 font-black uppercase leading-[0.95] tracking-tight text-amber-50">
                      <span className="block text-4xl sm:text-5xl">Lối vào</span>
                      <span className="mt-1 block text-4xl text-red-500 drop-shadow-[0_2px_0_rgba(0,0,0,0.8)] sm:text-5xl">bị phong tỏa</span>
                    </h1>
                    <p className="mt-4 max-w-xl text-sm leading-7 text-amber-100/75 sm:text-base">
                      Tài khoản <span className="font-semibold text-amber-50">{session.email}</span> không mang huy hiệu
                      <span className="mx-1 rounded bg-amber-950/80 px-1.5 py-0.5 font-mono text-amber-300 ring-1 ring-amber-700/60">ADMIN</span>.
                      Kho báu quản trị chỉ dành cho thuyền trưởng. Quay đầu trước khi bị ném xuống biển.
                    </p>
                  </div>
                </div>

                <div className="mt-6 grid gap-3 sm:grid-cols-2">
                  <div className="rounded-xl border border-amber-900/50 bg-black/25 p-4">
                    <div className="text-[10px] font-bold uppercase tracking-[0.2em] text-amber-500/80">Danh tính trên tàu</div>
                    <div className="mt-2 truncate text-sm font-semibold text-amber-50">{session.email}</div>
                    <div className="mt-2 flex flex-wrap gap-1.5">
                      {(session.roles || []).length ? (session.roles || []).map((role) => (
                        <span key={role} className="rounded-md border border-amber-800/60 bg-amber-950/50 px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide text-amber-200">
                          {role}
                        </span>
                      )) : <span className="text-xs text-amber-200/60">Không xác định</span>}
                    </div>
                  </div>
                  <div className="rounded-xl border border-red-900/50 bg-red-950/20 p-4">
                    <div className="text-[10px] font-bold uppercase tracking-[0.2em] text-red-400/80">Khu vực bị chặn</div>
                    <div className="mt-2 text-sm font-semibold text-red-100">{current?.label || "Bảng điều khiển Admin"}</div>
                    <div className="mt-1 font-mono text-xs text-red-200/60">{pathname || "/admin"}</div>
                    <p className="mt-2 text-xs leading-5 text-amber-100/60">Muốn vào đây phải có quyền ADMIN do hệ thống cấp.</p>
                  </div>
                </div>
              </div>
            </div>

            <div className="border-t border-amber-900/50 bg-black/25 px-6 py-8 sm:px-8 sm:py-10 lg:border-l lg:border-t-0">
              <div className="flex items-center gap-2">
                <span className="h-px flex-1 bg-gradient-to-r from-transparent via-amber-700/70 to-transparent" />
                <span className="text-[11px] font-black uppercase tracking-[0.3em] text-amber-400/90">Chọn đường thoát</span>
                <span className="h-px flex-1 bg-gradient-to-r from-transparent via-amber-700/70 to-transparent" />
              </div>

              <div className="mt-5 space-y-3">
                {navLinks.map((item) => (
                  <Link
                    key={item.href + item.label}
                    href={item.href}
                    className="group flex items-center gap-4 rounded-xl border border-amber-900/50 bg-[#1b1410] px-4 py-3.5 transition hover:-translate-y-0.5 hover:border-amber-600/70 hover:bg-[#241916] hover:shadow-[0_10px_30px_rgba(0,0,0,0.35)]"
                  >
                    <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border border-amber-800/60 bg-amber-950/40 text-amber-300 transition group-hover:border-amber-500/70 group-hover:text-amber-100">
                      <Icon name={item.icon} size={18} />
                    </span>
                    <span className="min-w-0 flex-1">
                      <span className="block text-sm font-bold text-amber-50">{item.label}</span>
                      <span className="block text-xs text-amber-100/55">{item.note}</span>
                    </span>
                    <Icon name="chevronRight" size={16} className="shrink-0 text-amber-700 transition group-hover:translate-x-0.5 group-hover:text-amber-300" />
                  </Link>
                ))}
              </div>

              <div className="mt-6 rounded-xl border border-red-900/40 bg-red-950/20 p-4">
                <p className="text-xs leading-6 text-amber-100/65">
                  Nếu bạn cần quyền admin, hãy liên hệ người quản trị hệ thống để được cấp role <span className="font-semibold text-amber-200">ADMIN</span>.
                </p>
                <div className="mt-4 flex flex-col gap-2 sm:flex-row">
                  <button
                    type="button"
                    onClick={logout}
                    className="inline-flex items-center justify-center gap-2 rounded-xl border border-red-700/70 bg-red-950/60 px-4 py-2.5 text-sm font-bold text-red-100 transition hover:bg-red-900/70"
                  >
                    <Icon name="logout" size={16} />
                    Bỏ tàu (đăng xuất)
                  </button>
                  <Link
                    href="/login?next=%2Fadmin"
                    className="inline-flex items-center justify-center gap-2 rounded-xl border border-amber-800/60 bg-transparent px-4 py-2.5 text-sm font-semibold text-amber-200 transition hover:bg-amber-950/40"
                  >
                    Đổi tài khoản
                  </Link>
                </div>
              </div>
            </div>
          </div>

          <div className="border-t border-amber-900/50 bg-black/35 px-6 py-3 text-center text-[11px] tracking-[0.18em] text-amber-700/80 sm:px-8">
            ☠ BLACK FLAG PROTOCOL · SILKROAD V3 · UNAUTHORIZED ACCESS DENIED ☠
          </div>
        </div>
      </div>
    );
  }

  const current =
    ALL_ITEMS.find(
      (item) => pathname === item.href || pathname.startsWith(`${item.href}/`),
    ) || ALL_ITEMS[0];

  return (
    <div className="min-h-screen bg-slate-50">
      <aside className="fixed inset-y-0 left-0 z-40 hidden w-64 bg-slate-950 lg:block">
        <SidebarContent
          pathname={pathname}
          session={session}
          logout={logout}
          onNavigate={() => setNavigating(true)}
        />
      </aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-[70] lg:hidden">
          <button
            type="button"
            className="absolute inset-0 bg-slate-950/60 backdrop-blur-sm"
            onClick={() => setMobileOpen(false)}
            aria-label="Đóng menu"
          />
          <aside className="relative h-full w-72 bg-slate-950 shadow-2xl">
            <SidebarContent
              pathname={pathname}
              session={session}
              logout={logout}
              onNavigate={() => {
                setMobileOpen(false);
                setNavigating(true);
              }}
            />
          </aside>
        </div>
      )}

      <div className="lg:pl-64">
        <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/85 backdrop-blur-xl">
          {navigating && (
            <div className="pointer-events-none absolute inset-x-0 top-0 h-0.5 overflow-hidden bg-emerald-500/15">
              <div className="nano-route-progress h-full w-1/3 bg-gradient-to-r from-emerald-400 via-sky-400 to-emerald-300 shadow-[0_0_8px_rgba(56,189,248,0.85)]" />
            </div>
          )}
          <div className="flex h-16 items-center gap-3 px-4 sm:px-6 lg:px-8">
            <button
              type="button"
              className="btn btn-ghost px-2 lg:hidden"
              onClick={() => setMobileOpen(true)}
              aria-label="Mở menu quản trị"
            >
              <Icon name="menu" size={22} />
            </button>
            <div className="flex min-w-0 items-center gap-2 text-sm">
              <Link href="/admin" className="hidden text-slate-400 hover:text-slate-700 sm:block">
                Admin
              </Link>
              <Icon name="chevronRight" size={13} className="hidden text-slate-300 sm:block" />
              <span className="truncate font-semibold text-slate-800">
                {current.label}
              </span>
            </div>
            <div className="ml-auto flex items-center gap-2">
              <Link href="/" className="btn btn-secondary btn-sm">
                <Icon name="external" size={14} />
                <span className="hidden sm:inline">Xem cửa hàng</span>
              </Link>
            </div>
          </div>
        </header>
        <main className="px-4 py-6 sm:px-6 lg:px-8 lg:py-8">{children}</main>
      </div>
    </div>
  );
}
