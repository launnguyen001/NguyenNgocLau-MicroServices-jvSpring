"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useMemo, useState } from "react";
import Icon from "@/components/icons";
import {
  Alert,
  Avatar,
  Badge,
  Button,
  Card,
  EmptyState,
  Field,
  Input,
  LoadingPanel,
  Select,
  StatusBadge,
  Textarea,
  buttonClass,
  cn,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { useAuth } from "@/lib/auth-context";
import {
  formatDateTime,
  formatMoney,
  initials,
  shortId,
  uuid,
} from "@/lib/format";
import {
  fetchAllPages,
  formatPriceRange,
  getSkuPriceStats,
  isApprovedOrActiveListing,
  mapLimit,
  sellerDisplayName,
} from "@/lib/marketplace";

/* ------------------------------------------------------------------ */
/* Nhỏ gọn, dùng lại nhiều nơi                                         */
/* ------------------------------------------------------------------ */

function Stars({ value = 0, size = 14 }) {
  return (
    <span className="inline-flex items-center gap-0.5" aria-hidden="true">
      {Array.from({ length: 5 }).map((_, index) => (
        <Icon
          key={index}
          name="star"
          size={size}
          className={
            index < Math.round(value)
              ? "fill-amber-400 text-amber-400"
              : "fill-slate-100 text-slate-200"
          }
        />
      ))}
    </span>
  );
}

function SellerVerificationPill({ seller }) {
  if (!seller) return null;
  if (seller.verificationStatus === "VERIFIED") {
    return (
      <Badge tone="green">
        <Icon name="shield" size={12} />
        Đã xác minh
      </Badge>
    );
  }
  if (seller.verificationStatus) {
    return <StatusBadge status={seller.verificationStatus} />;
  }
  return null;
}

/** Avatar tròn bấm được -> sang tường (wall) của nhà bán */
function SellerCircle({ href, name, size = 40, verified = false }) {
  return (
    <Link
      href={href}
      title={`Xem gian hàng ${name}`}
      aria-label={`Xem gian hàng ${name}`}
      className="group relative inline-flex shrink-0 rounded-full ring-2 ring-white transition hover:ring-brand-300 focus-visible:outline-none focus-visible:ring-brand-500"
    >
      <Avatar name={name} size={size} />
      {verified && (
        <span className="absolute -bottom-0.5 -right-0.5 flex h-4 w-4 items-center justify-center rounded-full bg-emerald-500 text-white ring-2 ring-white">
          <Icon name="check" size={10} />
        </span>
      )}
    </Link>
  );
}

/* ------------------------------------------------------------------ */
/* Form đánh giá                                                       */
/* ------------------------------------------------------------------ */

function ReviewForm({ product, onCreated }) {
  const { session, hasAuthority } = useAuth();
  const [rating, setRating] = useState("5");
  const [title, setTitle] = useState("");
  const [body, setBody] = useState("");
  const [orderId, setOrderId] = useState(() => uuid());
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  if (!session) {
    return (
      <div className="rounded-2xl border border-dashed border-slate-300 bg-slate-50/60 p-5 text-center">
        <p className="text-sm font-semibold text-slate-900">
          Bạn đã dùng sản phẩm này?
        </p>
        <p className="mt-1 text-sm text-slate-500">
          Đăng nhập bằng tài khoản khách hàng để gửi đánh giá.
        </p>
        <Link
          href={`/login?next=${encodeURIComponent(`/products/${product.id}`)}`}
          className={buttonClass("dark", "sm", "mt-4")}
        >
          Đăng nhập
        </Link>
      </div>
    );
  }

  if (!hasAuthority("review:create")) {
    return (
      <Alert tone="info">
        Tài khoản hiện tại không có quyền <code>review:create</code>. Đăng nhập
        bằng tài khoản CUSTOMER để gửi đánh giá.
      </Alert>
    );
  }

  const submit = async (event) => {
    event.preventDefault();
    setSaving(true);
    setError("");
    setSuccess("");
    try {
      await api.product.post("/reviews", {
        productId: product.id,
        listingId: null,
        customerId: session.userId,
        orderId,
        rating: Number(rating),
        title: title.trim() || null,
        body: body.trim() || null,
      });
      setSuccess(
        "Đã gửi đánh giá. Đánh giá đang ở trạng thái PENDING và sẽ hiển thị sau khi được duyệt.",
      );
      setTitle("");
      setBody("");
      setOrderId(uuid());
      onCreated?.();
    } catch (err) {
      setError(err?.message || "Không gửi được đánh giá.");
    } finally {
      setSaving(false);
    }
  };

  return (
    <form onSubmit={submit} className="space-y-3">
      {error && <Alert tone="danger">{error}</Alert>}
      {success && <Alert tone="success">{success}</Alert>}
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-1 xl:grid-cols-2">
        <Field label="Số sao" required>
          <Select
            value={rating}
            onChange={(event) => setRating(event.target.value)}
          >
            {[5, 4, 3, 2, 1].map((value) => (
              <option key={value} value={value}>
                {value} sao
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Mã đơn hàng" help="UUID đơn hàng dùng để đối chiếu.">
          <Input
            value={orderId}
            onChange={(event) => setOrderId(event.target.value)}
            required
          />
        </Field>
      </div>
      <Field label="Tiêu đề">
        <Input
          value={title}
          onChange={(event) => setTitle(event.target.value)}
          placeholder="Ví dụ: Chất lượng tốt, giao hàng nhanh"
          maxLength={200}
        />
      </Field>
      <Field label="Nội dung">
        <Textarea
          value={body}
          onChange={(event) => setBody(event.target.value)}
          placeholder="Chia sẻ trải nghiệm của bạn…"
        />
      </Field>
      <Button type="submit" loading={saving} className="w-full">
        Gửi đánh giá
      </Button>
      <p className="text-xs leading-5 text-slate-500">
        Đánh giá mới sẽ chờ duyệt trước khi hiển thị.
      </p>
    </form>
  );
}

/* ------------------------------------------------------------------ */
/* Trang chính                                                         */
/* ------------------------------------------------------------------ */

export default function ProductDetailPage() {
  const params = useParams();
  const id = params?.id;
  const { session } = useAuth();
  const [activeImage, setActiveImage] = useState("");
  const [reviewVersion, setReviewVersion] = useState(0);
  const [copied, setCopied] = useState(false);
  const [cartMessage, setCartMessage] = useState("");

  const addToCart = (listing, sku) => {
    const key = "nnl-marketplace.cart";
    let cart = [];
    try { cart = JSON.parse(window.localStorage.getItem(key) || "[]"); } catch { cart = []; }
    const existing = cart.find((item) => item.skuId === sku.id);
    if (existing) existing.quantity += 1;
    else cart.push({ skuId: sku.id, listingId: listing.id, productId: detail.data?.product?.id, sellerId: listing.sellerId, productName: detail.data?.product?.name || "Sản phẩm", listingTitle: listing.title || "", skuLabel: sku.sellerSku, price: sku.price, currency: sku.currency, quantity: 1 });
    window.localStorage.setItem(key, JSON.stringify(cart));
    setCartMessage(`Đã thêm ${sku.sellerSku} vào giỏ hàng.`);
  };

  const detail = useAsync(
    async () => {
      const [product, categories, brands, allListings] = await Promise.all([
        api.product.get(`/products/${id}`),
        api.product.get("/categories?size=200&sort=displayOrder,asc"),
        api.product.get("/brands?size=200&sort=name,asc"),
        fetchAllPages(api.product, "/listings", {
          size: 100,
          sort: "createdAt,desc",
        }),
      ]);

      const listings = allListings.filter(
        (listing) => listing.productId === product.id,
      );

      const enriched = await mapLimit(listings, 6, async (listing) => {
        const [media, highlights, skus] = await Promise.allSettled([
          api.product.get(`/listings/${listing.id}/media`),
          api.product.get(`/listings/${listing.id}/highlights`),
          api.product.get(`/listings/${listing.id}/skus`),
        ]);
        return {
          ...listing,
          media: media.status === "fulfilled" ? media.value : [],
          highlights:
            highlights.status === "fulfilled" ? highlights.value : [],
          skus: skus.status === "fulfilled" ? skus.value : [],
        };
      });

      return {
        product,
        category: (categories.content || []).find(
          (item) => item.id === product.categoryId,
        ),
        brand: (brands.content || []).find(
          (item) => item.id === product.brandId,
        ),
        listings: enriched.filter(Boolean),
      };
    },
    [id],
  );

  const sellers = useAsync(
    () =>
      fetchAllPages(api.user, "/sellers", {
        size: 200,
        sort: "displayName,asc",
        requestOptions: { auth: false },
      }),
    [],
  );

  const reviews = useAsync(
    () =>
      api.product.get(
        qs(`/reviews`, { productId: id, size: 20, sort: "createdAt,desc" }),
      ),
    [id, reviewVersion],
  );

  const sellerMap = useMemo(() => {
    const map = new Map();
    (sellers.data || []).forEach((seller) => map.set(seller.id, seller));
    return map;
  }, [sellers.data]);

  const sellerOffers = useMemo(() => {
    const list = detail.data?.listings || [];
    return list
      .map((listing) => {
        const seller = sellerMap.get(listing.sellerId) || null;
        const priceStats = getSkuPriceStats(listing.skus);
        return {
          listing,
          seller,
          displayName: sellerDisplayName(seller, listing.sellerId),
          sellerHref: `/sellers/${listing.sellerId}`,
          priceLabel: formatPriceRange(listing.skus),
          minPrice: priceStats?.min ?? Number.POSITIVE_INFINITY,
          isApproved: isApprovedOrActiveListing(listing.listingStatus),
        };
      })
      .sort((a, b) => {
        if (a.isApproved !== b.isApproved) return a.isApproved ? -1 : 1;
        if (a.minPrice !== b.minPrice) return a.minPrice - b.minPrice;
        return (
          new Date(b.listing.updatedAt).getTime() -
          new Date(a.listing.updatedAt).getTime()
        );
      });
  }, [detail.data, sellerMap]);

  const mediaItems = useMemo(() => {
    const items = [];
    (detail.data?.listings || []).forEach((listing) => {
      (listing.media || []).forEach((media) => items.push(media));
    });
    return items;
  }, [detail.data]);

  useEffect(() => {
    if (!mediaItems.length) {
      setActiveImage("");
      return;
    }
    setActiveImage(
      mediaItems.find((media) => media.primary)?.mediaUrl ||
      mediaItems[0].mediaUrl,
    );
  }, [mediaItems]);

  const approvedReviews = reviews.data?.content || [];
  const average = useMemo(
    () =>
      approvedReviews.length > 0
        ? approvedReviews.reduce((sum, review) => sum + review.rating, 0) /
        approvedReviews.length
        : null,
    [approvedReviews],
  );
  const distribution = useMemo(
    () =>
      [5, 4, 3, 2, 1].map((star) => ({
        star,
        count: approvedReviews.filter((review) => review.rating === star)
          .length,
      })),
    [approvedReviews],
  );

  const handleShare = async () => {
    const url = window.location.href;
    try {
      if (navigator.share) {
        await navigator.share({ title: detail.data?.product?.name, url });
      } else {
        await navigator.clipboard.writeText(url);
        setCopied(true);
        setTimeout(() => setCopied(false), 1800);
      }
    } catch {
      /* người dùng đã huỷ chia sẻ */
    }
  };

  if (detail.loading) {
    return (
      <div className="shop-container py-10">
        <LoadingPanel label="Đang tải chi tiết sản phẩm…" rows={5} />
      </div>
    );
  }

  if (detail.error || !detail.data?.product) {
    return (
      <div className="shop-container py-10">
        <Alert tone="danger" title="Không tìm thấy sản phẩm">
          {detail.error?.message || "Sản phẩm không tồn tại hoặc đã bị xoá."}
        </Alert>
        <Link
          href="/products"
          className={buttonClass("secondary", "md", "mt-4")}
        >
          <Icon name="arrowLeft" size={16} />
          Quay lại catalog
        </Link>
      </div>
    );
  }

  const { product, category, brand, listings } = detail.data;
  const highlights = Array.from(
    new Set(
      listings.flatMap((listing) =>
        (listing.highlights || []).map((item) => item.content),
      ),
    ),
  ).slice(0, 8);
  const allSkus = listings.flatMap((listing) => listing.skus || []);
  const range = formatPriceRange(allSkus);
  const loginHref = `/login?next=${encodeURIComponent(`/products/${product.id}`)}`;
  const multiSeller = sellerOffers.length > 1;
  const bestOfferId = multiSeller
    ? sellerOffers.find((offer) => offer.isApproved && Number.isFinite(offer.minPrice))
      ?.listing.id
    : null;
  const visibleSellers = sellerOffers.slice(0, 5);
  const hiddenSellerCount = sellerOffers.length - visibleSellers.length;

  return (
    <div className="shop-container py-6 lg:py-10">
      {/* Breadcrumb */}
      <nav
        aria-label="Breadcrumb"
        className="flex flex-wrap items-center gap-1.5 text-xs text-slate-500"
      >
        <Link href="/" className="hover:text-brand-700">
          Trang chủ
        </Link>
        <Icon name="chevronRight" size={12} />
        <Link href="/products" className="hover:text-brand-700">
          Sản phẩm
        </Link>
        <Icon name="chevronRight" size={12} />
        <span className="truncate font-medium text-slate-700">
          {product.name}
        </span>
      </nav>

      {/* ============================ HERO ============================ */}
      <section className="mt-5 grid gap-8 lg:grid-cols-[minmax(0,1.05fr)_minmax(0,0.95fr)] lg:gap-12">
        {/* Gallery */}
        <div className="lg:sticky lg:top-24 lg:self-start">
          <div className="relative flex aspect-square items-center justify-center overflow-hidden rounded-3xl border border-slate-200 bg-gradient-to-br from-emerald-500 via-teal-600 to-slate-900">
            {activeImage ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img
                src={activeImage}
                alt={product.name}
                className="h-full w-full object-cover"
                onError={() => setActiveImage("")}
              />
            ) : (
              <>
                <div className="absolute inset-0 opacity-20 [background-image:radial-gradient(circle_at_20%_20%,white,transparent_35%),radial-gradient(circle_at_80%_70%,white,transparent_30%)]" />
                <span className="relative text-8xl font-black text-white/90">
                  {initials(product.name)}
                </span>
              </>
            )}
          </div>

          {mediaItems.length > 1 && (
            <div className="mt-3 flex gap-2 overflow-x-auto pb-1">
              {mediaItems.slice(0, 10).map((media) => (
                <button
                  key={media.id}
                  type="button"
                  onClick={() => setActiveImage(media.mediaUrl)}
                  aria-label="Xem ảnh"
                  className={cn(
                    "h-16 w-16 shrink-0 overflow-hidden rounded-xl border-2 bg-slate-100 transition sm:h-20 sm:w-20",
                    activeImage === media.mediaUrl
                      ? "border-brand-500"
                      : "border-transparent opacity-70 hover:opacity-100",
                  )}
                >
                  {/* eslint-disable-next-line @next/next/no-img-element */}
                  <img
                    src={media.thumbnailUrl || media.mediaUrl}
                    alt={media.altText || product.name}
                    className="h-full w-full object-cover"
                  />
                </button>
              ))}
            </div>
          )}
        </div>

        {/* Thông tin chính */}
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            {brand && <Badge tone="blue">{brand.name}</Badge>}
            {category && <Badge tone="green">{category.name}</Badge>}
            {product.approvalStatus && product.approvalStatus !== "APPROVED" && (
              <StatusBadge status={product.approvalStatus} />
            )}
          </div>

          <h1 className="mt-3 text-2xl font-bold leading-tight tracking-tight text-slate-900 sm:text-3xl lg:text-4xl">
            {product.name}
          </h1>

          <div className="mt-3 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm">
            <a
              href="#reviews"
              className="inline-flex items-center gap-1.5 hover:text-brand-700"
            >
              <Stars value={average || 0} size={16} />
              <span className="font-semibold text-slate-800">
                {average ? average.toFixed(1) : "Chưa có đánh giá"}
              </span>
              {average && (
                <span className="text-slate-500">
                  ({approvedReviews.length})
                </span>
              )}
            </a>
            <span className="text-slate-300">|</span>
            <span className="text-slate-500">
              Mã #{shortId(product.id, 10)}
            </span>
          </div>

          {/* Giá + CTA */}
          <div className="mt-5 rounded-2xl border border-slate-200 bg-slate-50/70 p-5">
            <div className="text-sm text-slate-500">
              {multiSeller
                ? `Giá từ ${sellerOffers.length} nhà bán`
                : "Giá bán"}
            </div>
            <div className="mt-1 text-3xl font-extrabold tracking-tight text-slate-900 sm:text-4xl">
              {range || "Chưa có giá"}
            </div>

            <div className="mt-5 flex flex-wrap gap-2">
              {session ? (
                <a
                  href="#seller-offers"
                  className={buttonClass("primary", "lg", "flex-1")}
                >
                  <Icon name="store" size={18} />
                  {multiSeller ? "Chọn nhà bán" : "Xem chào bán"}
                </a>
              ) : (
                <Link
                  href={loginHref}
                  className={buttonClass("primary", "lg", "flex-1")}
                >
                  <Icon name="cart" size={18} />
                  Đăng nhập để mua
                </Link>
              )}
              <button
                type="button"
                onClick={handleShare}
                className={buttonClass("secondary", "lg")}
              >
                <Icon name={copied ? "check" : "link"} size={18} />
                {copied ? "Đã chép link" : "Chia sẻ"}
              </button>
            </div>
          </div>

          {/* Nhà bán: avatar tròn bấm để sang tường */}
          {sellerOffers.length > 0 && (
            <div className="mt-5 rounded-2xl border border-slate-200 bg-white p-4">
              <div className="flex items-center justify-between gap-3">
                <h2 className="text-sm font-bold text-slate-900">
                  {multiSeller
                    ? `${sellerOffers.length} nhà bán đang bán`
                    : "Được bán bởi"}
                </h2>
                {multiSeller && (
                  <a
                    href="#seller-offers"
                    className="inline-flex items-center gap-1 text-xs font-semibold text-brand-700 hover:text-brand-800"
                  >
                    So sánh giá
                    <Icon name="chevronDown" size={13} />
                  </a>
                )}
              </div>

              {multiSeller ? (
                <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-3">
                  {visibleSellers.map(
                    ({ listing, seller, displayName, sellerHref }) => (
                      <Link
                        key={listing.id}
                        href={sellerHref}
                        className="group flex w-16 flex-col items-center gap-1.5 text-center"
                        title={`Xem gian hàng ${displayName}`}
                      >
                        <span className="relative inline-flex rounded-full ring-2 ring-transparent transition group-hover:ring-brand-300">
                          <Avatar name={displayName} size={48} />
                          {seller?.verificationStatus === "VERIFIED" && (
                            <span className="absolute -bottom-0.5 -right-0.5 flex h-4 w-4 items-center justify-center rounded-full bg-emerald-500 text-white ring-2 ring-white">
                              <Icon name="check" size={10} />
                            </span>
                          )}
                        </span>
                        <span className="w-full truncate text-[11px] font-medium text-slate-600 group-hover:text-brand-700">
                          {displayName}
                        </span>
                      </Link>
                    ),
                  )}
                  {hiddenSellerCount > 0 && (
                    <a
                      href="#seller-offers"
                      className="flex h-12 w-12 items-center justify-center rounded-full bg-slate-100 text-xs font-bold text-slate-600 hover:bg-slate-200"
                    >
                      +{hiddenSellerCount}
                    </a>
                  )}
                </div>
              ) : (
                <div className="mt-3 flex items-center justify-between gap-3">
                  <div className="flex min-w-0 items-center gap-3">
                    <SellerCircle
                      href={sellerOffers[0].sellerHref}
                      name={sellerOffers[0].displayName}
                      size={44}
                      verified={
                        sellerOffers[0].seller?.verificationStatus === "VERIFIED"
                      }
                    />
                    <div className="min-w-0">
                      <Link
                        href={sellerOffers[0].sellerHref}
                        className="block truncate text-sm font-bold text-slate-900 hover:text-brand-700"
                      >
                        {sellerOffers[0].displayName}
                      </Link>
                      <div className="mt-0.5">
                        <SellerVerificationPill
                          seller={sellerOffers[0].seller}
                        />
                      </div>
                    </div>
                  </div>
                  <Link
                    href={sellerOffers[0].sellerHref}
                    className={buttonClass("secondary", "sm")}
                  >
                    Xem gian hàng
                  </Link>
                </div>
              )}

              {!session && (
                <p className="mt-3 border-t border-slate-100 pt-3 text-xs text-slate-500">
                  <Link
                    href={loginHref}
                    className="font-semibold text-brand-700 underline underline-offset-2"
                  >
                    Đăng nhập
                  </Link>{" "}
                  để xem tên shop và trạng thái xác minh đầy đủ.
                </p>
              )}
            </div>
          )}

          {/* Điểm nổi bật */}
          {highlights.length > 0 && (
            <ul className="mt-5 grid gap-x-6 gap-y-2 sm:grid-cols-2">
              {highlights.map((text) => (
                <li
                  key={text}
                  className="flex gap-2 text-sm leading-6 text-slate-600"
                >
                  <Icon
                    name="check"
                    size={16}
                    className="mt-1 shrink-0 text-brand-600"
                  />
                  {text}
                </li>
              ))}
            </ul>
          )}
        </div>
      </section>

      {/* ========================= NỘI DUNG ========================= */}
      <div className="mt-12 grid gap-10 lg:grid-cols-[minmax(0,1fr)_360px]">
        <div className="min-w-0 space-y-12">
          {/* Mô tả */}
          <section id="description" className="scroll-mt-24">
            <h2 className="text-xl font-bold text-slate-900">Mô tả sản phẩm</h2>
            <p className="mt-3 max-w-3xl whitespace-pre-line text-[15px] leading-7 text-slate-600">
              {product.description ||
                "Nhà bán chưa cung cấp mô tả chi tiết cho sản phẩm này."}
            </p>
            <dl className="mt-5 grid max-w-md grid-cols-2 gap-4 border-t border-slate-100 pt-4 text-sm">
              <div>
                <dt className="text-slate-500">Danh mục</dt>
                <dd className="mt-0.5 font-semibold text-slate-800">
                  {category?.name || "—"}
                </dd>
              </div>
              <div>
                <dt className="text-slate-500">Thương hiệu</dt>
                <dd className="mt-0.5 font-semibold text-slate-800">
                  {brand?.name || "—"}
                </dd>
              </div>
            </dl>
          </section>

          {/* Nhà bán & chào bán — thay thế 3 khối lặp trước đây */}
          <section id="seller-offers" className="scroll-mt-24">
            <div className="flex items-end justify-between gap-3">
              <div>
                <h2 className="text-xl font-bold text-slate-900">
                  Nhà bán sản phẩm này
                </h2>
                <p className="mt-1 text-sm text-slate-500">
                  Bấm vào ảnh hoặc tên nhà bán để xem gian hàng.
                </p>
              </div>
              <span className="shrink-0 text-sm font-semibold text-slate-500">
                {sellerOffers.length} nhà bán
              </span>
            </div>

            <div className="mt-5 space-y-4">
              {sellerOffers.map(
                ({
                  listing,
                  seller,
                  displayName,
                  sellerHref,
                  priceLabel,
                  isApproved,
                }) => {
                  const skus = listing.skus || [];
                  const isBest = listing.id === bestOfferId;
                  return (
                    <Card
                      key={listing.id}
                      className={cn(
                        "overflow-hidden",
                        isBest && "ring-2 ring-brand-500/60",
                      )}
                    >
                      <div className="flex flex-wrap items-center justify-between gap-4 p-5">
                        <div className="flex min-w-0 items-center gap-3.5">
                          <SellerCircle
                            href={sellerHref}
                            name={displayName}
                            size={52}
                            verified={seller?.verificationStatus === "VERIFIED"}
                          />
                          <div className="min-w-0">
                            <div className="flex flex-wrap items-center gap-2">
                              <Link
                                href={sellerHref}
                                className="truncate text-base font-bold text-slate-900 hover:text-brand-700"
                              >
                                {displayName}
                              </Link>
                              {isBest && <Badge tone="green">Giá tốt nhất</Badge>}
                              {seller?.verificationStatus &&
                                seller.verificationStatus !== "VERIFIED" && (
                                  <SellerVerificationPill seller={seller} />
                                )}
                              {seller?.accountStatus &&
                                seller.accountStatus !== "ACTIVE" && (
                                  <StatusBadge status={seller.accountStatus} />
                                )}
                              {!isApproved && (
                                <StatusBadge status={listing.listingStatus} />
                              )}
                            </div>
                            <div className="mt-0.5 text-xs text-slate-500">
                              {seller?.slug
                                ? `@${seller.slug}`
                                : `Mã gian hàng #${shortId(listing.sellerId, 8)}`}
                            </div>
                          </div>
                        </div>

                        <div className="text-right">
                          <div className="text-xl font-extrabold text-slate-900">
                            {priceLabel || "—"}
                          </div>
                          <div className="text-xs text-slate-500">
                            {skus.length} phiên bản
                          </div>
                        </div>
                      </div>

                      {(listing.title ||
                        listing.description ||
                        skus.length > 0) && (
                          <div className="space-y-3 border-t border-slate-100 bg-slate-50/50 px-5 py-4">
                            {listing.title && (
                              <h3 className="text-sm font-bold text-slate-900">
                                {listing.title}
                              </h3>
                            )}
                            {listing.description && (
                              <p className="line-clamp-3 text-sm leading-6 text-slate-600">
                                {listing.description}
                              </p>
                            )}
                            {skus.length > 0 && (
                              <div className="flex flex-wrap gap-1.5">
                                {skus.map((sku) => (
                                  <button
                                    key={sku.id}
                                    type="button"
                                    disabled={!isApproved || sku.skuStatus !== "ACTIVE"}
                                    onClick={() => addToCart(listing, sku)}
                                    className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs text-slate-700 transition hover:border-brand-300 hover:bg-brand-50 disabled:cursor-not-allowed disabled:opacity-40"
                                    title={!isApproved ? "Listing chưa được duyệt" : sku.skuStatus !== "ACTIVE" ? "SKU không hoạt động" : "Thêm vào giỏ hàng"}
                                  >
                                    <span className="font-semibold">{sku.sellerSku}</span>
                                    <span className="font-semibold text-brand-700">{formatMoney(sku.price, sku.currency)}</span>
                                    <Icon name="plus" size={12} className="text-brand-600" />
                                  </button>
                                ))}
                              </div>
                            )}
                          </div>
                        )}

                      {cartMessage && (
                        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-brand-100 bg-brand-50 px-5 py-3 text-xs text-brand-800">
                          <span>{cartMessage}</span>
                          <Link href="/cart" className="font-bold underline underline-offset-2">Mở giỏ hàng</Link>
                        </div>
                      )}
                      <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-5 py-3">
                        <span className="text-xs text-slate-400">
                          Cập nhật {formatDateTime(listing.updatedAt)}
                        </span>
                        <Link
                          href={sellerHref}
                          className={buttonClass("secondary", "sm")}
                        >
                          <Icon name="store" size={14} />
                          Xem gian hàng
                        </Link>
                      </div>
                    </Card>
                  );
                },
              )}

              {!sellerOffers.length && (
                <EmptyState
                  icon="store"
                  title="Chưa có nhà bán nào niêm yết"
                  description="Sản phẩm đã có trong catalog nhưng chưa có nhà bán nào tạo listing."
                  action={
                    <Link
                      href="/products"
                      className={buttonClass("secondary", "sm")}
                    >
                      Xem sản phẩm khác
                    </Link>
                  }
                />
              )}
            </div>
          </section>

          {/* Danh sách đánh giá */}
          <section id="reviews" className="scroll-mt-24">
            <h2 className="text-xl font-bold text-slate-900">
              Đánh giá từ khách hàng
            </h2>
            <p className="mt-1 text-sm text-slate-500">
              Chỉ hiển thị đánh giá đã được duyệt.
            </p>

            <div className="mt-5 space-y-3">
              {approvedReviews.map((review) => (
                <article
                  key={review.id}
                  className="rounded-2xl border border-slate-200 bg-white p-5"
                >
                  <div className="flex items-start justify-between gap-3">
                    <Stars value={review.rating} />
                    <time className="shrink-0 text-xs text-slate-400">
                      {formatDateTime(review.createdAt)}
                    </time>
                  </div>
                  {review.title && (
                    <h3 className="mt-2 text-sm font-bold text-slate-900">
                      {review.title}
                    </h3>
                  )}
                  {review.body && (
                    <p className="mt-1 text-sm leading-6 text-slate-600">
                      {review.body}
                    </p>
                  )}
                </article>
              ))}
              {!reviews.loading && !approvedReviews.length && (
                <EmptyState
                  icon="star"
                  title="Chưa có đánh giá"
                  description="Hãy là người đầu tiên chia sẻ cảm nhận về sản phẩm."
                />
              )}
            </div>
          </section>
        </div>

        {/* Cột phải: tóm tắt đánh giá + viết đánh giá */}
        <aside className="space-y-5 lg:sticky lg:top-24 lg:self-start">
          <Card className="p-5">
            <div className="flex items-center gap-4">
              <div className="text-4xl font-extrabold text-slate-900">
                {average ? average.toFixed(1) : "—"}
              </div>
              <div>
                <Stars value={average || 0} size={16} />
                <div className="mt-1 text-xs text-slate-500">
                  {approvedReviews.length} đánh giá
                </div>
              </div>
            </div>
            <div className="mt-4 space-y-1.5">
              {distribution.map(({ star, count }) => {
                const percent = approvedReviews.length
                  ? (count / approvedReviews.length) * 100
                  : 0;
                return (
                  <div
                    key={star}
                    className="flex items-center gap-2 text-xs text-slate-500"
                  >
                    <span className="w-8 shrink-0">{star} sao</span>
                    <div className="h-1.5 flex-1 overflow-hidden rounded-full bg-slate-100">
                      <div
                        className="h-full rounded-full bg-amber-400"
                        style={{ width: `${percent}%` }}
                      />
                    </div>
                    <span className="w-5 shrink-0 text-right">{count}</span>
                  </div>
                );
              })}
            </div>
          </Card>

          <Card className="p-5">
            <h3 className="mb-3 text-sm font-bold text-slate-900">
              Viết đánh giá
            </h3>
            <ReviewForm
              product={product}
              onCreated={() => setReviewVersion((value) => value + 1)}
            />
          </Card>

          <p className="flex gap-2 px-1 text-xs leading-5 text-slate-500">
            <Icon
              name="shield"
              size={14}
              className="mt-0.5 shrink-0 text-brand-600"
            />
            Kiểm tra trạng thái xác minh của nhà bán và đọc đánh giá trước khi
            đặt mua.
          </p>
        </aside>
      </div>
    </div>
  );
}
