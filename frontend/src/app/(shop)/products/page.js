"use client";

import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { Suspense, useEffect, useMemo, useState } from "react";
import Icon from "@/components/icons";
import ProductCard from "@/components/shop/product-card";
import {
  Alert,
  Button,
  EmptyState,
  LoadingPanel,
  Pagination,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatMoney, formatNumber } from "@/lib/format";

const PAGE_SIZE = 12;

const SORT_OPTIONS = [
  { value: "newest", label: "Mới nhất" },
  { value: "relevance", label: "Liên quan" },
  { value: "price_asc", label: "Giá tăng dần" },
  { value: "price_desc", label: "Giá giảm dần" },
];

function ProductsContent() {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();

  const q = searchParams.get("q") || "";
  const categoryId = searchParams.get("category") || "";
  const brandId = searchParams.get("brand") || "";
  const sort = searchParams.get("sort") || "newest";
  const minPrice = searchParams.get("minPrice") || "";
  const maxPrice = searchParams.get("maxPrice") || "";
  const onSale = searchParams.get("onSale") === "1";

  const [page, setPage] = useState(0);
  const [searchText, setSearchText] = useState(q);
  const [priceDraft, setPriceDraft] = useState({ min: minPrice, max: maxPrice });

  useEffect(() => {
    setSearchText(q);
    setPage(0);
  }, [q, categoryId, brandId, sort, minPrice, maxPrice, onSale]);

  useEffect(() => {
    setPriceDraft({ min: minPrice, max: maxPrice });
  }, [minPrice, maxPrice]);

  const meta = useAsync(
    async () => {
      const [categories, brands] = await Promise.all([
        api.product.get("/categories?size=200&sort=displayOrder,asc"),
        api.product.get("/brands?size=200&sort=name,asc"),
      ]);
      return {
        categories: categories?.content || [],
        brands: brands?.content || [],
      };
    },
    [],
  );

  // Dynamic category availability for selected brand (and current text/price context).
  const categoryFacet = useAsync(
    async () => {
      const response = await api.product.get(
        qs("/listings/search", {
          q: q || undefined,
          brandId: brandId || undefined,
          minPrice: minPrice || undefined,
          maxPrice: maxPrice || undefined,
          onSale: onSale ? true : undefined,
          sort: "newest",
          page: 0,
          size: 1,
        }),
      );
      const buckets = response?.aggregations?.categories?.buckets || [];
      return new Set(buckets.map((bucket) => String(bucket.key)));
    },
    [q, brandId, minPrice, maxPrice, onSale],
  );

  const result = useAsync(
    async () => {
      const response = await api.product.get(
        qs("/listings/search", {
          q: q || undefined,
          brandId: brandId || undefined,
          categoryId: categoryId || undefined,
          minPrice: minPrice || undefined,
          maxPrice: maxPrice || undefined,
          onSale: onSale ? true : undefined,
          sort: sort || "newest",
          page,
          size: PAGE_SIZE,
        }),
      );

      const content = (response.items || []).map((listing) => {
        const minPrices = listing.priceMinByCurrency || {};
        const maxPrices = listing.priceMaxByCurrency || {};
        const price = minPrices.VND;
        const max = maxPrices.VND;
        const isDiscounted = price != null && max != null && Number(max) > Number(price);

        return {
          id: listing.productId,
          listingId: listing.listingId,
          brandId: listing.brandId,
          categoryId: listing.categoryId,
          name: listing.productName,
          slug: listing.productSlug,
          description: listing.description,
          specifications: (listing.skus || [])
            .flatMap((sku) => Object.entries(sku.attributes || {}))
            .filter(([, value]) => value !== null && value !== "")
            .slice(0, 3)
            .map(([label, value]) => ({ label, value })),
          approvalStatus: "APPROVED",
          listingTitle: listing.title,
          sellerName: listing.sellerName,
          priceMin: price,
          priceMax: max,
          isDiscounted,
          priceLabel: price == null ? "" : formatMoney(price, "VND"),
        };
      });

      return {
        content,
        number: response.page ?? page,
        size: response.size ?? PAGE_SIZE,
        totalElements: response.total ?? content.length,
        totalPages: Math.ceil((response.total ?? content.length) / PAGE_SIZE),
      };
    },
    [q, categoryId, brandId, minPrice, maxPrice, onSale, page, sort],
  );

  const categoryMap = useMemo(() => {
    const map = new Map();
    (meta.data?.categories || []).forEach((item) => map.set(item.id, item));
    return map;
  }, [meta.data]);

  const brandMap = useMemo(() => {
    const map = new Map();
    (meta.data?.brands || []).forEach((item) => map.set(item.id, item));
    return map;
  }, [meta.data]);

  const availableCategoryIds = categoryFacet.data;
  const visibleCategories = useMemo(() => {
    const categories = meta.data?.categories || [];
    if (!brandId || !availableCategoryIds) return categories;
    return categories.filter((category) => availableCategoryIds.has(String(category.id)));
  }, [meta.data?.categories, brandId, availableCategoryIds]);

  const updateParams = (updates) => {
    const params = new URLSearchParams(searchParams.toString());
    Object.entries(updates).forEach(([key, value]) => {
      if (value === null || value === undefined || value === "" || value === false) {
        params.delete(key);
      } else if (value === true) {
        params.set(key, "1");
      } else {
        params.set(key, String(value));
      }
    });
    params.delete("page");
    const next = params.toString();
    router.push(next ? `${pathname}?${next}` : pathname);
  };

  // If selected category is no longer available for selected brand, clear it.
  useEffect(() => {
    if (!brandId || !categoryId || !availableCategoryIds) return;
    if (!availableCategoryIds.has(String(categoryId))) {
      updateParams({ category: null });
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [brandId, categoryId, availableCategoryIds]);

  const submitSearch = (event) => {
    event.preventDefault();
    updateParams({ q: searchText.trim() });
    setPage(0);
  };

  const applyPriceFilter = () => {
    updateParams({
      minPrice: priceDraft.min.trim(),
      maxPrice: priceDraft.max.trim(),
    });
  };

  const clearFilters = () => {
    setSearchText("");
    setPriceDraft({ min: "", max: "" });
    router.push(pathname);
  };

  const hasFilter = Boolean(q || categoryId || brandId || minPrice || maxPrice || onSale || (sort && sort !== "newest"));

  const products = (result.data?.content || []).filter((item) => (onSale ? item.isDiscounted : true));
  const totalLabel =
    result.data?.totalElements === undefined
      ? "—"
      : formatNumber(result.data.totalElements);

  return (
    <div className="shop-container py-10">
      <div className="flex flex-col gap-6 lg:flex-row lg:items-end lg:justify-between">
        <div>
          <div className="text-xs font-bold uppercase tracking-[0.16em] text-brand-700">
            Catalog
          </div>
          <h1 className="mt-1 text-3xl font-bold tracking-tight text-slate-900">
            {q ? `Kết quả cho “${q}”` : "Tất cả sản phẩm"}
          </h1>
          <p className="mt-2 text-sm text-slate-500">
            {totalLabel} listing đang bán · kết quả từ OpenSearch
          </p>
        </div>
        <form onSubmit={submitSearch} className="flex w-full max-w-lg gap-2">
          <div className="relative flex-1">
            <Icon
              name="search"
              size={17}
              className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400"
            />
            <input
              value={searchText}
              onChange={(event) => setSearchText(event.target.value)}
              className="input pl-10"
              placeholder="Tìm theo tên hoặc mô tả…"
              aria-label="Tìm kiếm sản phẩm"
            />
          </div>
          <Button type="submit">Tìm</Button>
        </form>
      </div>

      <div className="mt-5 space-y-1.5">
        {/* Brand strip */}
        <div className="flex min-w-0 items-center gap-2.5">
          <div className="w-[4.5rem] shrink-0 text-[11px] font-semibold text-slate-500">Thương hiệu</div>
          <div className="flex min-w-0 flex-1 gap-1 overflow-x-auto py-0.5">
            <button
              type="button"
              onClick={() => updateParams({ brand: null, category: null })}
              className={`shrink-0 whitespace-nowrap rounded-full px-2.5 py-1 text-xs font-medium transition ${
                !brandId ? "bg-brand-700 text-white" : "text-slate-600 hover:bg-slate-100"
              }`}
            >
              Tất cả
            </button>
            {(meta.data?.brands || []).map((brand) => {
              const active = brandId === brand.id;
              return (
                <button
                  key={brand.id}
                  type="button"
                  onClick={() => updateParams({ brand: active ? null : brand.id, category: null })}
                  className={`shrink-0 whitespace-nowrap rounded-full px-2.5 py-1 text-xs font-medium transition ${
                    active ? "bg-brand-700 text-white" : "text-slate-600 hover:bg-slate-100"
                  }`}
                >
                  {brand.name}
                </button>
              );
            })}
          </div>
        </div>

        {/* Category strip */}
        <div className="flex min-w-0 items-center gap-2.5">
          <div className="w-[4.5rem] shrink-0 text-[11px] font-semibold text-slate-500">Danh mục</div>
          <div className="flex min-w-0 flex-1 gap-1 overflow-x-auto py-0.5">
            <button
              type="button"
              onClick={() => updateParams({ category: null })}
              className={`shrink-0 whitespace-nowrap rounded-full px-2.5 py-1 text-xs font-medium transition ${
                !categoryId ? "bg-slate-800 text-white" : "text-slate-600 hover:bg-slate-100"
              }`}
            >
              Tất cả danh mục
            </button>
            {visibleCategories.map((category) => {
              const active = categoryId === category.id;
              return (
                <button
                  key={category.id}
                  type="button"
                  onClick={() => updateParams({ category: active ? null : category.id })}
                  className={`shrink-0 whitespace-nowrap rounded-full px-2.5 py-1 text-xs font-medium transition ${
                    active ? "bg-slate-800 text-white" : "text-slate-600 hover:bg-slate-100"
                  }`}
                >
                  {category.name}
                </button>
              );
            })}
            {brandId && visibleCategories.length === 0 && (
              <span className="shrink-0 px-1 py-1 text-xs text-slate-400">Không có danh mục phù hợp.</span>
            )}
          </div>
        </div>

        {/* Extra filters */}
        <div className="mt-2 flex flex-col gap-2 border-t border-slate-200 pt-2 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex flex-wrap items-center gap-1">
              <span className="mr-1 text-[11px] font-semibold text-slate-500">Lọc</span>
              {SORT_OPTIONS.map((option) => {
                const active = (sort || "newest") === option.value;
                return (
                  <button
                    key={option.value}
                    type="button"
                    onClick={() => updateParams({ sort: option.value })}
                    className={`rounded-full px-2.5 py-1 text-xs font-medium transition ${
                      active ? "bg-brand-50 text-brand-700" : "text-slate-600 hover:bg-slate-100"
                    }`}
                  >
                    {option.label}
                  </button>
                );
              })}
              <button
                type="button"
                onClick={() => updateParams({ onSale: !onSale })}
                className={`rounded-full px-2.5 py-1 text-xs font-medium transition ${
                  onSale ? "bg-rose-50 text-rose-700" : "text-slate-600 hover:bg-slate-100"
                }`}
              >
                <span className="inline-flex items-center gap-1.5">
                  <Icon name="tag" size={14} />
                  Đang giảm giá
                </span>
              </button>
            </div>
          </div>

          <div className="flex items-center gap-1.5">
            <span className="shrink-0 text-[11px] font-semibold text-slate-500">Giá</span>
            <div className="flex items-center gap-1.5">
              <input
                type="number"
                min="0"
                inputMode="numeric"
                value={priceDraft.min}
                onChange={(event) => setPriceDraft((prev) => ({ ...prev, min: event.target.value }))}
                className="input h-8 w-28 px-2.5 py-1 text-xs"
                placeholder="Từ"
                aria-label="Giá tối thiểu"
              />
              <span className="text-slate-400">—</span>
              <input
                type="number"
                min="0"
                inputMode="numeric"
                value={priceDraft.max}
                onChange={(event) => setPriceDraft((prev) => ({ ...prev, max: event.target.value }))}
                className="input h-8 w-28 px-2.5 py-1 text-xs"
                placeholder="Đến"
                aria-label="Giá tối đa"
              />
            </div>
          </div>

          <div className="flex items-center gap-2">
            <Button type="button" variant="secondary" size="sm" onClick={applyPriceFilter}>Áp dụng</Button>
            {hasFilter && <button type="button" onClick={clearFilters} className="whitespace-nowrap text-xs font-medium text-slate-500 hover:text-rose-600">Xoá lọc</button>}
          </div>
        </div>
      </div>

      {result.error && (
        <Alert tone="danger" title="Không tải được sản phẩm" className="mt-5">
          {result.error.message}
        </Alert>
      )}

      <div className="mt-8">
        {result.loading ? (
          <LoadingPanel label="Đang tải sản phẩm…" rows={5} />
        ) : products.length ? (
          <>
            <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
              {products.map((product, index) => (
                <ProductCard
                  key={product.listingId || product.id}
                  product={product}
                  index={index}
                  brand={brandMap.get(product.brandId)}
                  category={categoryMap.get(product.categoryId)}
                  title={product.listingTitle || product.name}
                  priceLabel={product.priceLabel || undefined}
                  specifications={product.specifications}
                  footer={
                    <div className="min-w-0">
                      {product.priceLabel ? (
                        <div className="flex items-center gap-2">
                          <span className="text-sm font-bold text-brand-700">{product.priceLabel}</span>
                          {product.isDiscounted && product.priceMax != null && (
                            <span className="text-[11px] text-slate-400 line-through">{formatMoney(product.priceMax, "VND")}</span>
                          )}
                        </div>
                      ) : (
                        <span className="text-xs font-medium text-slate-500">Xem ưu đãi từ nhà bán</span>
                      )}
                      {product.sellerName && (
                        <div className="mt-0.5 truncate text-[11px] text-slate-500">{product.sellerName}</div>
                      )}
                    </div>
                  }
                />
              ))}
            </div>
            {(result.data?.totalPages || 0) > 1 && (
              <Pagination
                page={result.data?.number || 0}
                totalPages={result.data?.totalPages || 0}
                onPageChange={(next) => {
                  setPage(next);
                  window.scrollTo({ top: 0, behavior: "smooth" });
                }}
                className="mt-8"
              />
            )}
          </>
        ) : (
          <EmptyState
            icon="search"
            title="Không tìm thấy sản phẩm"
            description={
              hasFilter
                ? "Thử từ khoá khác hoặc bỏ bớt bộ lọc đang áp dụng."
                : "Chưa có listing đã duyệt với SKU đang bán."
            }
          />
        )}
      </div>

      <div className="mt-14 rounded-2xl border border-slate-200 bg-white p-6">
        <h2 className="text-sm font-bold text-slate-900">Mẹo tìm nhanh</h2>
        <p className="mt-1 max-w-2xl text-sm leading-6 text-slate-500">
          Chọn thương hiệu trước để thu hẹp danh mục phù hợp. Bộ lọc giá áp dụng theo VND và dùng dữ liệu tìm kiếm hiện có.
          {onSale ? " “Đang giảm giá” hiện lọc các listing có nhiều mức giá SKU (chênh lệch giá)." : ""}
        </p>
      </div>
    </div>
  );
}

function ProductsFallback() {
  return (
    <div className="shop-container py-10">
      <LoadingPanel label="Đang tải trang sản phẩm…" rows={4} />
    </div>
  );
}

export default function ProductsPage() {
  return (
    <Suspense fallback={<ProductsFallback />}>
      <ProductsContent />
    </Suspense>
  );
}
