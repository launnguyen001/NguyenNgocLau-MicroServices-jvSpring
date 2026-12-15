"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState } from "react";
import Icon from "@/components/icons";
import {
  Avatar,
  Badge,
  Button,
  Card,
  StatusBadge,
  buttonClass,
  cn,
} from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { useSeller } from "@/lib/seller-context";

const NAV_GROUPS = [
  {
    label: "Tổng quan",
    items: [{ href: "/seller", label: "Bảng điều khiển", icon: "dashboard" }],
  },
  {
    label: "Kinh doanh",
    items: [
      { href: "/seller/products", label: "Catalog sản phẩm", icon: "box" },
      { href: "/seller/catalog-requests/brand", label: "Đề xuất Brand", icon: "tag" },
      { href: "/seller/catalog-requests/category", label: "Đề xuất Category", icon: "layers" },
      { href: "/seller/listings", label: "Listing của tôi", icon: "store" },
      { href: "/seller/inventory", label: "Tồn kho", icon: "layers" },
      { href: "/seller/orders", label: "Đơn hàng & vận chuyển", icon: "truck" },
      { href: "/seller/reviews", label: "Đánh giá", icon: "star" },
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
    label: "Cửa hàng",
    items: [
      { href: "/seller/settings", label: "Hồ sơ & thanh toán", icon: "settings" },
    ],
  },
];

const ALL_ITEMS = NAV_GROUPS.flatMap((group) => group.items);

function SellerSwitcher({ sellers, seller, onSelect }) {
  if (!sellers.length) return null;
  if (sellers.length === 1) {
    return (
      <div className="rounded-xl bg-white/5 px-3 py-2.5 ring-1 ring-white/10">
        <div className="text-[10px] font-bold uppercase tracking-[0.16em] text-slate-500">
          Cửa hàng đang quản lý
        </div>
        <div className="mt-1 truncate text-sm font-semibold text-white">
          {seller?.displayName}
        </div>
        <div className="truncate text-[11px] text-slate-400">{seller?.slug}</div>
      </div>
    );
  }
  return (
    <div className="rounded-xl bg-white/5 px-3 py-2.5 ring-1 ring-white/10">
      <label
        htmlFor="seller-switcher"
        className="text-[10px] font-bold uppercase tracking-[0.16em] text-slate-500"
      >
        Cửa hàng đang quản lý
      </label>
      <select
        id="seller-switcher"
        value={seller?.id || ""}
        onChange={(event) => onSelect(event.target.value)}
        className="mt-1 w-full rounded-lg border border-white/10 bg-slate-900 px-2 py-1.5 text-sm font-semibold text-white outline-none focus:border-brand-400"
      >
        {sellers.map((item) => (
          <option key={item.id} value={item.id}>
            {item.displayName}
          </option>
        ))}
      </select>
    </div>
  );
}

function SidebarContent({ pathname, session, seller, sellers, role, onSelectSeller, logout, onNavigate }) {
  return (
    <div className="flex h-full flex-col">
      <div className="flex h-16 items-center gap-2.5 px-5">
        <Link href="/seller" className="flex items-center gap-2.5 text-white" onClick={onNavigate}>
          <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-brand-400 to-teal-700 text-white shadow-lg shadow-brand-950/30">
            <Icon name="store" size={19} />
          </span>
          <span>
            <span className="block text-[13px] font-extrabold leading-tight tracking-tight">
              NNL Seller
            </span>
            <span className="block text-[10px] font-medium text-slate-400">
              Kênh người bán
            </span>
          </span>
        </Link>
      </div>

      <div className="px-3 pb-3">
        <SellerSwitcher
          sellers={sellers}
          seller={seller}
          onSelect={onSelectSeller}
        />
      </div>

      <nav className="flex-1 space-y-5 overflow-y-auto px-3 pb-3">
        {NAV_GROUPS.filter(group => group.label !== "Cửa hàng" || role === "OWNER" || role === "MANAGER").map((group) => (
          <div key={group.label}>
            <div className="px-3 pb-1.5 text-[10px] font-bold uppercase tracking-[0.18em] text-slate-500">
              {group.label}
            </div>
            <div className="space-y-0.5">
              {group.items.map((item) => {
                const active =
                  item.href === "/seller"
                    ? pathname === "/seller"
                    : pathname === item.href ||
                      pathname.startsWith(`${item.href}/`);
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    onClick={onNavigate}
                    className={cn("admin-link", active && "admin-link-active")}
                  >
                    <Icon name={item.icon} size={18} className="shrink-0" />
                    <span className="flex-1">{item.label}</span>
                    {active && (
                      <span className="h-1.5 w-1.5 rounded-full bg-brand-400" />
                    )}
                  </Link>
                );
              })}
            </div>
          </div>
        ))}

        <div className="rounded-xl border border-white/10 bg-white/5 p-3 text-[11px] leading-5 text-slate-400">
          <div className="flex items-center gap-1.5 font-semibold text-slate-300">
            <Icon name="info" size={13} />
            Quyền tồn kho
          </div>
          <p className="mt-1">
            OWNER/MANAGER được tạo inventory và điều chỉnh on-hand. STAFF chỉ xem tồn kho và lịch sử movement.
          </p>
        </div>
      </nav>

      <div className="border-t border-white/10 p-3">
        <div className="rounded-xl bg-white/5 p-3">
          <div className="flex items-center gap-2.5">
            <Avatar name={seller?.displayName || session?.email} size={34} />
            <div className="min-w-0 flex-1">
              <div className="truncate text-xs font-semibold text-white">
                {session?.email}
              </div>
              <div className="mt-0.5 flex flex-wrap gap-1">
                <Badge
                  tone="green"
                  className="bg-brand-400/15 px-1.5 py-0.5 text-[9px] text-brand-200 ring-brand-400/20"
                >
                  SELLER
                </Badge>
                {seller && <StatusBadge status={seller.accountStatus} />}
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

function CenteredState({ children }) {
  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10">
      <Card className="w-full max-w-lg p-8 text-center">{children}</Card>
    </div>
  );
}

export default function SellerShell({ children }) {
  const pathname = usePathname();
  const { session, ready, isAdmin, logout } = useAuth();
  const { loading, error, seller, sellers, role, refresh, selectSeller } = useSeller();
  const [mobileOpen, setMobileOpen] = useState(false);

  useEffect(() => {
    setMobileOpen(false);
  }, [pathname]);

  if (!ready) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50">
        <div className="flex items-center gap-3 rounded-2xl border border-slate-200 bg-white px-6 py-4 text-sm font-medium text-slate-600 shadow-sm">
          <span className="h-5 w-5 animate-spin rounded-full border-2 border-slate-200 border-t-brand-600" />
          Đang kiểm tra phiên đăng nhập…
        </div>
      </div>
    );
  }

  if (!session) {
    return (
      <CenteredState>
        <span className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-brand-600 text-white">
          <Icon name="store" size={26} />
        </span>
        <h1 className="mt-4 text-2xl font-bold text-slate-900">
          Đăng nhập kênh người bán
        </h1>
        <p className="mt-2 text-sm leading-6 text-slate-500">
          Kênh người bán dùng JWT do User Service phát hành. Bạn cần là thành
          viên đang hoạt động của một nhà bán để quản lý listing, SKU và hồ sơ
          cửa hàng.
        </p>
        <div className="mt-6 flex flex-col gap-2 sm:flex-row sm:justify-center">
          <Link href="/login?next=%2Fseller" className={buttonClass("primary", "lg")}>
            Đăng nhập
          </Link>
          <Link href="/" className={buttonClass("secondary", "lg")}>
            Về cửa hàng
          </Link>
        </div>
        <div className="mt-6 rounded-xl bg-slate-50 p-4 text-left text-xs leading-5 text-slate-500">
          Tài khoản demo:{" "}
          <span className="font-semibold text-slate-700">seller@example.test</span>{" "}
          / <span className="font-mono">demo-seller-123</span>
        </div>
      </CenteredState>
    );
  }

  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50">
        <div className="flex items-center gap-3 rounded-2xl border border-slate-200 bg-white px-6 py-4 text-sm font-medium text-slate-600 shadow-sm">
          <span className="h-5 w-5 animate-spin rounded-full border-2 border-slate-200 border-t-brand-600" />
          Đang tìm nhà bán của bạn…
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <CenteredState>
        <span className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-rose-50 text-rose-600">
          <Icon name="alert" size={26} />
        </span>
        <h1 className="mt-4 text-2xl font-bold text-slate-900">
          Không tải được kênh người bán
        </h1>
        <p className="mt-2 text-sm leading-6 text-slate-500">{error}</p>
        <div className="mt-6 flex flex-col gap-2 sm:flex-row sm:justify-center">
          <Link href="/become-seller" className={buttonClass("primary", "lg")}>Mở cửa hàng mới</Link>
          <Button onClick={() => refresh()}>
            <Icon name="refresh" size={16} />
            Thử lại
          </Button>
          <Button variant="secondary" onClick={logout}>
            Đăng xuất
          </Button>
        </div>
      </CenteredState>
    );
  }

  if (!seller) {
    return (
      <CenteredState>
        <span className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-amber-50 text-amber-700">
          <Icon name="shield" size={26} />
        </span>
        <h1 className="mt-4 text-2xl font-bold text-slate-900">
          Tài khoản chưa gắn với nhà bán
        </h1>
        <p className="mt-2 text-sm leading-6 text-slate-500">
          Tài khoản{" "}
          <span className="font-semibold text-slate-700">{session.email}</span>{" "}
          chưa là thành viên đang hoạt động của nhà bán nào. User Service chưa có
          endpoint tự đăng ký seller; hồ sơ seller và membership OWNER được tạo
          bởi quản trị viên.
        </p>
        <div className="mt-5 rounded-xl bg-slate-50 p-4 text-left text-xs leading-6 text-slate-500">
          <div className="font-semibold text-slate-700">Cách mở kênh người bán</div>
          <ol className="mt-1 list-decimal space-y-1 pl-4">
            <li>Quản trị viên tạo seller tại mục Nhà bán với owner là tài khoản này.</li>
            <li>Hệ thống tự tạo membership OWNER trạng thái ACTIVE.</li>
            <li>Quay lại trang này và bấm “Kiểm tra lại”.</li>
          </ol>
        </div>
        <div className="mt-6 flex flex-col gap-2 sm:flex-row sm:justify-center">
          <Button onClick={() => refresh()}>
            <Icon name="refresh" size={16} />
            Kiểm tra lại
          </Button>
          {isAdmin && (
            <Link href="/admin/sellers" className={buttonClass("secondary", "lg")}>
              <Icon name="shield" size={16} />
              Quản lý nhà bán
            </Link>
          )}
          <Button variant="secondary" onClick={logout}>
            Đăng xuất
          </Button>
        </div>
        <div className="mt-6 rounded-xl bg-slate-50 p-4 text-left text-xs leading-5 text-slate-500">
          Hoặc dùng tài khoản demo:{" "}
          <span className="font-semibold text-slate-700">seller@example.test</span>{" "}
          / <span className="font-mono">demo-seller-123</span>
        </div>
      </CenteredState>
    );
  }

  const current =
    ALL_ITEMS.find(
      (item) =>
        pathname === item.href || pathname.startsWith(`${item.href}/`),
    ) || ALL_ITEMS[0];

  return (
    <div className="min-h-screen bg-slate-50">
      <aside className="fixed inset-y-0 left-0 z-40 hidden w-64 bg-slate-950 lg:block">
        <SidebarContent
          pathname={pathname}
          session={session}
          seller={seller}
          sellers={sellers}
          role={role}
          onSelectSeller={selectSeller}
          logout={logout}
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
              seller={seller}
              sellers={sellers}
              role={role}
              onSelectSeller={selectSeller}
              logout={logout}
              onNavigate={() => setMobileOpen(false)}
            />
          </aside>
        </div>
      )}

      <div className="lg:pl-64">
        <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/85 backdrop-blur-xl">
          <div className="flex h-16 items-center gap-3 px-4 sm:px-6 lg:px-8">
            <button
              type="button"
              className="btn btn-ghost px-2 lg:hidden"
              onClick={() => setMobileOpen(true)}
              aria-label="Mở menu người bán"
            >
              <Icon name="menu" size={22} />
            </button>
            <div className="flex min-w-0 items-center gap-2 text-sm">
              <Link
                href="/seller"
                className="hidden text-slate-400 hover:text-slate-700 sm:block"
              >
                Seller
              </Link>
              <Icon
                name="chevronRight"
                size={13}
                className="hidden text-slate-300 sm:block"
              />
              <span className="truncate font-semibold text-slate-800">
                {current.label}
              </span>
            </div>
            <div className="ml-auto flex items-center gap-2">
              <div className="hidden items-center gap-1.5 rounded-full bg-brand-50 px-2.5 py-1 text-[11px] font-semibold text-brand-700 sm:flex">
                <Icon name="store" size={13} />
                {seller.displayName}
              </div>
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
