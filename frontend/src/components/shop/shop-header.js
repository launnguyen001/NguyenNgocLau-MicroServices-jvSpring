"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { useAuth } from "@/lib/auth-context";
import Icon from "@/components/icons";
import NotificationBell from "@/components/notifications/notification-bell";
import { Avatar, Badge, cn } from "@/components/ui";

const NAV_ITEMS = [
  { href: "/", label: "Trang chủ" },
  { href: "/products", label: "Sản phẩm" },
  { href: "/sellers", label: "Nhà bán" },
  { href: "/products?sort=new", label: "Mới nhất" },
  { href: "/cart", label: "Giỏ hàng" },
];

export default function ShopHeader() {
  const pathname = usePathname();
  const router = useRouter();
  const { session, ready, isAuthenticated, isAdmin, hasRole, logout } = useAuth();
  const isSeller = hasRole("SELLER");
  const [query, setQuery] = useState("");
  const [mobileOpen, setMobileOpen] = useState(false);
  const menuRef = useRef(null);

  useEffect(() => {
    setMobileOpen(false);
  }, [pathname]);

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

  const handleSearch = (event) => {
    event.preventDefault();
    const value = query.trim();
    router.push(value ? `/products?q=${encodeURIComponent(value)}` : "/products");
    setMobileOpen(false);
  };

  return (
    <header className="sticky top-0 z-50 border-b border-slate-200/80 bg-white/90 backdrop-blur-xl">
      <div className="shop-container">
        <div className="flex h-16 items-center justify-between gap-4">
          <div className="flex items-center gap-2">
            <button
              type="button"
              className="btn btn-ghost -ml-2 px-2 lg:hidden"
              onClick={() => setMobileOpen((value) => !value)}
              aria-label="Mở menu"
            >
              <Icon name="menu" size={22} />
            </button>
            <Link href="/" className="flex items-center gap-2.5">
              <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-brand-500 to-teal-700 text-white shadow-sm">
                <Icon name="store" size={20} />
              </span>
              <span className="hidden text-[15px] font-extrabold tracking-tight text-slate-900 sm:block">
                NguyenNgocLau
                <span className="ml-1 font-semibold text-brand-700">Market</span>
              </span>
            </Link>
          </div>

          <nav className="hidden items-center gap-1 lg:flex">
            {NAV_ITEMS.map((item) => {
              const active =
                item.href === "/"
                  ? pathname === "/"
                  : pathname.startsWith(item.href.split("?")[0]);
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  className={cn(
                    "rounded-lg px-3 py-2 text-sm font-medium transition",
                    active
                      ? "bg-brand-50 text-brand-800"
                      : "text-slate-600 hover:bg-slate-100 hover:text-slate-900",
                  )}
                >
                  {item.label}
                </Link>
              );
            })}
          </nav>

          <form
            onSubmit={handleSearch}
            className="hidden min-w-0 flex-1 items-center md:flex md:max-w-md"
          >
            <div className="relative w-full">
              <Icon
                name="search"
                size={17}
                className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400"
              />
              <input
                value={query}
                onChange={(event) => setQuery(event.target.value)}
                className="input h-10 rounded-full bg-slate-100/80 pl-9 pr-20 focus:bg-white"
                placeholder="Tìm sản phẩm, thương hiệu…"
                aria-label="Tìm kiếm sản phẩm"
              />
              <button
                type="submit"
                className="absolute right-1 top-1 h-8 rounded-full bg-slate-900 px-3 text-xs font-semibold text-white hover:bg-slate-700"
              >
                Tìm
              </button>
            </div>
          </form>

          <div className="flex items-center gap-1.5" ref={menuRef}>
            {isAdmin && (
              <Link
                href="/admin"
                className="btn btn-secondary btn-sm hidden items-center gap-1.5 sm:inline-flex"
              >
                <Icon name="shield" size={15} />
                Quản trị
              </Link>
            )}

            {isSeller && !isAdmin && (
              <Link
                href="/seller"
                className="btn btn-secondary btn-sm hidden items-center gap-1.5 sm:inline-flex"
              >
                <Icon name="store" size={15} />
                Kênh người bán
              </Link>
            )}

            {isAuthenticated && <Link href="/chat" aria-label="Tin nhắn" className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-600 hover:bg-slate-50"><Icon name="message-circle" size={18}/></Link>}
            {isAuthenticated && <NotificationBell />}
            {!ready ? (
              <div className="skeleton h-9 w-9 rounded-full" />
            ) : isAuthenticated ? (
              <details className="relative">
                <summary className="flex cursor-pointer list-none items-center gap-2 rounded-full border border-slate-200 bg-white py-1 pl-1 pr-2.5 text-sm font-medium text-slate-700 transition hover:border-slate-300 hover:bg-slate-50 [&::-webkit-details-marker]:hidden">
                  <Avatar name={session?.email} size={30} />
                  <span className="hidden max-w-32 truncate sm:block">
                    {session?.email?.split("@")[0]}
                  </span>
                  <Icon name="chevronDown" size={14} className="text-slate-400" />
                </summary>
                <div className="absolute right-0 mt-2 w-64 overflow-hidden rounded-2xl border border-slate-200 bg-white p-2 shadow-xl">
                  <div className="border-b border-slate-100 px-3 py-2">
                    <div className="truncate text-sm font-semibold text-slate-900">
                      {session?.email}
                    </div>
                    <div className="mt-1 flex flex-wrap gap-1">
                      {(session?.roles || []).map((role) => (
                        <Badge key={role} tone={role === "ADMIN" ? "violet" : "slate"}>
                          {role}
                        </Badge>
                      ))}
                    </div>
                  </div>
                  <Link
                    href="/account"
                    className="mt-1 flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-slate-600 hover:bg-slate-50 hover:text-slate-900"
                  >
                    <Icon name="user" size={16} />
                    Tài khoản của tôi
                  </Link>
                  <Link href="/account/orders" className="mt-1 flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-slate-600 hover:bg-slate-50 hover:text-slate-900">
                    <Icon name="box" size={16} />
                    Đơn mua
                  </Link>
                  {isAdmin && (
                    <Link
                      href="/admin"
                      className="flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-slate-600 hover:bg-slate-50 hover:text-slate-900"
                    >
                      <Icon name="shield" size={16} />
                      Trang quản trị
                    </Link>
                  )}
                  {isSeller && (
                    <Link
                      href="/seller"
                      className="flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-slate-600 hover:bg-slate-50 hover:text-slate-900"
                    >
                      <Icon name="store" size={16} />
                      Kênh người bán
                    </Link>
                  )}
                  <button
                    type="button"
                    onClick={logout}
                    className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm text-rose-600 hover:bg-rose-50"
                  >
                    <Icon name="logout" size={16} />
                    Đăng xuất
                  </button>
                </div>
              </details>
            ) : (
              <Link href={`/login?next=${encodeURIComponent(pathname)}`} className="btn btn-dark btn-sm">
                <Icon name="user" size={15} />
                Đăng nhập
              </Link>
            )}
          </div>
        </div>

        {mobileOpen && (
          <div className="border-t border-slate-100 py-3 lg:hidden">
            <form onSubmit={handleSearch} className="mb-3 md:hidden">
              <div className="relative">
                <Icon
                  name="search"
                  size={17}
                  className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400"
                />
                <input
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                  className="input pl-9"
                  placeholder="Tìm sản phẩm…"
                  aria-label="Tìm kiếm sản phẩm"
                />
              </div>
            </form>
            <div className="grid gap-1">
              {NAV_ITEMS.map((item) => (
                <Link
                  key={item.href}
                  href={item.href}
                  className="rounded-lg px-3 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 hover:text-slate-900"
                >
                  {item.label}
                </Link>
              ))}
              {isAdmin && (
                <Link
                  href="/admin"
                  className="rounded-lg px-3 py-2 text-sm font-medium text-brand-700 hover:bg-brand-50"
                >
                  Trang quản trị
                </Link>
              )}
              {isSeller && (
                <Link
                  href="/seller"
                  className="rounded-lg px-3 py-2 text-sm font-medium text-brand-700 hover:bg-brand-50"
                >
                  Kênh người bán
                </Link>
              )}
            </div>
          </div>
        )}
      </div>
    </header>
  );
}
