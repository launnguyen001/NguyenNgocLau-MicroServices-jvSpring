"use client";

import Link from "next/link";
import Icon from "@/components/icons";
import { AdminDashboardSkeleton, NanoReveal } from "@/components/nano-loading";
import {
  Alert,
  Badge,
  Button,
  Card,
  PageHeader,
  StatCard,
  StatusBadge,
  buttonClass,
} from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatMoney, formatNumber, shortId } from "@/lib/format";
import { useMemo, useState } from "react";

async function safe(promise) {
  try {
    return await promise;
  } catch {
    return null;
  }
}

const QUICK_ACTIONS = [
  {
    href: "/admin/products",
    label: "Sản phẩm & duyệt",
    description: "Duyệt và quản lý catalog sản phẩm",
    icon: "box",
    tone: "bg-emerald-50 text-emerald-700",
  },
  {
    href: "/admin/listings",
    label: "Listing & duyệt",
    description: "Duyệt và theo dõi listing của nhà bán",
    icon: "store",
    tone: "bg-sky-50 text-sky-700",
  },
  {
    href: "/admin/inventory",
    label: "Điều chỉnh tồn kho",
    description: "On-hand, reserved, movement",
    icon: "layers",
    tone: "bg-amber-50 text-amber-700",
  },
  {
    href: "/admin/moderation",
    label: "Hàng chờ kiểm duyệt",
    description: "Xử lý đề xuất catalog và đánh giá",
    icon: "shield",
    tone: "bg-amber-50 text-amber-700",
  },
  {
    href: "/admin/orders",
    label: "Đơn hàng",
    description: "Theo dõi và xử lý đơn hàng marketplace",
    icon: "shopping-bag",
    tone: "bg-rose-50 text-rose-700",
  },
  {
    href: "/admin/shipments",
    label: "Điều phối vận chuyển",
    description: "Admin cập nhật trạng thái shipment thay đơn vị vận chuyển",
    icon: "truck",
    tone: "bg-sky-50 text-sky-700",
  },
  {
    href: "/admin/users",
    label: "Người dùng",
    description: "Tài khoản và địa chỉ",
    icon: "users",
    tone: "bg-violet-50 text-violet-700",
  },
];

function toNumber(value) {
  const n = Number(value);
  return Number.isFinite(n) ? n : 0;
}

function SimpleBarChart({ rows, valueKey, labelKey, title, hint, onSelect, selectedKey, formatValue, emptyText = "Chưa có dữ liệu doanh thu." }) {
  const max = Math.max(1, ...rows.map((row) => toNumber(row[valueKey])));
  return (
    <Card className="p-5">
      <div className="flex items-start justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900">{title}</h2>
          {hint && <p className="mt-0.5 text-xs text-slate-500">{hint}</p>}
        </div>
        {selectedKey && <Badge tone="brand">Đang drilldown</Badge>}
      </div>
      <div className="mt-4 space-y-3">
        {rows.length ? rows.map((row) => {
          const value = toNumber(row[valueKey]);
          const pct = Math.max(4, (value / max) * 100);
          const active = selectedKey && selectedKey === row.key;
          return (
            <button
              key={row.key || row[labelKey]}
              type="button"
              onClick={() => onSelect?.(row)}
              className={`w-full rounded-xl border p-3 text-left transition ${active ? "border-brand-300 bg-brand-50/40" : "border-slate-200 hover:border-slate-300 hover:bg-slate-50"}`}
            >
              <div className="flex items-center justify-between gap-3 text-sm">
                <span className="min-w-0 truncate font-medium text-slate-800">{row[labelKey]}</span>
                <span className="shrink-0 font-semibold text-slate-900">{formatValue(value)}</span>
              </div>
              <div className="mt-2 h-2.5 overflow-hidden rounded-full bg-slate-100">
                <div className="h-full rounded-full bg-gradient-to-r from-violet-500 to-fuchsia-500" style={{ width: `${pct}%` }} />
              </div>
              {row.subLabel && <div className="mt-1.5 text-[11px] text-slate-500">{row.subLabel}</div>}
            </button>
          );
        }) : <div className="rounded-xl border border-dashed border-slate-200 px-4 py-8 text-center text-sm text-slate-500">{emptyText}</div>}
      </div>
    </Card>
  );
}

