"use client";

import Image from "next/image";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { useAuth } from "@/lib/auth-context";
import Icon from "@/components/icons";
import NotificationBell from "@/components/notifications/notification-bell";
import ChatUnreadBadge from "@/components/chat/chat-unread-badge";
import { api } from "@/lib/api";
import { Avatar, Badge, cn } from "@/components/ui";

const NAV_ITEMS = [
  { href: "/", label: "Trang chủ" },
  { href: "/products", label: "Sản phẩm" },
  { href: "/flash-sales", label: "Flash Sale", accent: true },
  { href: "/sellers", label: "Nhà bán" },
];

function ActionLink({ href, label, children, badge }) {
  return (
    <Link
      href={href}
      aria-label={label}
      title={label}
      className="relative inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-600 transition hover:border-slate-300 hover:bg-slate-50 hover:text-slate-950"
    >
      {children}
      {badge > 0 && (
        <span className="absolute -right-1 -top-1 flex min-w-5 items-center justify-center rounded-full bg-rose-600 px-1 text-[10px] font-bold leading-5 text-white">
          {badge > 99 ? "99+" : badge}
        </span>
      )}
    </Link>
  );
}

export default function ShopHeader() {
  const pathname = usePathname();
  const router = useRouter();
  const { session, ready, isAuthenticated, isAdmin, hasRole, logout } = useAuth();
  const isSeller = hasRole("SELLER");
  const isCustomer = hasRole("CUSTOMER");
  const [query, setQuery] = useState("");
  const [mobileOpen, setMobileOpen] = useState(false);
  const [cartCount, setCartCount] = useState(0);
  const menuRef = useRef(null);

  useEffect(() => setMobileOpen(false), [pathname]);

  useEffect(() => {
    const handleClick = (event) => {
      if (menuRef.current && !menuRef.current.contains(event.target)) {
        const details = menuRef.current.querySelector("details[open]");
        if (details) details.removeAttribute("open");
      }
    };
    document.addEventListener("click", handleClick);
    return () => document.removeEventListener("click", handleClick);
  }, []);

  useEffect(() => {
    if (!ready || !isAuthenticated || !isCustomer) {
      setCartCount(0);
      return undefined;
    }
    let active = true;
    const loadCartCount = async () => {
      try {
        const cart = await api.order.get("/cart");
        if (active) setCartCount(Number(cart?.itemCount ?? cart?.items?.length ?? 0));
      } catch {
        if (active) setCartCount(0);
      }
    };
    loadCartCount();
    const timer = window.setInterval(loadCartCount, 30000);
    window.addEventListener("cart:refresh", loadCartCount);
    return () => {
      active = false;
      window.clearInterval(timer);
      window.removeEventListener("cart:refresh", loadCartCount);
    };
  }, [ready, isAuthenticated, isCustomer, session?.userId]);

  const handleSearch = (event) => {
    event.preventDefault();
    const value = query.trim();
    router.push(value ? `/products?q=${encodeURIComponent(value)}` : "/products");
    setMobileOpen(false);
  };

  return (
    <header className="sticky top-0 z-50 border-b border-slate-200/80 bg-white/95 shadow-[0_3px_18px_rgba(15,23,42,0.035)] backdrop-blur-xl">
      <div className="shop-container">
        <div className="grid h-[76px] grid-cols-[minmax(0,1fr)_auto] items-center gap-3 lg:grid-cols-[auto_minmax(0,1fr)_auto]">
          <div className="flex min-w-0 items-center gap-2">
            <button
              type="button"
              className="btn btn-ghost -ml-2 px-2 lg:hidden"
              onClick={() => setMobileOpen((value) => !value)}
              aria-label={mobileOpen ? "Đóng menu" : "Mở menu"}
              aria-expanded={mobileOpen}
            >
              <Icon name={mobileOpen ? "close" : "menu"} size={22} />
            </button>
            <Link href="/" aria-label="SilkRoad V3 - Trang chủ" className="inline-flex h-10 shrink-0 items-center" title="SilkRoad V3">
              <Image
                src="/images/silkroad-v3-logo.svg"
                alt="SilkRoad V3"
                width={520}
                height={190}
                priority
                className="block h-8 w-auto sm:h-9"
              />
            </Link>
          </div>

          <div className="hidden min-w-0 items-center justify-center gap-2 lg:flex">
            <nav aria-label="Điều hướng chính" className="flex items-center justify-center gap-1">
              {NAV_ITEMS.map((item) => {
                const active = item.href === "/" ? pathname === "/" : pathname.startsWith(item.href);
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    aria-current={active ? "page" : undefined}
                    className={cn(
                      "relative whitespace-nowrap rounded-xl px-3 py-2.5 text-[13px] font-semibold transition",
                      active
                        ? "bg-slate-900 text-white shadow-sm"
                        : item.accent
                          ? "text-rose-600 hover:bg-rose-50"
                          : "text-slate-600 hover:bg-slate-100 hover:text-slate-950",
                    )}
                  >
                    {item.label}
                    {item.accent && !active && <span className="absolute -right-0.5 -top-0.5 h-1.5 w-1.5 rounded-full bg-rose-500" />}
                  </Link>
                );
              })}
            </nav>
            <form onSubmit={handleSearch} className="hidden min-w-0 max-w-[220px] flex-1 xl:block">
              <div className="relative">
                <Icon name="search" size={16} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
                <input
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                  className="input h-10 rounded-full bg-slate-100/80 pl-9 pr-12 text-xs focus:bg-white"
                  placeholder="Tìm sản phẩm..."
                  aria-label="Tìm kiếm sản phẩm"
                />
                <button type="submit" className="absolute right-1 top-1 flex h-8 w-8 items-center justify-center rounded-full text-slate-500 hover:bg-white hover:text-slate-900" aria-label="Tìm kiếm">
                  <Icon name="arrowRight" size={15} />
                </button>
              </div>
            </form>
          </div>

          <div className="flex items-center justify-end gap-1.5 sm:gap-2" ref={menuRef}>
            <ActionLink href="/cart" label="Giỏ hàng" badge={cartCount}>
              <Icon name="cart" size={19} />
            </ActionLink>
            {isAuthenticated && (
              <>
                <ChatUnreadBadge />
                <NotificationBell />
              </>
            )}
            {!ready ? (
              <div className="skeleton h-10 w-10 rounded-full" />
            ) : isAuthenticated ? (
              <details className="relative">
                <summary className="flex h-10 cursor-pointer list-none items-center gap-2 rounded-full border border-slate-200 bg-white py-1 pl-1 pr-2.5 text-sm font-medium text-slate-700 transition hover:border-slate-300 hover:bg-slate-50 [&::-webkit-details-marker]:hidden">
                  <Avatar name={session?.email} size={30} />
                  <span className="hidden max-w-28 truncate sm:block">{session?.email?.split("@")[0]}</span>
                  <Icon name="chevronDown" size={14} className="text-slate-400" />
                </summary>
                <div className="absolute right-0 mt-2 w-64 overflow-hidden rounded-2xl border border-slate-200 bg-white p-2 shadow-xl">
                  <div className="border-b border-slate-100 px-3 py-2">
                    <div className="truncate text-sm font-semibold text-slate-900">{session?.email}</div>
                    <div className="mt-1 flex flex-wrap gap-1">
                      {(session?.roles || []).map((role) => (
                        <Badge key={role} tone={role === "ADMIN" ? "violet" : "slate"}>{role}</Badge>
                      ))}
                    </div>
                  </div>
                  <Link href="/account" className="mt-1 flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-slate-600 hover:bg-slate-50">
                    <Icon name="user" size={16} /> Tài khoản của tôi
                  </Link>
                  <Link href="/account/orders" className="flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-slate-600 hover:bg-slate-50">
                    <Icon name="box" size={16} /> Đơn mua
                  </Link>
                  {isAdmin && <Link href="/admin" className="flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-slate-600 hover:bg-slate-50"><Icon name="shield" size={16} /> Trang quản trị</Link>}
                  {isSeller && <Link href="/seller" className="flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-slate-600 hover:bg-slate-50"><Icon name="store" size={16} /> Kênh người bán</Link>}
                  <button type="button" onClick={logout} className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm text-rose-600 hover:bg-rose-50">
                    <Icon name="logout" size={16} /> Đăng xuất
                  </button>
                </div>
              </details>
            ) : (
              <Link href={`/login?next=${encodeURIComponent(pathname)}`} className="btn btn-dark btn-sm h-10 rounded-full px-3 sm:px-4">
                <Icon name="user" size={15} />
                <span className="hidden sm:inline">Đăng nhập</span>
              </Link>
            )}
          </div>
        </div>

        {mobileOpen && (
          <div className="border-t border-slate-100 py-3 lg:hidden">
            <form onSubmit={handleSearch} className="mb-3">
              <div className="relative">
                <Icon name="search" size={17} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
                <input
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                  className="input pl-9"
                  placeholder="Tìm sản phẩm, thương hiệu..."
                  aria-label="Tìm kiếm sản phẩm"
                />
              </div>
            </form>
            <nav aria-label="Điều hướng di động" className="grid gap-1">
              {NAV_ITEMS.map((item) => {
                const active = item.href === "/" ? pathname === "/" : pathname.startsWith(item.href);
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    aria-current={active ? "page" : undefined}
                    className={cn("rounded-lg px-3 py-2.5 text-sm font-semibold", active ? "bg-slate-900 text-white" : item.accent ? "text-rose-600 hover:bg-rose-50" : "text-slate-600 hover:bg-slate-100")}
                  >
                    {item.label}
                  </Link>
                );
              })}
              {isAdmin && <Link href="/admin" className="rounded-lg px-3 py-2.5 text-sm font-medium text-brand-700 hover:bg-brand-50">Trang quản trị</Link>}
              {isSeller && <Link href="/seller" className="rounded-lg px-3 py-2.5 text-sm font-medium text-brand-700 hover:bg-brand-50">Kênh người bán</Link>}
            </nav>
          </div>
        )}
      </div>
    </header>
  );
}
