"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useMemo, useState } from "react";
import Icon from "@/components/icons";
import ProductCard from "@/components/shop/product-card";
import {
  Alert,
  Avatar,
  Badge,
  Button,
  Card,
  EmptyState,
  LoadingPanel,
  Pagination,
  Select,
  StatusBadge,
  buttonClass,
  cn,
} from "@/components/ui";
import { api } from "@/lib/api";
import {
  formatDate,
  formatNumber,
  isUuid,
  shortId,
} from "@/lib/format";
import {
  fetchAllPages,
  formatPriceRange,
  getSkuPriceStats,
  isApprovedOrActiveListing,
  mapLimit,
  sellerDisplayName,
} from "@/lib/marketplace";
import { useAsync } from "@/lib/hooks";

const PAGE_SIZE = 12;

export default function SellerStorefrontPage() {
  const params = useParams();
  const idParam = params?.id ? decodeURIComponent(String(params.id)) : "";
  const [statusTab, setStatusTab] = useState("ALL");
  const [search, setSearch] = useState("");
  const [categoryId, setCategoryId] = useState("");
  const [brandId, setBrandId] = useState("");
  const [sort, setSort] = useState("newest");
  const [minPrice, setMinPrice] = useState("");
  const [maxPrice, setMaxPrice] = useState("");
  const [priceDraft, setPriceDraft] = useState({ min: "", max: "" });
  const [onSale, setOnSale] = useState(false);
  const [page, setPage] = useState(0);
  const [copied, setCopied] = useState(false);

  const paramIsUuid = isUuid(idParam);

  const sellerLookup = useAsync(
    async () => {
      if (!idParam) return { seller: null };
      let seller = null;
      if (paramIsUuid) {
        seller = await api.user.get(`/sellers/${idParam}`, { auth: false });
      } else {
        const allSellers = await fetchAllPages(api.user, "/sellers", {
          size: 200,
          sort: "displayName,asc",
          requestOptions: { auth: false },
        });
        seller =
          allSellers.find(
            (item) => item.slug?.toLowerCase() === idParam.toLowerCase(),
          ) || null;
        if (!seller) {
          throw new Error(`Không tìm thấy nhà bán với slug “${idParam}”.`);
        }
      }
      return { seller };
    },
    [idParam, paramIsUuid],
    Boolean(idParam),
  );

  const resolvedSellerId =
    sellerLookup.data?.seller?.id || (paramIsUuid ? idParam : null);

  const catalog = useAsync(
    async () => {
      if (!resolvedSellerId) {
        return {
          items: [],
          categories: [],
          brands: [],
        };
      }

      const [allListings, allProducts, categoriesPage, brandsPage] =
        await Promise.all([
          fetchAllPages(api.product, "/listings", {
            size: 100,
            sort: "createdAt,desc",
          }),
          fetchAllPages(api.product, "/products", {
            size: 100,
            sort: "createdAt,desc",
          }),
          api.product.get("/categories?size=200&sort=displayOrder,asc"),
          api.product.get("/brands?size=200&sort=name,asc"),
        ]);

      const sellerListings = allListings.filter(
        (listing) => listing.sellerId === resolvedSellerId,
      );

      const productMap = new Map(
        allProducts.map((product) => [product.id, product]),
      );

      const missingProductIds = Array.from(
        new Set(
          sellerListings
            .map((listing) => listing.productId)
            .filter((productId) => productId && !productMap.has(productId)),
        ),
      );

      if (missingProductIds.length > 0) {
        const fetched = await mapLimit(missingProductIds, 6, (productId) =>
          api.product.get(`/products/${productId}`),
        );
        fetched.forEach((product) => {
          if (product?.id) productMap.set(product.id, product);
        });
      }

      const enriched = await mapLimit(sellerListings, 8, async (listing) => {
        const [mediaRes, skusRes] = await Promise.allSettled([
          api.product.get(`/listings/${listing.id}/media`),
          api.product.get(`/listings/${listing.id}/skus`),
        ]);
        const media =
          mediaRes.status === "fulfilled" && Array.isArray(mediaRes.value)
            ? mediaRes.value
            : [];
        const skus =
          skusRes.status === "fulfilled" && Array.isArray(skusRes.value)
            ? skusRes.value
            : [];
        const product = productMap.get(listing.productId) || null;
        if (!product) return null;

        const primaryMedia =
          media.find((item) => item.primary && item.mediaType !== "VIDEO") ||
          media.find((item) => item.mediaType !== "VIDEO") ||
          null;
        const priceStats = getSkuPriceStats(skus);

        return {
          listing,
          product,
          media,
          skus,
          primaryImage:
            primaryMedia?.thumbnailUrl || primaryMedia?.mediaUrl || "",
          priceLabel: formatPriceRange(skus),
          minPrice: priceStats?.min ?? null,
          maxPrice: priceStats?.max ?? null,
          isApproved: isApprovedOrActiveListing(listing.listingStatus),
        };
      });

      return {
        items: enriched.filter(Boolean),
        categories: categoriesPage?.content || [],
        brands: brandsPage?.content || [],
      };
    },
    [resolvedSellerId],
    Boolean(resolvedSellerId),
  );

  useEffect(() => {
    setPage(0);
  }, [statusTab, search, categoryId, brandId, sort, minPrice, maxPrice, onSale, resolvedSellerId]);

  useEffect(() => {
    setPriceDraft({ min: minPrice, max: maxPrice });
  }, [minPrice, maxPrice]);

  const categoryMap = useMemo(() => {
    const map = new Map();
    (catalog.data?.categories || []).forEach((item) => map.set(item.id, item));
    return map;
  }, [catalog.data]);

  const brandMap = useMemo(() => {
    const map = new Map();
    (catalog.data?.brands || []).forEach((item) => map.set(item.id, item));
    return map;
  }, [catalog.data]);

  const items = useMemo(() => catalog.data?.items || [], [catalog.data]);

  const sellerCategories = useMemo(() => {
    const ids = new Set(
      items
        .filter((item) => !brandId || item.product.brandId === brandId)
        .filter((item) => !search.trim() || `${item.product.name} ${item.listing.title || ""} ${item.listing.description || ""} ${item.skus.map((sku) => sku.sellerSku).join(" ")}`.toLowerCase().includes(search.trim().toLowerCase()))
        .filter((item) => !minPrice || (item.maxPrice != null && item.maxPrice >= Number(minPrice)))
        .filter((item) => !maxPrice || (item.minPrice != null && item.minPrice <= Number(maxPrice)))
        .filter((item) => !onSale || (item.minPrice != null && item.maxPrice != null && item.maxPrice > item.minPrice))
        .map((item) => item.product.categoryId)
        .filter(Boolean),
    );
    return (catalog.data?.categories || []).filter((item) => ids.has(item.id));
  }, [items, catalog.data, brandId, search, minPrice, maxPrice, onSale]);

  const sellerBrands = useMemo(() => {
    const ids = new Set(
      items.map((item) => item.product.brandId).filter(Boolean),
    );
    return (catalog.data?.brands || []).filter((item) => ids.has(item.id));
  }, [items, catalog.data]);

  const counts = useMemo(() => {
    const selling = items.filter((item) => item.isApproved).length;
    return {
      all: items.length,
      selling,
      other: items.length - selling,
      skus: items.reduce((sum, item) => sum + item.skus.length, 0),
    };
  }, [items]);

  const filteredItems = useMemo(() => {
    const needle = search.trim().toLowerCase();
    const list = items.filter((item) => {
      if (statusTab === "SELLING" && !item.isApproved) return false;
      if (statusTab === "OTHER" && item.isApproved) return false;
      if (categoryId && item.product.categoryId !== categoryId) return false;
      if (brandId && item.product.brandId !== brandId) return false;
      if (minPrice && (item.maxPrice == null || item.maxPrice < Number(minPrice))) return false;
      if (maxPrice && (item.minPrice == null || item.minPrice > Number(maxPrice))) return false;
      if (onSale && !(item.minPrice != null && item.maxPrice != null && item.maxPrice > item.minPrice)) return false;
      if (needle) {
        const skuText = item.skus.map((sku) => sku.sellerSku).join(" ");
        const haystack = `${item.product.name} ${item.listing.title || ""} ${
          item.listing.description || ""
        } ${item.product.description || ""} ${skuText}`.toLowerCase();
        if (!haystack.includes(needle)) return false;
      }
      return true;
    });

    const sorted = [...list];
    sorted.sort((a, b) => {
      if (sort === "price_asc") {
        const pa = a.minPrice ?? Number.POSITIVE_INFINITY;
        const pb = b.minPrice ?? Number.POSITIVE_INFINITY;
        if (pa !== pb) return pa - pb;
      } else if (sort === "price_desc") {
        const pa = a.maxPrice ?? -1;
        const pb = b.maxPrice ?? -1;
        if (pa !== pb) return pb - pa;
      } else if (sort === "name_asc") {
        return a.product.name.localeCompare(b.product.name, "vi");
      }
      return (
        new Date(b.listing.updatedAt || b.listing.createdAt).getTime() -
        new Date(a.listing.updatedAt || a.listing.createdAt).getTime()
      );
    });
    return sorted;
  }, [items, statusTab, categoryId, brandId, search, sort]);

  const totalPages = Math.max(1, Math.ceil(filteredItems.length / PAGE_SIZE));
  const currentPage = Math.min(page, totalPages - 1);
  const pagedItems = filteredItems.slice(
    currentPage * PAGE_SIZE,
    (currentPage + 1) * PAGE_SIZE,
  );

  const seller = sellerLookup.data?.seller || null;
  const displayName = sellerDisplayName(seller, resolvedSellerId);

  const handleCopyUrl = async () => {
    try {
      await navigator.clipboard.writeText(window.location.href);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      // Ignore clipboard failures.
    }
  };

  if (sellerLookup.loading && !seller) {
    return (
      <div className="shop-container py-10">
        <LoadingPanel label="Đang tải tường nhà bán…" rows={5} />
      </div>
    );
  }

  if (sellerLookup.error && !items.length && !catalog.loading) {
    return (
      <div className="shop-container py-10">
        <Alert tone="danger" title="Không tìm thấy nhà bán">
          {sellerLookup.error.message}
        </Alert>
        <div className="mt-4 flex gap-2">
          <Link href="/sellers" className={buttonClass("secondary", "md")}>
            <Icon name="arrowLeft" size={16} />
            Danh sách nhà bán
          </Link>
          <Link href="/products" className={buttonClass("ghost", "md")}>
            Xem sản phẩm
          </Link>
        </div>
      </div>
    );
  }

  const hasActiveFilter = Boolean(
    search.trim() || categoryId || brandId || minPrice || maxPrice || onSale || statusTab !== "ALL",
  );

  const clearFilters = () => {
    setStatusTab("ALL");
    setSearch("");
    setCategoryId("");
    setBrandId("");
    setMinPrice("");
    setMaxPrice("");
    setPriceDraft({ min: "", max: "" });
    setOnSale(false);
    setSort("newest");
  };

  const applyPriceFilter = () => {
    const min = priceDraft.min.trim();
    const max = priceDraft.max.trim();
    if (min && max && Number(min) > Number(max)) return;
    setMinPrice(min);
    setMaxPrice(max);
  };

  return (
    <div className="shop-container py-8 lg:py-10">
      <nav className="flex flex-wrap items-center gap-1.5 text-xs text-slate-500">
        <Link href="/" className="hover:text-brand-700">
          Trang chủ
        </Link>
        <Icon name="chevronRight" size={12} />
        <Link href="/sellers" className="hover:text-brand-700">
          Nhà bán
        </Link>
        <Icon name="chevronRight" size={12} />
        <span className="truncate font-medium text-slate-700">
          {displayName}
        </span>
      </nav>

      <Card className="mt-5 overflow-hidden">
        <div className="gradient-mesh relative h-32 sm:h-40">
          <div className="absolute inset-0 opacity-[0.14] [background-image:linear-gradient(white_1px,transparent_1px),linear-gradient(90deg,white_1px,transparent_1px)] [background-size:36px_36px]" />
          <div className="relative flex h-full items-start justify-end p-4 sm:p-6">
            <Button
              variant="light"
              size="sm"
              onClick={handleCopyUrl}
              className="backdrop-blur"
            >
              <Icon name={copied ? "check" : "link"} size={14} />
              {copied ? "Đã sao chép link" : "Chia sẻ gian hàng"}
            </Button>
          </div>
        </div>

        <div className="px-5 pb-6 sm:px-8">
          <div className="-mt-11 flex flex-col gap-5 lg:flex-row lg:items-end lg:justify-between">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-end">
              <Avatar
                name={displayName}
                size={84}
                className="rounded-2xl text-2xl shadow-lg ring-4 ring-white"
              />
              <div className="pt-1">
                <div className="flex flex-wrap items-center gap-2">
                  <h1 className="text-2xl font-extrabold tracking-tight text-slate-900 sm:text-3xl">
                    {displayName}
                  </h1>
                  {seller?.verificationStatus === "VERIFIED" ? (
                    <Badge tone="green">
                      <Icon name="shield" size={12} />
                      Đã xác minh
                    </Badge>
                  ) : (
                    seller?.verificationStatus && (
                      <StatusBadge status={seller.verificationStatus} />
                    )
                  )}
                  {seller?.accountStatus && (
                    <StatusBadge status={seller.accountStatus} />
                  )}
                </div>

                <div className="mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-500">
                  {seller?.slug ? (
                    <span className="font-medium text-slate-700">
                      @{seller.slug}
                    </span>
                  ) : (
                    <span>Mã gian hàng #{shortId(resolvedSellerId, 8)}</span>
                  )}
                  {seller?.createdAt && (
                    <span className="inline-flex items-center gap-1">
                      <Icon
                        name="calendar"
                        size={13}
                        className="text-slate-400"
                      />
                      Tham gia {formatDate(seller.createdAt)}
                    </span>
                  )}
                </div>
              </div>
            </div>

            <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-4 lg:shrink-0">
              {[
                { label: "Sản phẩm", value: formatNumber(counts.all) },
                { label: "Đang mở bán", value: formatNumber(counts.selling) },
                {
                  label: "Danh mục",
                  value: formatNumber(sellerCategories.length),
                },
                { label: "Phiên bản SKU", value: formatNumber(counts.skus) },
              ].map((stat) => (
                <div
                  key={stat.label}
                  className="rounded-xl border border-slate-200 bg-slate-50/80 px-3.5 py-2.5 text-center"
                >
                  <div className="text-lg font-extrabold text-slate-900">
                    {catalog.loading ? "—" : stat.value}
                  </div>
                  <div className="text-[11px] font-medium text-slate-500">
                    {stat.label}
                  </div>
                </div>
              ))}
            </div>
          </div>

          {seller && seller.accountStatus !== "ACTIVE" && (
            <Alert tone="warning" className="mt-5">
              Gian hàng này hiện đang ở trạng thái{" "}
              <strong>{seller.accountStatus}</strong>. Một số sản phẩm có thể
              tạm ngừng giao dịch.
            </Alert>
          )}
        </div>
      </Card>

      <section className="mt-8">
        <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
          <div>
            <h2 className="text-xl font-bold tracking-tight text-slate-900">
              Sản phẩm đang bán
            </h2>
            <p className="mt-0.5 text-sm text-slate-500">
              Danh sách các sản phẩm và mức giá do {displayName} phân phối.
            </p>
          </div>

          <div className="flex flex-wrap gap-1.5 rounded-xl border border-slate-200 bg-white p-1 shadow-sm">
            {[
              { id: "ALL", label: `Tất cả (${counts.all})` },
              { id: "SELLING", label: `Đã duyệt (${counts.selling})` },
              { id: "OTHER", label: `Chờ duyệt / Nháp (${counts.other})` },
            ].map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setStatusTab(tab.id)}
                className={cn(
                  "rounded-lg px-3 py-1.5 text-xs font-semibold transition",
                  statusTab === tab.id
                    ? "bg-slate-900 text-white"
                    : "text-slate-600 hover:bg-slate-100 hover:text-slate-900",
                )}
              >
                {tab.label}
              </button>
            ))}
          </div>
        </div>

        <div className="mt-4 rounded-2xl border border-slate-200 bg-white p-3 shadow-sm sm:p-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <div className="text-sm font-bold text-slate-900">Bộ lọc sản phẩm</div>
              <p className="mt-0.5 text-xs text-slate-500">Chọn thương hiệu trước để thu hẹp danh mục; giá được tính theo khoảng giá SKU của gian hàng.</p>
            </div>
            {hasActiveFilter && (
              <button type="button" onClick={clearFilters} className="text-xs font-semibold text-rose-600 hover:text-rose-700">
                Xoá tất cả bộ lọc
              </button>
            )}
          </div>

          <div className="mt-3">
            <div className="mb-1.5 text-[11px] font-semibold uppercase tracking-wide text-slate-500">1. Thương hiệu</div>
            <div className="flex gap-1.5 overflow-x-auto pb-1">
              <button type="button" onClick={() => { setBrandId(""); setCategoryId(""); }} className={cn("shrink-0 whitespace-nowrap rounded-full border px-2.5 py-1 text-xs font-medium transition", !brandId ? "border-brand-600 bg-brand-600 text-white" : "border-slate-200 bg-white text-slate-600 hover:border-brand-200 hover:bg-brand-50")}>Tất cả</button>
              {sellerBrands.map((brand) => {
                const active = brandId === brand.id;
                return <button key={brand.id} type="button" onClick={() => { setBrandId(active ? "" : brand.id); setCategoryId(""); }} className={cn("shrink-0 whitespace-nowrap rounded-full border px-2.5 py-1 text-xs font-medium transition", active ? "border-brand-600 bg-brand-600 text-white" : "border-slate-200 bg-white text-slate-600 hover:border-brand-200 hover:bg-brand-50")}>{brand.name}</button>;
              })}
            </div>
          </div>

          <div className="mt-2 border-t border-slate-100 pt-2.5">
            <div className="mb-1.5 flex items-center gap-2">
              <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">2. Danh mục</div>
              {brandId && <span className="text-[11px] text-slate-400">(theo thương hiệu đã chọn)</span>}
            </div>
            <div className="flex gap-1.5 overflow-x-auto pb-1">
              <button type="button" onClick={() => setCategoryId("")} className={cn("shrink-0 whitespace-nowrap rounded-full border px-2.5 py-1 text-xs font-medium transition", !categoryId ? "border-slate-900 bg-slate-900 text-white" : "border-slate-200 bg-white text-slate-600 hover:border-slate-300 hover:bg-slate-50")}>Tất cả danh mục</button>
              {sellerCategories.map((category) => {
                const active = categoryId === category.id;
                return <button key={category.id} type="button" onClick={() => setCategoryId(active ? "" : category.id)} className={cn("shrink-0 whitespace-nowrap rounded-full border px-2.5 py-1 text-xs font-medium transition", active ? "border-slate-900 bg-slate-900 text-white" : "border-slate-200 bg-white text-slate-600 hover:border-slate-300 hover:bg-slate-50")}>{category.name}</button>;
              })}
              {brandId && sellerCategories.length === 0 && <span className="px-1 py-1.5 text-sm text-slate-400">Không có danh mục phù hợp.</span>}
            </div>
          </div>

          <div className="mt-4 grid gap-3 border-t border-slate-100 pt-4 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)_auto] lg:items-end">
            <div>
              <div className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Sắp xếp</div>
              <div className="flex flex-wrap gap-2">
                {[
                  { value: "newest", label: "Mới cập nhật" },
                  { value: "price_asc", label: "Giá thấp đến cao" },
                  { value: "price_desc", label: "Giá cao đến thấp" },
                  { value: "name_asc", label: "Tên A → Z" },
                ].map((option) => <button key={option.value} type="button" onClick={() => setSort(option.value)} className={cn("rounded-lg border px-3 py-2 text-sm font-medium transition", sort === option.value ? "border-brand-600 bg-brand-50 text-brand-700" : "border-slate-200 bg-white text-slate-600 hover:bg-slate-50")}>{option.label}</button>)}
                <button type="button" onClick={() => setOnSale((value) => !value)} className={cn("rounded-lg border px-3 py-2 text-sm font-medium transition", onSale ? "border-rose-500 bg-rose-50 text-rose-700" : "border-slate-200 bg-white text-slate-600 hover:bg-slate-50")}>
                  <span className="inline-flex items-center gap-1.5"><Icon name="tag" size={14} />Đang giảm giá</span>
                </button>
              </div>
            </div>

            <div>
              <div className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Khoảng giá (VND)</div>
              <div className="flex items-center gap-2">
                <input type="number" min="0" inputMode="numeric" value={priceDraft.min} onChange={(event) => setPriceDraft((prev) => ({ ...prev, min: event.target.value }))} className="input" placeholder="Từ" aria-label="Giá tối thiểu" />
                <span className="text-slate-400">—</span>
                <input type="number" min="0" inputMode="numeric" value={priceDraft.max} onChange={(event) => setPriceDraft((prev) => ({ ...prev, max: event.target.value }))} className="input" placeholder="Đến" aria-label="Giá tối đa" />
              </div>
              {priceDraft.min && priceDraft.max && Number(priceDraft.min) > Number(priceDraft.max) && <p className="mt-1 text-xs text-rose-600">Giá tối thiểu không được lớn hơn giá tối đa.</p>}
            </div>

            <div className="flex gap-2">
              <Button type="button" variant="secondary" onClick={applyPriceFilter} disabled={Boolean(priceDraft.min && priceDraft.max && Number(priceDraft.min) > Number(priceDraft.max))}>Áp dụng giá</Button>
            </div>
          </div>
        </div>

        {(brandId || categoryId || minPrice || maxPrice || onSale) && (
          <div className="mt-4 flex flex-wrap gap-2">
            {brandId && <span className="inline-flex items-center gap-1.5 rounded-full bg-brand-50 px-3 py-1.5 text-xs font-semibold text-brand-800 ring-1 ring-brand-600/15">Thương hiệu: {brandMap.get(brandId)?.name || "Đã chọn"}<button type="button" onClick={() => { setBrandId(""); setCategoryId(""); }} aria-label="Bỏ lọc thương hiệu"><Icon name="close" size={13} /></button></span>}
            {categoryId && <span className="inline-flex items-center gap-1.5 rounded-full bg-slate-100 px-3 py-1.5 text-xs font-semibold text-slate-800 ring-1 ring-slate-300">Danh mục: {categoryMap.get(categoryId)?.name || "Đã chọn"}<button type="button" onClick={() => setCategoryId("")} aria-label="Bỏ lọc danh mục"><Icon name="close" size={13} /></button></span>}
            {(minPrice || maxPrice) && <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-50 px-3 py-1.5 text-xs font-semibold text-amber-800 ring-1 ring-amber-600/15">Giá: {minPrice ? Number(minPrice).toLocaleString("vi-VN") : "0"} - {maxPrice ? Number(maxPrice).toLocaleString("vi-VN") : "∞"} VND<button type="button" onClick={() => { setMinPrice(""); setMaxPrice(""); setPriceDraft({ min: "", max: "" }); }} aria-label="Bỏ lọc giá"><Icon name="close" size={13} /></button></span>}
            {onSale && <span className="inline-flex items-center gap-1.5 rounded-full bg-rose-50 px-3 py-1.5 text-xs font-semibold text-rose-800 ring-1 ring-rose-600/15">Đang giảm giá<button type="button" onClick={() => setOnSale(false)} aria-label="Bỏ lọc giảm giá"><Icon name="close" size={13} /></button></span>}
          </div>
        )}

        {catalog.error && (
          <Alert tone="danger" title="Không tải được sản phẩm" className="mt-5">
            {catalog.error.message}
          </Alert>
        )}

        <div className="mt-6">
          {catalog.loading ? (
            <LoadingPanel label="Đang tải sản phẩm của nhà bán…" rows={5} />
          ) : pagedItems.length ? (
            <>
              <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
                {pagedItems.map((item, index) => (
                  <ProductCard
                    key={item.listing.id}
                    product={item.product}
                    index={currentPage * PAGE_SIZE + index}
                    brand={brandMap.get(item.product.brandId)}
                    category={categoryMap.get(item.product.categoryId)}
                    imageUrl={item.primaryImage}
                    title={item.product.name}
                    description={
                      item.listing.description || item.product.description
                    }
                    status={item.listing.listingStatus}
                    priceLabel={item.priceLabel || "Chưa có giá"}
                  />
                ))}
              </div>

              <Pagination
                page={currentPage}
                totalPages={totalPages}
                onPageChange={(next) => {
                  setPage(next);
                  window.scrollTo({ top: 0, behavior: "smooth" });
                }}
                className="mt-8"
              />
            </>
          ) : (
            <EmptyState
              icon="store"
              title={
                hasActiveFilter
                  ? "Không có sản phẩm khớp bộ lọc"
                  : "Nhà bán chưa có sản phẩm nào"
              }
              description={
                hasActiveFilter
                  ? "Thử thay đổi từ khoá hoặc bỏ bộ lọc trạng thái để xem thêm sản phẩm."
                  : "Gian hàng này hiện chưa tạo listing cho sản phẩm nào trên hệ thống."
              }
              action={
                hasActiveFilter ? (
                  <Button
                    size="sm"
                    variant="secondary"
                    onClick={() => {
                      clearFilters();
                    }}
                  >
                    Xem tất cả sản phẩm
                  </Button>
                ) : (
                  <Link href="/products" className={buttonClass("secondary", "sm")}>
                    Khám phá catalog chung
                  </Link>
                )
              }
            />
          )}
        </div>
      </section>
    </div>
  );
}
