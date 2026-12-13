"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import ProductCard from "@/components/shop/product-card";
import {
  Alert,
  Badge,
  Card,
  EmptyState,
  LoadingPanel,
  buttonClass,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatMoney, formatNumber } from "@/lib/format";

const FEATURES = [
  {
    icon: "shield",
    title: "Nhà bán xác minh",
    text: "Hồ sơ seller, pháp lý và tài khoản nhận tiền được quản lý tập trung tại User Service.",
  },
  {
    icon: "box",
    title: "Catalog chuẩn hoá",
    text: "Thương hiệu, danh mục, sản phẩm và listing được tách bạch theo từng nhà bán.",
  },
  {
    icon: "layers",
    title: "Tồn kho theo thời gian thực",
    text: "Inventory, reservation và lịch sử biến động giúp kiểm soát số lượng khả dụng.",
  },
  {
    icon: "star",
    title: "Đánh giá công khai",
    text: "Chỉ các đánh giá đã được duyệt mới hiển thị trên gian hàng.",
  },
];

function HeroSearch() {
  const router = useRouter();
  const [query, setQuery] = useState("");
  const submit = (event) => {
    event.preventDefault();
    router.push(
      query.trim() ? `/products?q=${encodeURIComponent(query.trim())}` : "/products",
    );
  };
  return (
    <form onSubmit={submit} className="mt-6 flex w-full max-w-xl gap-2">
      <div className="relative flex-1">
        <Icon
          name="search"
          size={18}
          className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-slate-400"
        />
        <input
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          className="input h-12 rounded-2xl border-white/10 bg-white/95 pl-11 text-slate-900 shadow-lg placeholder:text-slate-400 focus:border-brand-300"
          placeholder="Bạn muốn tìm gì hôm nay?"
          aria-label="Tìm kiếm sản phẩm"
        />
      </div>
      <button type="submit" className="btn btn-primary btn-lg shrink-0 shadow-lg">
        Tìm kiếm
        <Icon name="arrowRight" size={17} />
      </button>
    </form>
  );
}

