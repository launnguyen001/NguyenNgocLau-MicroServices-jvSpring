"use client";

import Link from "next/link";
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
  Select,
  buttonClass,
  cn,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatNumber } from "@/lib/format";

const PAGE_SIZE = 12;

function ProductsContent() {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const q = searchParams.get("q") || "";
  const categoryId = searchParams.get("category") || "";
  const brandId = searchParams.get("brand") || "";
  const sort = searchParams.get("sort") || "new";

  const [page, setPage] = useState(0);
  const [searchText, setSearchText] = useState(q);
  const [fallbackNotice, setFallbackNotice] = useState(false);

  useEffect(() => {
    setSearchText(q);
    setPage(0);
  }, [q, categoryId, brandId, sort]);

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

  const result = useAsync(
    async () => {
      setFallbackNotice(false);
      const hasFilter = Boolean(categoryId || brandId);
      if (q && !hasFilter) {
        try {
          const searched = await api.product.get(
            qs("/products/search", { q, page, size: PAGE_SIZE }),
          );
          return { ...searched, mode: "search" };
        } catch (error) {
          if (error?.status !== 503 && error?.status !== 0) throw error;
          const list = await api.product.get("/products?size=100&sort=createdAt,desc");
          const needle = q.toLowerCase();
          const content = (list.content || []).filter((product) =>
            `${product.name} ${product.slug} ${product.description || ""}`
              .toLowerCase()
              .includes(needle),
          );
          setFallbackNotice(true);
          return {
            content,
            totalElements: content.length,
            totalPages: 1,
            number: 0,
            mode: "fallback",
          };
        }
      }

      if (hasFilter || !q) {
        const list = await api.product.get(
          qs("/products", {
            page: hasFilter ? 0 : page,
            size: hasFilter ? 100 : PAGE_SIZE,
            sort: "createdAt,desc",
          }),
        );
        let content = list.content || [];
        if (categoryId) content = content.filter((item) => item.categoryId === categoryId);
        if (brandId) content = content.filter((item) => item.brandId === brandId);
        if (q) {
          const needle = q.toLowerCase();
          content = content.filter((product) =>
            `${product.name} ${product.slug} ${product.description || ""}`
              .toLowerCase()
              .includes(needle),
          );
        }
        return {
          ...list,
          content,
          totalElements: content.length,
          totalPages: hasFilter ? 1 : list.totalPages,
          mode: "list",
        };
      }

      return { content: [], totalElements: 0, totalPages: 0, number: 0 };
    },
    [q, categoryId, brandId, page, sort],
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

  const updateParams = (updates) => {
    const params = new URLSearchParams(searchParams.toString());
    Object.entries(updates).forEach(([key, value]) => {
      if (!value) params.delete(key);
      else params.set(key, value);
    });
    const next = params.toString();
    router.push(next ? `${pathname}?${next}` : pathname);
  };

  const submitSearch = (event) => {
    event.preventDefault();
    updateParams({ q: searchText.trim(), page: null });
    setPage(0);
  };

  const hasFilter = Boolean(categoryId || brandId);
  const products = result.data?.content || [];
  const totalLabel =
    result.data?.totalElements === undefined
      ? "—"
      : formatNumber(result.data.totalElements);
  const activeCategory = categoryMap.get(categoryId);
  const activeBrand = brandMap.get(brandId);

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
            {totalLabel} sản phẩm · dữ liệu trực tiếp từ Product Service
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

      <div className="mt-7 flex flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm lg:flex-row lg:items-center lg:justify-between">
        <div className="flex flex-wrap items-center gap-2">
          <span className="mr-1 text-xs font-semibold uppercase tracking-wide text-slate-400">
            Lọc
          </span>
          <Select
            value={categoryId}
            onChange={(event) => updateParams({ category: event.target.value })}
            className="h-10 w-auto min-w-44 py-2"
            aria-label="Lọc theo danh mục"
          >
            <option value="">Tất cả danh mục</option>
            {(meta.data?.categories || []).map((category) => (
              <option key={category.id} value={category.id}>
                {category.name}
              </option>
            ))}
          </Select>
          <Select
            value={brandId}
            onChange={(event) => updateParams({ brand: event.target.value })}
            className="h-10 w-auto min-w-44 py-2"
            aria-label="Lọc theo thương hiệu"
          >
            <option value="">Tất cả thương hiệu</option>
            {(meta.data?.brands || []).map((brand) => (
              <option key={brand.id} value={brand.id}>
                {brand.name}
              </option>
            ))}
          </Select>
          {(activeCategory || activeBrand || q) && (
            <button
              type="button"
              onClick={() => {
                setSearchText("");
                router.push(pathname);
              }}
              className="text-xs font-semibold text-rose-600 hover:text-rose-700"
            >
              Xoá bộ lọc
            </button>
          )}
        </div>
        <div className="text-xs text-slate-500">
          Sắp xếp:{" "}
          <span className="font-semibold text-slate-700">
            {sort === "new" ? "Mới nhất" : "Mặc định"}
          </span>
        </div>
      </div>

      {(activeCategory || activeBrand) && (
        <div className="mt-4 flex flex-wrap gap-2">
          {activeCategory && (
            <span className="inline-flex items-center gap-1.5 rounded-full bg-brand-50 px-3 py-1.5 text-xs font-semibold text-brand-800 ring-1 ring-brand-600/15">
              Danh mục: {activeCategory.name}
              <button
                type="button"
                onClick={() => updateParams({ category: null })}
                aria-label="Bỏ lọc danh mục"
              >
                <Icon name="close" size={13} />
              </button>
            </span>
          )}
          {activeBrand && (
            <span className="inline-flex items-center gap-1.5 rounded-full bg-sky-50 px-3 py-1.5 text-xs font-semibold text-sky-800 ring-1 ring-sky-600/15">
              Thương hiệu: {activeBrand.name}
              <button
                type="button"
                onClick={() => updateParams({ brand: null })}
                aria-label="Bỏ lọc thương hiệu"
              >
                <Icon name="close" size={13} />
              </button>
            </span>
          )}
        </div>
      )}

      {fallbackNotice && (
        <Alert tone="warning" className="mt-5">
          OpenSearch chưa sẵn sàng nên kết quả được lọc tạm trên danh sách sản
          phẩm.
        </Alert>
      )}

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
                  key={product.id}
                  product={product}
                  index={index}
                  brand={brandMap.get(product.brandId)}
                  category={categoryMap.get(product.categoryId)}
                />
              ))}
            </div>
            {!hasFilter && (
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
              q || hasFilter
                ? "Thử từ khoá khác hoặc bỏ bớt bộ lọc đang áp dụng."
                : "Catalog chưa có sản phẩm. Hãy tạo sản phẩm trong trang quản trị."
            }
            action={
              <Link href="/admin/products" className={buttonClass("secondary", "sm")}>
                Quản lý sản phẩm
              </Link>
            }
          />
        )}
      </div>

      <div className={cn("mt-14 rounded-2xl border border-slate-200 bg-white p-6", products.length === 0 && "hidden")}>
        <h2 className="text-sm font-bold text-slate-900">Bạn chưa tìm thấy?</h2>
        <p className="mt-1 max-w-2xl text-sm leading-6 text-slate-500">
          Bộ lọc danh mục và thương hiệu được áp dụng trên dữ liệu catalog hiện
          có. Với từ khoá tìm kiếm, hệ thống ưu tiên OpenSearch và tự động quay
          về danh sách PostgreSQL khi search index chưa sẵn sàng.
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
