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
      <Card className="p-5">
        <h3 className="text-sm font-bold text-slate-900">Viết đánh giá</h3>
        <p className="mt-1.5 text-sm leading-6 text-slate-500">
          Đăng nhập bằng tài khoản khách hàng để gửi đánh giá cho sản phẩm này.
        </p>
        <Link
          href={`/login?next=${encodeURIComponent(`/products/${product.id}`)}`}
          className={buttonClass("dark", "sm", "mt-4")}
        >
          Đăng nhập
        </Link>
      </Card>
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
    <Card className="p-5">
      <h3 className="text-sm font-bold text-slate-900">Viết đánh giá</h3>
      <p className="mt-1 text-xs leading-5 text-slate-500">
        Đánh giá mới được lưu ở trạng thái chờ duyệt và cần mã đơn hàng để đối
        chiếu.
      </p>
      <form onSubmit={submit} className="mt-4 space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        {success && <Alert tone="success">{success}</Alert>}
        <div className="grid gap-3 sm:grid-cols-2">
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
        <Button type="submit" loading={saving}>
          Gửi đánh giá
        </Button>
      </form>
    </Card>
  );
}

function SellerVerificationPill({ seller }) {
  if (!seller) return null;
  if (seller.verificationStatus === "VERIFIED") {
    return (
      <Badge tone="green">
        <Icon name="shield" size={12} />
        Shop đã xác minh
      </Badge>
    );
  }
  if (seller.verificationStatus) {
    return <StatusBadge status={seller.verificationStatus} />;
  }
  return null;
}

