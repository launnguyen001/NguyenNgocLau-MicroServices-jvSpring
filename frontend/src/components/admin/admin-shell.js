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

export default function AdminShell({ children }) {
  const pathname = usePathname();
  const { session, ready, isAdmin, logout } = useAuth();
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
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10">
        <Card className="w-full max-w-lg p-8 text-center">
          <span className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-amber-50 text-amber-700">
            <Icon name="alert" size={26} />
          </span>
          <h1 className="mt-4 text-2xl font-bold text-slate-900">
            Không có quyền quản trị
          </h1>
          <p className="mt-2 text-sm leading-6 text-slate-500">
            Tài khoản {session.email} có role{" "}
            <span className="font-semibold text-slate-700">
              {(session.roles || []).join(", ") || "không xác định"}
            </span>
            . Giao diện admin yêu cầu role <code>ADMIN</code>.
          </p>
          {current && (
            <p className="mt-2 text-xs text-slate-400">
              Trang yêu cầu: {current.label}
            </p>
          )}
          <div className="mt-6 flex flex-col gap-2 sm:flex-row sm:justify-center">
            <Link href="/account" className={buttonClass("dark", "lg")}>
              Tài khoản của tôi
            </Link>
            <Button variant="secondary" size="lg" onClick={logout}>
              Đăng xuất
            </Button>
          </div>
        </Card>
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
