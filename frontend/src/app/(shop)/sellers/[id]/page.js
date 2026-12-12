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
import { useAuth } from "@/lib/auth-context";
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

function pickStoreLocation(addresses = []) {
  if (!addresses?.length) return null;
  const preferred =
    addresses.find(
      (item) => item.addressType === "BUSINESS" && item.defaultAddress,
    ) ||
    addresses.find((item) => item.addressType === "BUSINESS") ||
    addresses.find((item) => item.defaultAddress) ||
    addresses[0];
  if (!preferred) return null;
  const parts = [preferred.city, preferred.region, preferred.countryCode].filter(
    Boolean,
  );
  return parts.length ? parts.join(", ") : null;
}

export default function SellerStorefrontPage() {
  const params = useParams();
  const idParam = params?.id ? decodeURIComponent(String(params.id)) : "";
  const { session, ready } = useAuth();

  const [statusTab, setStatusTab] = useState("ALL");
  const [search, setSearch] = useState("");
  const [categoryId, setCategoryId] = useState("");
  const [brandId, setBrandId] = useState("");
  const [sort, setSort] = useState("newest");
  const [page, setPage] = useState(0);
  const [copied, setCopied] = useState(false);

  const paramIsUuid = isUuid(idParam);

  const sellerLookup = useAsync(
    async () => {
      if (!session || !idParam) return { seller: null, addresses: [] };
      let seller = null;
      if (paramIsUuid) {
        seller = await api.user.get(`/sellers/${idParam}`);
      } else {
        const allSellers = await fetchAllPages(api.user, "/sellers", {
          size: 200,
          sort: "displayName,asc",
        });
        seller =
          allSellers.find(
            (item) => item.slug?.toLowerCase() === idParam.toLowerCase(),
          ) || null;
        if (!seller) {
          throw new Error(`Không tìm thấy nhà bán với slug “${idParam}”.`);
        }
      }
      const addresses = await api.user
        .get(`/sellers/${seller.id}/addresses`)
        .catch(() => []);
      return { seller, addresses };
    },
    [idParam, paramIsUuid, Boolean(session)],
    ready && Boolean(session) && Boolean(idParam),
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
  }, [statusTab, search, categoryId, brandId, sort, resolvedSellerId]);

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
      items.map((item) => item.product.categoryId).filter(Boolean),
    );
    return (catalog.data?.categories || []).filter((item) => ids.has(item.id));
  }, [items, catalog.data]);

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
  const storeLocation = pickStoreLocation(sellerLookup.data?.addresses);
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

  if (!ready || (Boolean(session) && sellerLookup.loading && !paramIsUuid)) {
    return (
      <div className="shop-container py-10">
        <LoadingPanel label="Đang tải tường nhà bán…" rows={5} />
      </div>
    );
  }

  if (!paramIsUuid && !session) {
    return (
      <div className="shop-container py-14">
        <Card className="mx-auto max-w-xl p-8 text-center">
          <span className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-brand-50 text-brand-700">
            <Icon name="store" size={26} />
          </span>
          <h1 className="mt-4 text-2xl font-bold text-slate-900">
            Đăng nhập để tra cứu gian hàng theo slug
          </h1>
          <p className="mt-2 text-sm leading-6 text-slate-500">
            Đường dẫn đang dùng slug <code>{idParam}</code>. User Service yêu cầu
            đăng nhập để ánh xạ slug sang hồ sơ nhà bán.
          </p>
          <div className="mt-6 flex flex-wrap justify-center gap-2">
            <Link
              href={`/login?next=${encodeURIComponent(`/sellers/${idParam}`)}`}
              className={buttonClass("primary", "md")}
            >
              Đăng nhập
            </Link>
            <Link href="/sellers" className={buttonClass("secondary", "md")}>
              Danh sách nhà bán
            </Link>
          </div>
        </Card>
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
    search.trim() || categoryId || brandId || statusTab !== "ALL",
  );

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
                  {seller?.legalName &&
                    seller.legalName !== seller.displayName && (
                      <span>Đơn vị: {seller.legalName}</span>
                    )}
                  {storeLocation && (
                    <span className="inline-flex items-center gap-1">
                      <Icon name="mapPin" size={13} className="text-slate-400" />
                      {storeLocation}
                    </span>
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

          {!session && (
            <Alert tone="info" className="mt-5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span>
                  Bạn đang xem ở chế độ khách. Đăng nhập để hiển thị tên gian
                  hàng, địa chỉ kinh doanh và trạng thái xác minh từ User Service.
                </span>
                <Link
                  href={`/login?next=${encodeURIComponent(`/sellers/${idParam}`)}`}
                  className={buttonClass("dark", "sm")}
                >
                  Đăng nhập
                </Link>
              </div>
            </Alert>
          )}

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

        <div className="mt-4 flex flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm lg:flex-row lg:items-center lg:justify-between">
          <div className="relative flex-1 lg:max-w-sm">
            <Icon
              name="search"
              size={16}
              className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400"
            />
            <input
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              className="input h-10 pl-9"
              placeholder="Tìm sản phẩm hoặc mã SKU trong shop…"
              aria-label="Tìm sản phẩm trong shop"
            />
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Select
              value={categoryId}
              onChange={(event) => setCategoryId(event.target.value)}
              className="h-10 w-auto min-w-40 py-2"
              aria-label="Lọc theo danh mục"
            >
              <option value="">Tất cả danh mục</option>
              {sellerCategories.map((category) => (
                <option key={category.id} value={category.id}>
                  {category.name}
                </option>
              ))}
            </Select>

            <Select
              value={brandId}
              onChange={(event) => setBrandId(event.target.value)}
              className="h-10 w-auto min-w-40 py-2"
              aria-label="Lọc theo thương hiệu"
            >
              <option value="">Tất cả thương hiệu</option>
              {sellerBrands.map((brand) => (
                <option key={brand.id} value={brand.id}>
                  {brand.name}
                </option>
              ))}
            </Select>

            <Select
              value={sort}
              onChange={(event) => setSort(event.target.value)}
              className="h-10 w-auto min-w-40 py-2"
              aria-label="Sắp xếp sản phẩm"
            >
              <option value="newest">Mới cập nhật</option>
              <option value="price_asc">Giá thấp đến cao</option>
              <option value="price_desc">Giá cao đến thấp</option>
              <option value="name_asc">Tên A → Z</option>
            </Select>

            {hasActiveFilter && (
              <button
                type="button"
                onClick={() => {
                  setStatusTab("ALL");
                  setSearch("");
                  setCategoryId("");
                  setBrandId("");
                }}
                className="px-2 text-xs font-semibold text-rose-600 hover:text-rose-700"
              >
                Xoá lọc
              </button>
            )}
          </div>
        </div>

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
                      setStatusTab("ALL");
                      setSearch("");
                      setCategoryId("");
                      setBrandId("");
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
