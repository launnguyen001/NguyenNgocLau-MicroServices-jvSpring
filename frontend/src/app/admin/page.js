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
import RevenueDashboard from "@/components/revenue/revenue-dashboard";
import { useAuth } from "@/lib/auth-context";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatDateTime, formatNumber } from "@/lib/format";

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

export default function AdminDashboardPage() {
  const { session } = useAuth();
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
    };
  }, []);

  const counts = data?.counts || {};
  const moderationCounts = data?.moderationCounts || {};
  const number = (value) => (value === undefined ? "—" : formatNumber(value));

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
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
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
          </div>

          <section className="mt-8" id="revenue">
            <div className="mb-4 flex items-center justify-between gap-3">
              <div>
                <h2 className="text-lg font-bold text-slate-900">Trung tâm doanh thu</h2>
                <p className="mt-0.5 text-xs text-slate-500">Metric, phân tích theo Seller/Brand/Danh mục và drill-down chi tiết ngay trong dashboard.</p>
              </div>
              <Link href="/admin/revenue" className={buttonClass("secondary", "sm")}>Mở trang chuyên sâu</Link>
            </div>
            <RevenueDashboard embedded />
          </section>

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