export default function AdminDashboardPage() {
  const { session } = useAuth();
  const [selectedSeller, setSelectedSeller] = useState(null);
  const { data, loading, error, reload } = useAsync(async () => {
    const [
      products,
      brands,
      categories,
      listings,
      reviews,
      users,
      sellers,
      inventories,
      reservations,
      recentProducts,
      recentUsers,
      moderation,
      ordersPage,
      productsAll,
      listingsAll,
      brandsAll,
    ] = await Promise.all([
      safe(api.product.get("/products?size=1")),
      safe(api.product.get("/brands?size=1")),
      safe(api.product.get("/categories?size=1")),
      safe(api.product.get("/listings?size=1")),
      safe(api.product.get("/reviews?size=1")),
      safe(api.user.get("/users?size=1")),
      safe(api.user.get("/sellers?size=200")),
      safe(api.product.get("/inventories")),
      safe(api.product.get("/inventory-reservations?size=1")),
      safe(api.product.get("/products?size=5&sort=createdAt,desc")),
      safe(api.user.get("/users?size=5&sort=createdAt,desc")),
      safe(api.product.get("/admin/moderation/pending-counts")),
      safe(api.order.get(qs("/orders/operations", { page: 0, size: 100 }))),
      safe(api.product.get("/products?size=200&sort=createdAt,desc")),
      safe(api.product.get("/listings?size=200&sort=createdAt,desc")),
      safe(api.product.get("/brands?size=200&sort=name,asc")),
    ]);
    return {
      counts: {
        products: products?.totalElements,
        brands: brands?.totalElements,
        categories: categories?.totalElements,
        listings: listings?.totalElements,
        reviews: reviews?.totalElements,
        users: users?.totalElements,
        sellers: sellers?.totalElements,
        inventories: Array.isArray(inventories) ? inventories.length : undefined,
        reservations: reservations?.totalElements,
      },
      recentProducts: recentProducts?.content || [],
      recentUsers: recentUsers?.content || [],
      moderationCounts: moderation || {},
      orders: ordersPage?.content || [],
      sellers: sellers?.content || [],
      productsAll: productsAll?.content || [],
      listingsAll: listingsAll?.content || [],
      brandsAll: brandsAll?.content || [],
    };
  }, []);

  const counts = data?.counts || {};
  const moderationCounts = data?.moderationCounts || {};
  const number = (value) => (value === undefined ? "—" : formatNumber(value));

  const sellerNameById = useMemo(() => {
    const map = new Map();
    (data?.sellers || []).forEach((s) => map.set(s.id, s.displayName || s.legalName || s.slug || shortId(s.id, 8)));
    return map;
  }, [data?.sellers]);
  const productMap = useMemo(() => new Map((data?.productsAll || []).map((p) => [p.id, p])), [data?.productsAll]);
  const listingMap = useMemo(() => new Map((data?.listingsAll || []).map((l) => [l.id, l])), [data?.listingsAll]);
  const brandMap = useMemo(() => new Map((data?.brandsAll || []).map((b) => [b.id, b])), [data?.brandsAll]);

  const revenueOrders = useMemo(() => (data?.orders || []).filter((o) => o.status !== "CANCELLED"), [data?.orders]);
  const totalRevenue = useMemo(() => revenueOrders.reduce((sum, o) => sum + toNumber(o.subtotal), 0), [revenueOrders]);

  const sellerRevenueRows = useMemo(() => {
    const map = new Map();
    for (const order of revenueOrders) {
      for (const item of order.items || []) {
        const sellerId = item.sellerId || "unknown";
        const row = map.get(sellerId) || { key: sellerId, label: sellerNameById.get(sellerId) || shortId(sellerId, 8), revenue: 0, orders: new Set(), qty: 0 };
        row.revenue += toNumber(item.unitPrice) * toNumber(item.quantity);
        row.qty += toNumber(item.quantity);
        row.orders.add(order.id);
        map.set(sellerId, row);
      }
    }
    return Array.from(map.values())
      .map((row) => ({ ...row, subLabel: `${row.orders.size} đơn · ${formatNumber(row.qty)} sản phẩm` }))
      .sort((a, b) => b.revenue - a.revenue);
  }, [revenueOrders, sellerNameById]);

  const selectedSellerRow = sellerRevenueRows.find((row) => row.key === selectedSeller) || null;
  const sellerDrilldownRows = useMemo(() => {
    if (!selectedSeller) return [];
    const map = new Map();
    for (const order of revenueOrders) {
      for (const item of order.items || []) {
        if ((item.sellerId || "unknown") !== selectedSeller) continue;
        const listing = listingMap.get(item.listingId);
        const product = listing ? productMap.get(listing.productId) : null;
        const brandName = (product?.brandId && brandMap.get(product.brandId)?.name) || "Chưa rõ brand";
        const key = `${product?.id || item.listingId || item.skuId}`;
        const label = product?.name || listing?.title || item.skuLabel || shortId(item.skuId, 8);
        const row = map.get(key) || { key, label, revenue: 0, qty: 0, orders: new Set(), brandName };
        row.revenue += toNumber(item.unitPrice) * toNumber(item.quantity);
        row.qty += toNumber(item.quantity);
        row.orders.add(order.id);
        map.set(key, row);
      }
    }
    return Array.from(map.values())
      .map((row) => ({ ...row, subLabel: `${row.brandName} · ${row.orders.size} đơn · SL ${formatNumber(row.qty)}` }))
      .sort((a, b) => b.revenue - a.revenue)
      .slice(0, 8);
  }, [revenueOrders, selectedSeller, listingMap, productMap, brandMap]);

  return (
    <div>
      <PageHeader
        eyebrow="Tổng quan"
        title={`Xin chào, ${session?.email?.split("@")[0] || "Admin"}`}
        description="Theo dõi catalog, listing, tồn kho và người dùng trên các API đang hoạt động."
        actions={
          <>
            <Link href="/admin/products" className={buttonClass("primary", "md")}>
              <Icon name="plus" size={16} />
              Tạo sản phẩm
            </Link>
            <Button
              variant="secondary"
              loading={loading}
              onClick={() => reload()}
            >
              {!loading && <Icon name="refresh" size={16} />}
              Làm mới
            </Button>
          </>
        }
      />

      {error && (
        <Alert tone="danger" title="Không tải được dashboard" className="mt-6">
          {error.message}
        </Alert>
      )}

      <NanoReveal
        loading={loading}
        className="mt-6"
        label="Đang tổng hợp dữ liệu bảng điều khiển…"
        skeleton={<AdminDashboardSkeleton label="Đang tổng hợp dữ liệu bảng điều khiển…" />}
      >
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-5">
            <StatCard
              label="Sản phẩm"
              value={number(counts.products)}
              icon="box"
              tone="brand"
              trend={`${number(counts.brands)} thương hiệu · ${number(counts.categories)} danh mục`}
            />
            <StatCard
              label="Listing"
              value={number(counts.listings)}
              icon="store"
              tone="sky"
              trend={`${number(counts.reviews)} đánh giá đã duyệt`}
            />
            <StatCard
              label="Người dùng"
              value={number(counts.users)}
              icon="users"
              tone="violet"
              trend={`${number(counts.sellers)} nhà bán`}
            />
            <StatCard
              label="Tồn kho"
              value={number(counts.inventories)}
              icon="layers"
              tone="amber"
              trend={`${number(counts.reservations)} reservation`}
            />
            <StatCard
              label="Doanh thu (đơn lấy được)"
              value={formatMoney(totalRevenue, "VND")}
              icon="chart"
              tone="rose"
              trend={`${formatNumber(revenueOrders.length)} đơn không hủy (tối đa 100)`}
            />
          </div>

          <div className="mt-6 grid gap-5 xl:grid-cols-2">
            <SimpleBarChart
              title="Doanh thu theo seller"
              hint="Bấm vào seller để drilldown sản phẩm/brand đóng góp doanh thu. Nguồn: orders/operations (admin)."
              rows={sellerRevenueRows}
              valueKey="revenue"
              labelKey="label"
              selectedKey={selectedSeller}
              onSelect={(row) => setSelectedSeller((prev) => (prev === row.key ? null : row.key))}
              formatValue={(v) => formatMoney(v, "VND")}
            />
            <SimpleBarChart
              title={selectedSellerRow ? `Drilldown seller · ${selectedSellerRow.label}` : "Drilldown theo seller"}
              hint={selectedSellerRow ? "Top sản phẩm mang doanh thu cho seller đã chọn." : "Chọn một seller ở chart bên trái để xem chi tiết."}
              rows={sellerDrilldownRows}
              valueKey="revenue"
              labelKey="label"
              onSelect={() => {}}
              formatValue={(v) => formatMoney(v, "VND")}
              emptyText={selectedSellerRow ? "Seller này chưa có dòng sản phẩm trong dữ liệu đã tải." : "Chưa chọn seller."}
            />
          </div>

          <Card className="mt-5 p-5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="font-bold text-slate-900">Hàng chờ kiểm duyệt</h2>
                <p className="mt-0.5 text-sm text-slate-500">Mở danh sách tương ứng để duyệt, từ chối hoặc tạm ngưng ngay trên từng dòng.</p>
              </div>
              <Link href="/admin/moderation" className="text-sm font-semibold text-brand-700 hover:underline">Mở hàng chờ</Link>
            </div>
            <div className="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-3 xl:grid-cols-5">
              {[
                ["Thương hiệu", "brands"], ["Danh mục", "categories"], ["Sản phẩm", "products"],
                ["Listing", "listings"], ["Đánh giá", "reviews"],
              ].map(([label, key]) => (
                <Link key={key} href={key === "products" ? "/admin/products" : key === "listings" ? "/admin/listings" : key === "reviews" ? "/admin/reviews" : "/admin/moderation"}
                  className="flex items-center justify-between rounded-xl border border-slate-200 px-3 py-2.5 transition hover:border-brand-200 hover:bg-brand-50/50">
                  <span className="text-sm text-slate-600">{label}</span>
                  <Badge tone={moderationCounts[key] ? "amber" : "slate"}>{moderationCounts[key] ?? "—"}</Badge>
                </Link>
              ))}
            </div>
          </Card>

          <div className="mt-6 grid gap-5 xl:grid-cols-[1.3fr_0.7fr]">
            <Card className="p-5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h2 className="text-lg font-bold text-slate-900">Thao tác nhanh</h2>
                  <p className="mt-0.5 text-sm text-slate-500">
                    Mở các khu vực quản trị thường dùng.
                  </p>
                </div>
                <Badge tone="slate">Lối tắt</Badge>
              </div>
              <div className="mt-4 grid gap-3 sm:grid-cols-2">
                {QUICK_ACTIONS.map((action) => (
                  <Link
                    key={action.href}
                    href={action.href}
                    className="group flex items-center gap-3 rounded-xl border border-slate-200 p-3.5 transition hover:border-brand-200 hover:bg-brand-50/30"
                  >
                    <span
                      className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${action.tone}`}
                    >
                      <Icon name={action.icon} size={19} />
                    </span>
                    <span className="min-w-0 flex-1">
                      <span className="block text-sm font-bold text-slate-900">
                        {action.label}
                      </span>
                      <span className="mt-0.5 block truncate text-xs text-slate-500">
                        {action.description}
                      </span>
                    </span>
                    <Icon
                      name="arrowRight"
                      size={16}
                      className="text-slate-300 transition group-hover:translate-x-0.5 group-hover:text-brand-600"
                    />
                  </Link>
                ))}
              </div>
            </Card>

            <Card className="p-5">
              <h2 className="text-lg font-bold text-slate-900">Trình tự xử lý</h2>
              <p className="mt-0.5 text-sm text-slate-500">Các bước giúp nội dung đủ điều kiện hiển thị và bán hàng.</p>
              <div className="mt-4 space-y-3">
                {[
                  ["01", "Duyệt catalog", "Brand, danh mục và sản phẩm phải được duyệt trước.", "/admin/moderation"],
                  ["02", "Xác minh nhà bán", "Nhà bán cần trạng thái ACTIVE và VERIFIED.", "/admin/sellers"],
                  ["03", "Duyệt listing", "Listing được duyệt mới xuất hiện trên cửa hàng.", "/admin/listings"],
                ].map(([step, title, description, href]) => (
                  <Link key={step} href={href} className="flex gap-3 rounded-xl border border-slate-200 p-3 transition hover:border-brand-200 hover:bg-brand-50/40">
                    <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-slate-100 text-xs font-bold text-slate-600">{step}</span>
                    <span><span className="block text-sm font-semibold text-slate-800">{title}</span><span className="mt-0.5 block text-xs leading-5 text-slate-500">{description}</span></span>
                  </Link>
                ))}
              </div>
            </Card>
          </div>

          <div className="mt-6 grid gap-5 xl:grid-cols-2">
            <Card className="overflow-hidden">
              <div className="flex items-center justify-between gap-2 border-b border-slate-100 px-5 py-4">
                <h2 className="text-sm font-bold text-slate-900">Sản phẩm gần đây</h2>
                <Link href="/admin/products" className="text-xs font-semibold text-brand-700">
                  Xem tất cả
                </Link>
              </div>
              <div className="divide-y divide-slate-100">
                {(data?.recentProducts || []).map((product) => (
                  <div key={product.id} className="flex items-center gap-3 px-5 py-3">
                    <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-gradient-to-br from-emerald-500 to-teal-700 text-xs font-bold text-white">
                      {(product.name || "SP").slice(0, 2).toUpperCase()}
                    </span>
                    <div className="min-w-0 flex-1">
                      <div className="truncate text-sm font-semibold text-slate-800">
                        {product.name}
                      </div>
                      <div className="text-xs text-slate-400">
                        {formatDateTime(product.createdAt)}
                      </div>
                    </div>
                    <StatusBadge status={product.approvalStatus} />
                  </div>
                ))}
                {!data?.recentProducts?.length && (
                  <div className="px-5 py-8 text-center text-sm text-slate-500">
                    Chưa có sản phẩm.
                  </div>
                )}
              </div>
            </Card>

            <Card className="overflow-hidden">
              <div className="flex items-center justify-between gap-2 border-b border-slate-100 px-5 py-4">
                <h2 className="text-sm font-bold text-slate-900">Người dùng gần đây</h2>
                <Link href="/admin/users" className="text-xs font-semibold text-brand-700">
                  Xem tất cả
                </Link>
              </div>
              <div className="divide-y divide-slate-100">
                {(data?.recentUsers || []).map((user) => (
                  <div key={user.id} className="flex items-center gap-3 px-5 py-3">
                    <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-slate-900 text-xs font-bold text-white">
                      {(user.displayName || user.email || "U").slice(0, 2).toUpperCase()}
                    </span>
                    <div className="min-w-0 flex-1">
                      <div className="truncate text-sm font-semibold text-slate-800">
                        {user.displayName || "Chưa đặt tên"}
                      </div>
                      <div className="truncate text-xs text-slate-400">
                        {user.email || user.phoneE164 || shortId(user.id)}
                      </div>
                    </div>
                    <StatusBadge status={user.accountStatus} />
                  </div>
                ))}
                {!data?.recentUsers?.length && (
                  <div className="px-5 py-8 text-center text-sm text-slate-500">
                    Chưa có người dùng.
                  </div>
                )}
              </div>
            </Card>
          </div>
      </NanoReveal>
    </div>
  );
}