export default function HomePage() {
  const {
    data,
    loading,
    error,
  } = useAsync(
    async () => {
      const [search, categories, brands] = await Promise.all([
        api.product.get("/listings/search?size=8&sort=newest"),
        api.product.get("/categories?size=8&sort=displayOrder,asc"),
        api.product.get("/brands?size=8&sort=name,asc"),
      ]);
      const products = (search.items || []).map((listing) => ({
        id: listing.productId,
        listingId: listing.listingId,
        brandId: listing.brandId,
        categoryId: listing.categoryId,
        name: listing.productName,
        slug: listing.productSlug,
        description: listing.description,
        approvalStatus: "APPROVED",
        title: listing.title,
        sellerName: listing.sellerName,
        priceLabel: listing.priceMinByCurrency?.VND == null
          ? ""
          : formatMoney(listing.priceMinByCurrency.VND, "VND"),
      }));
      return {
        products: { content: products, totalElements: search.total || 0 },
        categories,
        brands,
      };
    },
    [],
  );

  const brandMap = useMemo(() => {
    const map = new Map();
    (data?.brands?.content || []).forEach((brand) => map.set(brand.id, brand));
    return map;
  }, [data]);

  const categoryMap = useMemo(() => {
    const map = new Map();
    (data?.categories?.content || []).forEach((category) =>
      map.set(category.id, category),
    );
    return map;
  }, [data]);

  return (
    <div className="pb-16">
      <section className="gradient-mesh relative overflow-hidden">
        <div className="absolute inset-0 opacity-[0.12] [background-image:linear-gradient(white_1px,transparent_1px),linear-gradient(90deg,white_1px,transparent_1px)] [background-size:48px_48px]" />
        <div className="shop-container relative grid gap-12 py-16 lg:grid-cols-[1.1fr_0.9fr] lg:py-24">
          <div className="self-center">
            <div className="inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/10 px-3 py-1.5 text-xs font-semibold text-brand-100 backdrop-blur">
              <span className="h-1.5 w-1.5 rounded-full bg-brand-300" />
              Marketplace đa nhà bán · Product & User Service
            </div>
            <h1 className="mt-6 max-w-2xl text-4xl font-black leading-[1.08] tracking-tight text-white sm:text-5xl lg:text-6xl">
              Mua sắm từ những{" "}
              <span className="bg-gradient-to-r from-brand-300 to-emerald-200 bg-clip-text text-transparent">
                nhà bán đáng tin cậy
              </span>
            </h1>
            <p className="mt-5 max-w-xl text-base leading-7 text-slate-300">
              Khám phá catalog sản phẩm, so sánh listing và giá bán từ nhiều
              seller. Mọi dữ liệu được kết nối trực tiếp với backend
              microservices hiện có.
            </p>
            <HeroSearch />
            <div className="mt-5 flex flex-wrap gap-x-5 gap-y-2 text-xs font-medium text-slate-300">
              <span className="inline-flex items-center gap-1.5">
                <Icon name="check" size={14} className="text-brand-300" />
                Nhà bán xác minh
              </span>
              <span className="inline-flex items-center gap-1.5">
                <Icon name="check" size={14} className="text-brand-300" />
                Giá bán minh bạch
              </span>
              <span className="inline-flex items-center gap-1.5">
                <Icon name="check" size={14} className="text-brand-300" />
                Đánh giá đã kiểm duyệt
              </span>
            </div>
          </div>

          <div className="relative hidden self-center lg:block">
            <div className="absolute -inset-6 rounded-[2.5rem] bg-white/5 blur-2xl" />
            <div className="relative rounded-[2rem] border border-white/15 bg-white/10 p-5 shadow-2xl backdrop-blur-xl">
              <div className="flex items-center justify-between">
                <div className="text-xs font-semibold uppercase tracking-widest text-brand-200">
                  Tổng quan sàn
                </div>
                <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-white/10 text-white">
                  <Icon name="sparkles" size={17} />
                </span>
              </div>
              <div className="mt-5 grid grid-cols-2 gap-3">
                {[
                  {
                    label: "Listing đang bán",
                    value: data?.products?.totalElements,
                    icon: "box",
                  },
                  {
                    label: "Danh mục",
                    value: data?.categories?.totalElements,
                    icon: "grid",
                  },
                  {
                    label: "Thương hiệu",
                    value: data?.brands?.totalElements,
                    icon: "tag",
                  },
                  {
                    label: "Nhà bán",
                    value: "Verified",
                    icon: "store",
                  },
                ].map((item) => (
                  <div
                    key={item.label}
                    className="rounded-2xl border border-white/10 bg-white/10 p-4"
                  >
                    <Icon name={item.icon} size={18} className="text-brand-200" />
                    <div className="mt-3 text-2xl font-bold text-white">
                      {item.value === undefined
                        ? "—"
                        : typeof item.value === "number"
                          ? formatNumber(item.value)
                          : item.value}
                    </div>
                    <div className="mt-0.5 text-xs text-slate-300">{item.label}</div>
                  </div>
                ))}
              </div>
              <div className="mt-4 rounded-2xl border border-white/10 bg-slate-950/30 p-4">
                <div className="flex items-center gap-3">
                  <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-400/20 text-brand-200">
                    <Icon name="database" size={20} />
                  </span>
                  <div>
                    <div className="text-sm font-semibold text-white">
                      Kết nối backend trực tiếp
                    </div>
                    <div className="text-xs text-slate-400">
                      /api/user → :8082 · /api/product → :8081
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      <div className="shop-container">
        {error && (
          <Alert tone="warning" title="Chưa tải được dữ liệu" className="mt-8">
            {error.message} Khởi động product-service và user-service rồi tải lại
            trang.
          </Alert>
        )}

        <section className="mt-14">
          <div className="flex flex-wrap items-end justify-between gap-4">
            <div>
              <div className="text-xs font-bold uppercase tracking-[0.16em] text-brand-700">
                Danh mục
              </div>
              <h2 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">
                Mua sắm theo danh mục
              </h2>
            </div>
            <Link href="/products" className="text-sm font-semibold text-brand-700 hover:text-brand-800">
              Xem tất cả →
            </Link>
          </div>

          {loading ? (
            <div className="mt-6 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              {Array.from({ length: 8 }).map((_, index) => (
                <div key={index} className="skeleton h-24" />
              ))}
            </div>
          ) : (
            <div className="mt-6 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              {(data?.categories?.content || []).map((category, index) => (
                <Link
                  key={category.id}
                  href={`/products?category=${category.id}`}
                  className="card card-hover flex items-center gap-4 p-4"
                >
                  <span
                    className={`flex h-12 w-12 shrink-0 items-center justify-center rounded-xl text-white ${
                      [
                        "bg-emerald-600",
                        "bg-sky-600",
                        "bg-amber-500",
                        "bg-violet-600",
                      ][index % 4]
                    }`}
                  >
                    <Icon name="grid" size={21} />
                  </span>
                  <span className="min-w-0">
                    <span className="block truncate text-sm font-bold text-slate-900">
                      {category.name}
                    </span>
                    <span className="mt-0.5 block truncate text-xs text-slate-500">
                      {category.description || `Danh mục #${index + 1}`}
                    </span>
                  </span>
                </Link>
              ))}
              {!data?.categories?.content?.length && (
                <div className="col-span-full">
                  <EmptyState
                    icon="grid"
                    title="Chưa có danh mục"
                    description="Tạo danh mục trong trang quản trị để hiển thị tại đây."
                    action={
                      <Link href="/admin/categories" className={buttonClass("dark", "sm")}>
                        Mở quản trị danh mục
                      </Link>
                    }
                  />
                </div>
              )}
            </div>
          )}
        </section>

        <section className="mt-16">
          <div className="flex flex-wrap items-end justify-between gap-4">
            <div>
              <div className="text-xs font-bold uppercase tracking-[0.16em] text-brand-700">
                Catalog
              </div>
              <h2 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">
                Sản phẩm nổi bật
              </h2>
              <p className="mt-1 text-sm text-slate-500">
                Listing đã duyệt có SKU hoạt động, được tìm từ OpenSearch.
              </p>
            </div>
            <Link href="/products" className="text-sm font-semibold text-brand-700 hover:text-brand-800">
              Xem tất cả →
            </Link>
          </div>

          {loading ? (
            <div className="mt-6">
              <LoadingPanel label="Đang tải catalog…" rows={3} />
            </div>
          ) : data?.products?.content?.length ? (
            <div className="mt-6 grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
              {data.products.content.map((product, index) => (
                <ProductCard
                  key={product.listingId || product.id}
                  product={product}
                  index={index}
                  brand={brandMap.get(product.brandId)}
                  category={categoryMap.get(product.categoryId)}
                  title={product.title || product.name}
                  footer={product.sellerName ? (
                    <span className="truncate text-xs font-medium text-slate-500">
                      {product.priceLabel ? `${product.priceLabel} · ` : ""}{product.sellerName}
                    </span>
                  ) : undefined}
                />
              ))}
            </div>
          ) : (
            <div className="mt-6">
              <EmptyState
                icon="box"
                title="Chưa có listing đang bán"
                description="Các sản phẩm sẽ xuất hiện khi có listing đã duyệt và SKU đang hoạt động."
              />
            </div>
          )}
        </section>

        <section className="mt-16">
          <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-4">
            {FEATURES.map((feature) => (
              <Card key={feature.title} className="p-5">
                <span className="flex h-11 w-11 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
                  <Icon name={feature.icon} size={21} />
                </span>
                <h3 className="mt-4 text-sm font-bold text-slate-900">
                  {feature.title}
                </h3>
                <p className="mt-1.5 text-sm leading-6 text-slate-500">{feature.text}</p>
              </Card>
            ))}
          </div>
        </section>

        <section className="mt-16 overflow-hidden rounded-3xl bg-slate-900 px-6 py-10 sm:px-10">
          <div className="flex flex-col items-start justify-between gap-6 lg:flex-row lg:items-center">
            <div>
              <Badge tone="green" className="bg-brand-400/15 text-brand-200 ring-brand-400/20">
                Dành cho nhà bán
              </Badge>
              <h2 className="mt-3 text-2xl font-bold tracking-tight text-white">
                Quản lý listing, SKU và tồn kho trên một giao diện
              </h2>
              <p className="mt-2 max-w-2xl text-sm leading-6 text-slate-300">
                Đăng nhập bằng tài khoản seller hoặc admin để vận hành catalog,
                media, highlight, tồn kho và reservation.
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <Link href="/login" className={buttonClass("light", "lg")}>
                Đăng nhập nhà bán
              </Link>
              <Link href="/admin" className={buttonClass("primary", "lg")}>
                Vào quản trị
                <Icon name="arrowRight" size={16} />
              </Link>
            </div>
          </div>
        </section>
      </div>
    </div>
  );
}