export default function ProductDetailPage() {
  const params = useParams();
  const id = params?.id;
  const { session } = useAuth();
  const [activeImage, setActiveImage] = useState("");
  const [reviewVersion, setReviewVersion] = useState(0);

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
      }),
    [Boolean(session)],
    Boolean(session),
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
  const combinedHighlights = listings.flatMap((listing) =>
    (listing.highlights || []).map((item) => item.content),
  );
  const allSkus = listings.flatMap((listing) => listing.skus || []);
  const range = formatPriceRange(allSkus);
  const approvedReviews = reviews.data?.content || [];
  const average =
    approvedReviews.length > 0
      ? (
          approvedReviews.reduce((sum, review) => sum + review.rating, 0) /
          approvedReviews.length
        ).toFixed(1)
      : null;

  const primaryOffer = sellerOffers[0] || null;

  return (
    <div className="shop-container py-8 lg:py-10">
      <nav className="flex flex-wrap items-center gap-1.5 text-xs text-slate-500">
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

      <div className="mt-6 grid gap-8 lg:grid-cols-[1.02fr_0.98fr]">
        <div>
          <div className="relative flex aspect-square items-center justify-center overflow-hidden rounded-3xl border border-slate-200 bg-gradient-to-br from-emerald-500 via-teal-600 to-slate-900 shadow-sm">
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
            <div className="absolute left-4 top-4">
              <Badge
                tone="slate"
                className="bg-white/90 text-slate-700 ring-white/50"
              >
                {category?.name || "Sản phẩm"}
              </Badge>
            </div>
          </div>
          {mediaItems.length > 1 && (
            <div className="mt-3 grid grid-cols-5 gap-2">
              {mediaItems.slice(0, 10).map((media) => (
                <button
                  key={media.id}
                  type="button"
                  onClick={() => setActiveImage(media.mediaUrl)}
                  className={cn(
                    "aspect-square overflow-hidden rounded-xl border-2 bg-slate-100 transition",
                    activeImage === media.mediaUrl
                      ? "border-brand-500"
                      : "border-transparent opacity-75 hover:opacity-100",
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

        <div>
          <div className="flex flex-wrap items-center gap-2">
            {brand && <Badge tone="blue">{brand.name}</Badge>}
            {category && <Badge tone="green">{category.name}</Badge>}
            <StatusBadge status={product.approvalStatus} />
          </div>
          <h1 className="mt-4 text-3xl font-bold leading-tight tracking-tight text-slate-900 sm:text-4xl">
            {product.name}
          </h1>
          <p className="mt-2 text-sm text-slate-500">
            Mã sản phẩm #{shortId(product.id, 10)} · Cập nhật{" "}
            {formatDateTime(product.updatedAt)}
          </p>

          <div className="mt-5 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex flex-wrap items-end justify-between gap-3">
              <div>
                <div className="text-xs font-semibold uppercase tracking-wide text-slate-400">
                  {sellerOffers.length > 1
                    ? `Khoảng giá từ ${sellerOffers.length} nhà bán`
                    : "Giá bán"}
                </div>
                <div className="mt-1 text-3xl font-extrabold tracking-tight text-slate-900">
                  {range || "Chưa có giá"}
                </div>
              </div>
              <div className="flex items-center gap-1 text-sm text-amber-500">
                <Icon name="star" size={18} className="fill-amber-400" />
                <span className="font-semibold text-slate-800">
                  {average || "—"}
                </span>
                <span className="text-xs text-slate-500">
                  ({approvedReviews.length} đánh giá)
                </span>
              </div>
            </div>

            {primaryOffer && (
              <div className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-100 bg-slate-50 px-3.5 py-2.5">
                <div className="flex min-w-0 items-center gap-2.5">
                  <Avatar name={primaryOffer.displayName} size={32} />
                  <div className="min-w-0">
                    <div className="text-[11px] font-medium text-slate-500">
                      {sellerOffers.length === 1
                        ? "Được bán bởi"
                        : `Gợi ý nổi bật · ${sellerOffers.length} nhà bán`}
                    </div>
                    <Link
                      href={primaryOffer.sellerHref}
                      className="block truncate text-sm font-bold text-slate-900 hover:text-brand-700"
                    >
                      {primaryOffer.displayName}
                    </Link>
                  </div>
                </div>
                {sellerOffers.length === 1 ? (
                  <Link
                    href={primaryOffer.sellerHref}
                    className="inline-flex items-center gap-1 text-xs font-semibold text-brand-700 hover:text-brand-800"
                  >
                    Xem gian hàng
                    <Icon name="arrowRight" size={13} />
                  </Link>
                ) : (
                  <a
                    href="#seller-offers"
                    className="inline-flex items-center gap-1 text-xs font-semibold text-brand-700 hover:text-brand-800"
                  >
                    So sánh {sellerOffers.length} nhà bán
                    <Icon name="chevronDown" size={13} />
                  </a>
                )}
              </div>
            )}

            <div className="mt-4 flex flex-wrap gap-2">
              {allSkus.slice(0, 6).map((sku) => (
                <span
                  key={sku.id}
                  className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-semibold text-slate-700"
                >
                  {sku.sellerSku}
                  <span className="ml-2 font-normal text-slate-500">
                    {formatMoney(sku.price, sku.currency)}
                  </span>
                </span>
              ))}
              {!allSkus.length && (
                <span className="text-sm text-slate-500">
                  Nhà bán chưa cấu hình SKU.
                </span>
              )}
            </div>

            <div className="mt-5 grid gap-2 sm:grid-cols-2">
              <div className="rounded-xl bg-slate-50 px-4 py-3">
                <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                  Danh mục
                </div>
                <div className="mt-0.5 text-sm font-semibold text-slate-800">
                  {category?.name || "—"}
                </div>
              </div>
              <div className="rounded-xl bg-slate-50 px-4 py-3">
                <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                  Thương hiệu
                </div>
                <div className="mt-0.5 text-sm font-semibold text-slate-800">
                  {brand?.name || "—"}
                </div>
              </div>
            </div>

            <div className="mt-5 flex flex-wrap gap-2">
              {session ? (
                <a
                  href="#seller-offers"
                  className={buttonClass("primary", "lg", "flex-1")}
                >
                  <Icon name="store" size={18} />
                  Xem đề xuất từ nhà bán
                </a>
              ) : (
                <Link
                  href={`/login?next=${encodeURIComponent(`/products/${product.id}`)}`}
                  className={buttonClass("primary", "lg", "flex-1")}
                >
                  <Icon name="cart" size={18} />
                  Đăng nhập để mua
                </Link>
              )}
              <button
                type="button"
                className={buttonClass("secondary", "lg")}
                onClick={() => {
                  if (navigator.share) {
                    navigator.share({
                      title: product.name,
                      url: window.location.href,
                    });
                  }
                }}
              >
                <Icon name="link" size={18} />
                Chia sẻ
              </button>
            </div>
          </div>

          {combinedHighlights.length > 0 && (
            <div className="mt-5">
              <h2 className="text-sm font-bold text-slate-900">Điểm nổi bật</h2>
              <ul className="mt-2 space-y-2">
                {Array.from(new Set(combinedHighlights))
                  .slice(0, 8)
                  .map((text) => (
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
            </div>
          )}
        </div>
      </div>

      <div className="mt-10 grid gap-8 lg:grid-cols-[1.2fr_0.8fr]">
        <div className="space-y-8">
          <Card className="p-6">
            <h2 className="text-lg font-bold text-slate-900">Mô tả sản phẩm</h2>
            <p className="mt-3 whitespace-pre-line text-sm leading-7 text-slate-600">
              {product.description ||
                "Nhà bán chưa cung cấp mô tả chi tiết cho sản phẩm này."}
            </p>
          </Card>

          <section id="seller-offers" className="scroll-mt-24">
            <div className="flex items-end justify-between gap-3">
              <div>
                <h2 className="text-lg font-bold text-slate-900">
                  Gian hàng đang bán sản phẩm này
                </h2>
                <p className="mt-0.5 text-sm text-slate-500">
                  Thông tin chào bán, phiên bản SKU và giá của từng nhà bán.
                </p>
              </div>
              <span className="text-xs font-semibold text-slate-500">
                {sellerOffers.length} nhà bán
              </span>
            </div>

            <div className="mt-4 space-y-4">
              {sellerOffers.map(
                ({
                  listing,
                  seller,
                  displayName,
                  sellerHref,
                  priceLabel,
                }) => (
                  <Card key={listing.id} className="overflow-hidden">
                    <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 bg-slate-50/70 px-5 py-3.5">
                      <div className="flex min-w-0 items-center gap-3">
                        <Link href={sellerHref} className="shrink-0">
                          <Avatar name={displayName} size={40} />
                        </Link>
                        <div className="min-w-0">
                          <div className="flex flex-wrap items-center gap-2">
                            <Link
                              href={sellerHref}
                              className="truncate text-sm font-bold text-slate-900 hover:text-brand-700"
                            >
                              {displayName}
                            </Link>
                            <SellerVerificationPill seller={seller} />
                            {seller?.accountStatus &&
                              seller.accountStatus !== "ACTIVE" && (
                                <StatusBadge status={seller.accountStatus} />
                              )}
                          </div>
                          <div className="mt-0.5 text-xs text-slate-500">
                            {seller?.slug
                              ? `@${seller.slug}`
                              : `Mã gian hàng #${shortId(listing.sellerId, 8)}`}
                          </div>
                        </div>
                      </div>
                      <Link
                        href={sellerHref}
                        className={buttonClass("secondary", "sm")}
                      >
                        <Icon name="store" size={14} />
                        Xem gian hàng
                      </Link>
                    </div>

                    <div className="p-5">
                      <div className="flex flex-wrap items-start justify-between gap-3">
                        <div className="min-w-0 flex-1">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="text-xs font-medium text-slate-500">
                              Trạng thái listing:
                            </span>
                            <StatusBadge status={listing.listingStatus} />
                          </div>
                          {listing.title && (
                            <h3 className="mt-2 text-sm font-bold text-slate-900">
                              {listing.title}
                            </h3>
                          )}
                        </div>
                        <div className="text-right">
                          <div className="text-[11px] font-medium uppercase tracking-wide text-slate-400">
                            Giá niêm yết
                          </div>
                          <div className="text-lg font-extrabold text-slate-900">
                            {priceLabel || "—"}
                          </div>
                        </div>
                      </div>

                      {listing.description && (
                        <p className="mt-2.5 text-sm leading-6 text-slate-600">
                          {listing.description}
                        </p>
                      )}

                      {listing.highlights?.length > 0 && (
                        <div className="mt-3 flex flex-wrap gap-1.5">
                          {listing.highlights.map((item) => (
                            <span
                              key={item.id}
                              className="rounded-full bg-brand-50 px-2.5 py-1 text-xs font-medium text-brand-800"
                            >
                              {item.content}
                            </span>
                          ))}
                        </div>
                      )}

                      <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-3">
                        <div className="flex flex-wrap gap-1.5">
                          {listing.skus.map((sku) => (
                            <span
                              key={sku.id}
                              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs text-slate-700"
                            >
                              <span className="font-semibold">
                                {sku.sellerSku}
                              </span>
                              <span className="text-slate-400">·</span>
                              <span className="font-semibold text-brand-700">
                                {formatMoney(sku.price, sku.currency)}
                              </span>
                            </span>
                          ))}
                          {!listing.skus.length && (
                            <span className="text-xs text-slate-400">
                              Chưa có SKU
                            </span>
                          )}
                        </div>
                        <span className="text-[11px] text-slate-400">
                          Cập nhật {formatDateTime(listing.updatedAt)}
                        </span>
                      </div>
                    </div>
                  </Card>
                ),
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

          <section>
            <div className="flex items-end justify-between gap-3">
              <div>
                <h2 className="text-lg font-bold text-slate-900">Đánh giá</h2>
                <p className="mt-0.5 text-sm text-slate-500">
                  Chỉ hiển thị đánh giá đã được duyệt.
                </p>
              </div>
              {average && (
                <div className="flex items-center gap-1.5 rounded-full bg-amber-50 px-3 py-1.5 text-sm font-bold text-amber-700">
                  <Icon name="star" size={16} className="fill-amber-400" />
                  {average}/5
                </div>
              )}
            </div>
            <div className="mt-4 space-y-3">
              {approvedReviews.map((review) => (
                <Card key={review.id} className="p-5">
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <div className="flex items-center gap-1">
                        {Array.from({ length: 5 }).map((_, index) => (
                          <Icon
                            key={index}
                            name="star"
                            size={14}
                            className={
                              index < review.rating
                                ? "fill-amber-400 text-amber-400"
                                : "text-slate-200"
                            }
                          />
                        ))}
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
                    </div>
                    <span className="shrink-0 text-[11px] text-slate-400">
                      {formatDateTime(review.createdAt)}
                    </span>
                  </div>
                </Card>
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

        <div className="space-y-5">
          <Card className="p-5">
            <div className="flex items-center justify-between gap-2">
              <h3 className="text-sm font-bold text-slate-900">
                Thông tin nhà bán
              </h3>
              {sellerOffers.length > 0 && (
                <span className="text-xs font-medium text-slate-500">
                  {sellerOffers.length} gian hàng
                </span>
              )}
            </div>

            {sellerOffers.length > 0 ? (
              <div className="mt-3 space-y-3">
                {sellerOffers.map(
                  ({ listing, seller, displayName, sellerHref, priceLabel }) => (
                    <div
                      key={listing.id}
                      className="rounded-xl border border-slate-200 bg-slate-50/60 p-3.5"
                    >
                      <div className="flex items-start gap-3">
                        <Link href={sellerHref} className="shrink-0">
                          <Avatar name={displayName} size={40} />
                        </Link>
                        <div className="min-w-0 flex-1">
                          <Link
                            href={sellerHref}
                            className="block truncate text-sm font-bold text-slate-900 hover:text-brand-700"
                          >
                            {displayName}
                          </Link>
                          <div className="mt-0.5 text-xs text-slate-500">
                            {seller?.slug
                              ? `@${seller.slug}`
                              : `#${shortId(listing.sellerId, 8)}`}
                          </div>
                          <div className="mt-2 flex flex-wrap items-center gap-1.5">
                            <SellerVerificationPill seller={seller} />
                            {seller?.accountStatus &&
                              seller.accountStatus !== "ACTIVE" && (
                                <StatusBadge status={seller.accountStatus} />
                              )}
                          </div>
                        </div>
                      </div>

                      <div className="mt-3 flex items-center justify-between gap-2 border-t border-slate-200/70 pt-2.5 text-xs">
                        <span className="font-semibold text-slate-800">
                          {priceLabel || "Chưa có giá"}
                        </span>
                        <span className="text-slate-500">
                          {listing.skus.length} phiên bản SKU
                        </span>
                      </div>

                      <Link
                        href={sellerHref}
                        className={buttonClass(
                          "secondary",
                          "sm",
                          "mt-3 w-full",
                        )}
                      >
                        <Icon name="store" size={14} />
                        Xem tường nhà bán
                      </Link>
                    </div>
                  ),
                )}
              </div>
            ) : (
              <p className="mt-2 text-sm text-slate-500">
                Chưa có nhà bán nào tạo listing cho sản phẩm.
              </p>
            )}

            {!session && (
              <div className="mt-4 flex items-center justify-between gap-3 rounded-xl border border-sky-200 bg-sky-50 px-3.5 py-2.5 text-xs text-sky-900">
                <span>
                  Đăng nhập để xem tên shop và trạng thái xác minh đầy đủ.
                </span>
                <Link
                  href={`/login?next=${encodeURIComponent(`/products/${product.id}`)}`}
                  className="shrink-0 font-semibold text-sky-700 underline underline-offset-2 hover:text-sky-900"
                >
                  Đăng nhập
                </Link>
              </div>
            )}
          </Card>

          <ReviewForm
            product={product}
            onCreated={() => setReviewVersion((value) => value + 1)}
          />

          <Card className="p-5">
            <h3 className="text-sm font-bold text-slate-900">
              An toàn mua sắm
            </h3>
            <ul className="mt-3 space-y-2 text-sm leading-6 text-slate-600">
              <li className="flex gap-2">
                <Icon
                  name="shield"
                  size={16}
                  className="mt-1 shrink-0 text-brand-600"
                />
                Kiểm tra trạng thái xác minh và tường nhà bán trước khi đặt mua.
              </li>
              <li className="flex gap-2">
                <Icon
                  name="star"
                  size={16}
                  className="mt-1 shrink-0 text-brand-600"
                />
                Đọc đánh giá đã kiểm duyệt trước khi quyết định.
              </li>
              <li className="flex gap-2">
                <Icon
                  name="layers"
                  size={16}
                  className="mt-1 shrink-0 text-brand-600"
                />
                Giá và SKU được cập nhật trực tiếp từ listing của từng nhà bán.
              </li>
            </ul>
          </Card>
        </div>
      </div>
    </div>
  );
}
