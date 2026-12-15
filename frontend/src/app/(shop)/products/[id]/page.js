"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useMemo, useRef, useState } from "react";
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
/* Thành phần nhỏ dùng lại                                             */
/* ------------------------------------------------------------------ */

const focusRing =
  "focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500 focus-visible:ring-offset-2";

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

function SectionHeading({ title, description, aside }) {
  return (
    <div className="flex items-end justify-between gap-4">
      <div className="min-w-0">
        <h2 className="text-xl font-bold tracking-tight text-slate-900">
          {title}
        </h2>
        {description && (
          <p className="mt-1 text-sm text-slate-500">{description}</p>
        )}
      </div>
      {aside}
    </div>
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
      className={cn(
        "group relative inline-flex shrink-0 rounded-full ring-2 ring-white transition hover:ring-brand-300",
        focusRing,
      )}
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
/* Thư viện ảnh                                                        */
/* ------------------------------------------------------------------ */

function youtubeEmbedUrl(value) {
  try {
    const url = new URL(value);
    const host = url.hostname.toLowerCase().replace(/^www\./, "");
    if (!["youtube.com", "m.youtube.com", "youtube-nocookie.com", "youtu.be"].includes(host)) {
      return null;
    }

    let videoId = "";
    if (host === "youtu.be") videoId = url.pathname.split("/").filter(Boolean)[0] || "";
    else if (url.pathname === "/watch") videoId = url.searchParams.get("v") || "";
    else videoId = url.pathname.match(/^\/(?:embed|shorts|live)\/([^/?]+)/)?.[1] || "";

    return /^[\w-]{11}$/.test(videoId)
      ? `https://www.youtube-nocookie.com/embed/${videoId}`
      : null;
  } catch {
    return null;
  }
}

function Gallery({ items, active, onChange, name }) {
  const urls = items.map((media) => media.mediaUrl);
  const index = Math.max(0, urls.indexOf(active));
  const activeMedia = items[index];
  const hasMany = urls.length > 1;

  const step = (delta) => {
    if (!hasMany) return;
    onChange(urls[(index + delta + urls.length) % urls.length]);
  };

  return (
    <div>
      <div
        tabIndex={hasMany ? 0 : -1}
        onKeyDown={(event) => {
          if (event.key === "ArrowLeft") step(-1);
          if (event.key === "ArrowRight") step(1);
        }}
        className={cn(
          "group relative flex aspect-square items-center justify-center overflow-hidden rounded-3xl border border-slate-200 bg-gradient-to-br from-emerald-500 via-teal-600 to-slate-900",
          focusRing,
        )}
      >
        {activeMedia?.mediaType === "VIDEO" ? (
          youtubeEmbedUrl(activeMedia.mediaUrl) ? (
            <iframe
              src={youtubeEmbedUrl(activeMedia.mediaUrl)}
              title={activeMedia.altText || `Video giới thiệu ${name}`}
              className="absolute inset-0 h-full w-full"
              allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
              referrerPolicy="strict-origin-when-cross-origin"
              allowFullScreen
            />
          ) : (
            <video
              src={activeMedia.mediaUrl}
              poster={activeMedia.thumbnailUrl || undefined}
              controls
              playsInline
              className="h-full w-full object-contain"
            />
          )
        ) : active ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img
            src={active}
            alt={name}
            className="h-full w-full object-cover"
            onError={() => onChange("")}
          />
        ) : (
          <>
            <div className="absolute inset-0 opacity-20 [background-image:radial-gradient(circle_at_20%_20%,white,transparent_35%),radial-gradient(circle_at_80%_70%,white,transparent_30%)]" />
            <span className="relative text-8xl font-black text-white/90">
              {initials(name)}
            </span>
          </>
        )}

        {hasMany && (
          <>
            <button
              type="button"
              onClick={() => step(-1)}
              aria-label="Ảnh trước"
              className={cn(
                "absolute left-3 top-1/2 flex h-10 w-10 -translate-y-1/2 items-center justify-center rounded-full bg-white/90 text-slate-800 opacity-0 shadow-md backdrop-blur transition hover:bg-white group-hover:opacity-100 group-focus-within:opacity-100 max-lg:opacity-100",
                focusRing,
              )}
            >
              <Icon name="chevronRight" size={18} className="rotate-180" />
            </button>
            <button
              type="button"
              onClick={() => step(1)}
              aria-label="Ảnh sau"
              className={cn(
                "absolute right-3 top-1/2 flex h-10 w-10 -translate-y-1/2 items-center justify-center rounded-full bg-white/90 text-slate-800 opacity-0 shadow-md backdrop-blur transition hover:bg-white group-hover:opacity-100 group-focus-within:opacity-100 max-lg:opacity-100",
                focusRing,
              )}
            >
              <Icon name="chevronRight" size={18} />
            </button>
            <span className="absolute bottom-3 right-3 rounded-full bg-slate-900/70 px-2.5 py-1 text-xs font-medium tabular-nums text-white backdrop-blur">
              {index + 1} / {urls.length}
            </span>
          </>
        )}
      </div>

      {hasMany && (
        <div className="mt-3 flex gap-2 overflow-x-auto pb-1">
          {items.slice(0, 10).map((media) => (
            <button
              key={media.id}
              type="button"
              onClick={() => onChange(media.mediaUrl)}
              aria-label={media.mediaType === "VIDEO" ? "Xem video" : "Xem ảnh"}
              aria-current={active === media.mediaUrl}
              className={cn(
                "h-16 w-16 shrink-0 overflow-hidden rounded-xl border-2 bg-slate-100 transition sm:h-20 sm:w-20",
                active === media.mediaUrl
                  ? "border-brand-500"
                  : "border-transparent opacity-60 hover:opacity-100",
                focusRing,
              )}
            >
              {media.thumbnailUrl || media.mediaType === "IMAGE" ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={media.thumbnailUrl || media.mediaUrl}
                  alt={media.altText || name}
                  className="h-full w-full object-cover"
                />
              ) : (
                <span className="flex h-full items-center justify-center text-slate-500">
                  <Icon name="video" size={24} />
                </span>
              )}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}

/* ------------------------------------------------------------------ */
/* Panel SKU đang chọn: thông số + thêm vào giỏ (sticky bên phải)       */
/* ------------------------------------------------------------------ */

function SpecList({ attributes }) {
  const [showAll, setShowAll] = useState(false);
  const entries = Object.entries(attributes || {});
  const LIMIT = 8;
  const visible = showAll ? entries : entries.slice(0, LIMIT);

  if (!entries.length) {
    return (
      <p className="rounded-xl bg-slate-50 px-3 py-4 text-center text-sm text-slate-500">
        Nhà bán chưa cung cấp thông số cho phiên bản này.
      </p>
    );
  }

  return (
    <div>
      <dl className="overflow-hidden rounded-xl border border-slate-200 text-sm">
        {visible.map(([name, value], index) => (
          <div
            key={name}
            className={cn(
              "grid grid-cols-[40%_minmax(0,1fr)] gap-3 px-3 py-2.5",
              index % 2 === 0 ? "bg-slate-50/80" : "bg-white",
            )}
          >
            <dt className="text-slate-500">{name}</dt>
            <dd className="break-words font-medium text-slate-900">
              {String(value)}
            </dd>
          </div>
        ))}
      </dl>
      {entries.length > LIMIT && (
        <button
          type="button"
          onClick={() => setShowAll((value) => !value)}
          className={cn(
            "mt-2 inline-flex items-center gap-1 rounded-md text-xs font-semibold text-brand-700 hover:text-brand-800",
            focusRing,
          )}
        >
          {showAll ? "Thu gọn" : `Xem tất cả ${entries.length} thông số`}
          <Icon
            name="chevronDown"
            size={13}
            className={cn("transition", showAll && "rotate-180")}
          />
        </button>
      )}
    </div>
  );
}

function SelectedSkuPanel({
  entry,
  offers,
  onSelect,
  quantity,
  onQuantityChange,
  onAddToCart,
  saving,
  added,
  message,
  messageTone,
  canCheckout,
  loginHref,
}) {
  if (!entry) {
    return (
      <Card className="p-5">
        <EmptyState
          icon="store"
          title="Chưa có phiên bản để chọn"
          description="Sản phẩm này chưa có nhà bán nào niêm yết SKU."
        />
      </Card>
    );
  }

  const { sku, offer } = entry;
  const totalSkus = offers.reduce(
    (sum, item) => sum + (item.listing.skus || []).length,
    0,
  );
  const buyable = offer.isApproved && sku.skuStatus === "ACTIVE";
  const blockedReason = !offer.isApproved
    ? "Listing này chưa được duyệt nên chưa thể đặt mua."
    : sku.skuStatus !== "ACTIVE"
      ? "Phiên bản này hiện không hoạt động."
      : "";
  const subtotal = Number(sku.price) * quantity;

  return (
    <Card className="overflow-hidden">
      {/* Phiên bản + giá */}
      <div className="space-y-4 border-b border-slate-100 p-5">
        {totalSkus > 1 ? (
          <Field label="Phiên bản">
            <Select
              value={sku.id}
              onChange={(event) => onSelect(event.target.value)}
            >
              {offers
                .filter((item) => (item.listing.skus || []).length > 0)
                .map((item) => (
                  <optgroup key={item.listing.id} label={item.displayName}>
                    {item.listing.skus.map((option) => (
                      <option key={option.id} value={option.id}>
                        {option.sellerSku} ·{" "}
                        {formatMoney(option.price, option.currency)}
                      </option>
                    ))}
                  </optgroup>
                ))}
            </Select>
          </Field>
        ) : (
          <div>
            <div className="text-xs font-medium text-slate-500">Phiên bản</div>
            <div className="mt-0.5 text-sm font-bold text-slate-900">
              {sku.sellerSku}
            </div>
          </div>
        )}

        <div className="flex items-end justify-between gap-3">
          <div className="text-3xl font-extrabold tracking-tight text-slate-900">
            {formatMoney(sku.price, sku.currency)}
          </div>
          {sku.skuStatus && sku.skuStatus !== "ACTIVE" ? (
            <StatusBadge status={sku.skuStatus} />
          ) : offer.isApproved ? (
            <Badge tone="green">Sẵn sàng đặt mua</Badge>
          ) : (
            <StatusBadge status={offer.listing.listingStatus} />
          )}
        </div>

        <div className="flex items-center gap-2.5 rounded-xl bg-slate-50 px-3 py-2">
          <SellerCircle
            href={offer.sellerHref}
            name={offer.displayName}
            size={28}
            verified={offer.seller?.verificationStatus === "VERIFIED"}
          />
          <div className="min-w-0 flex-1 text-xs text-slate-500">
            Bán bởi{" "}
            <Link
              href={offer.sellerHref}
              className="font-semibold text-slate-900 hover:text-brand-700"
            >
              {offer.displayName}
            </Link>
          </div>
        </div>
      </div>

      {/* Thông số */}
      <div className="p-5">
        <h3 className="mb-3 text-sm font-bold text-slate-900">
          Thông số chi tiết
        </h3>
        <SpecList key={sku.id} attributes={sku.attributes} />
      </div>

      {/* Mua hàng */}
      <div className="space-y-3 border-t border-slate-100 bg-slate-50/70 p-5">
        {message && (
          <div
            role="status"
            className={cn(
              "flex flex-wrap items-center justify-between gap-2 rounded-xl border px-3 py-2 text-xs",
              messageTone === "success"
                ? "border-emerald-200 bg-emerald-50 text-emerald-800"
                : "border-amber-200 bg-amber-50 text-amber-800",
            )}
          >
            <span>{message}</span>
            {messageTone === "success" ? (
              <Link
                href="/cart"
                className="font-bold underline underline-offset-2"
              >
                Mở giỏ hàng
              </Link>
            ) : !canCheckout ? (
              <Link
                href={loginHref}
                className="font-bold underline underline-offset-2"
              >
                Đăng nhập
              </Link>
            ) : null}
          </div>
        )}

        <div className="flex items-center justify-between gap-3">
          <div className="inline-flex items-center rounded-xl border border-slate-200 bg-white">
            <button
              type="button"
              aria-label="Giảm số lượng"
              onClick={() => onQuantityChange(Math.max(1, quantity - 1))}
              disabled={quantity <= 1}
              className={cn(
                "flex h-10 w-10 items-center justify-center rounded-l-xl text-lg leading-none text-slate-600 transition hover:bg-slate-50 hover:text-brand-700 disabled:opacity-30",
                focusRing,
              )}
            >
              −
            </button>
            <span
              className="w-9 text-center text-sm font-semibold tabular-nums text-slate-900"
              aria-live="polite"
            >
              {quantity}
            </span>
            <button
              type="button"
              aria-label="Tăng số lượng"
              onClick={() => onQuantityChange(Math.min(99, quantity + 1))}
              className={cn(
                "flex h-10 w-10 items-center justify-center rounded-r-xl text-slate-600 transition hover:bg-slate-50 hover:text-brand-700",
                focusRing,
              )}
            >
              <Icon name="plus" size={14} />
            </button>
          </div>
          <div className="text-right">
            <div className="text-xs text-slate-500">Tạm tính</div>
            <div className="text-base font-bold tabular-nums text-slate-900">
              {formatMoney(subtotal, sku.currency)}
            </div>
          </div>
        </div>

        <button
          type="button"
          disabled={!buyable || saving}
          onClick={() => onAddToCart(sku, quantity)}
          className={cn(
            buttonClass("primary", "lg", "w-full"),
            "disabled:cursor-not-allowed disabled:opacity-50",
          )}
        >
          <Icon name={added ? "check" : "cart"} size={18} />
          {saving
            ? "Đang thêm…"
            : added
              ? "Đã thêm vào giỏ"
              : "Thêm vào giỏ hàng"}
        </button>

        {blockedReason && (
          <p className="text-xs leading-5 text-slate-500">{blockedReason}</p>
        )}
      </div>
    </Card>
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
/* Khu vực đánh giá (phía dưới trang)                                   */
/* ------------------------------------------------------------------ */

function ReviewsSection({
  product,
  reviews,
  loading,
  average,
  distribution,
  onCreated,
}) {
  const PAGE = 5;
  const [filter, setFilter] = useState(0);
  const [visible, setVisible] = useState(PAGE);
  const [showForm, setShowForm] = useState(false);

  const filtered = filter
    ? reviews.filter((review) => review.rating === filter)
    : reviews;
  const shown = filtered.slice(0, visible);

  return (
    <section
      id="reviews"
      className="mt-14 scroll-mt-24 border-t border-slate-200 pt-10"
    >
      <SectionHeading
        title="Đánh giá từ khách hàng"
        description="Chỉ hiển thị đánh giá đã được duyệt."
        aside={
          <button
            type="button"
            onClick={() => setShowForm((value) => !value)}
            aria-expanded={showForm}
            className={buttonClass("secondary", "sm")}
          >
            <Icon name="star" size={14} />
            {showForm ? "Đóng form" : "Viết đánh giá"}
          </button>
        }
      />

      {showForm && (
        <Card className="mt-5 p-5">
          <ReviewForm product={product} onCreated={onCreated} />
        </Card>
      )}

      <div className="mt-6 grid gap-8 lg:grid-cols-[320px_minmax(0,1fr)]">
        {/* Tóm tắt điểm */}
        <Card className="self-start p-5">
          <div className="flex items-center gap-4">
            <div className="text-5xl font-extrabold tracking-tight text-slate-900">
              {average ? average.toFixed(1) : "—"}
            </div>
            <div>
              <Stars value={average || 0} size={18} />
              <div className="mt-1 text-xs text-slate-500">
                {reviews.length} đánh giá
              </div>
            </div>
          </div>
          <div className="mt-5 space-y-1" role="group" aria-label="Lọc theo số sao">
            {distribution.map(({ star, count }) => {
              const percent = reviews.length ? (count / reviews.length) * 100 : 0;
              const active = filter === star;
              return (
                <button
                  key={star}
                  type="button"
                  disabled={!count}
                  aria-pressed={active}
                  onClick={() => {
                    setFilter(active ? 0 : star);
                    setVisible(PAGE);
                  }}
                  className={cn(
                    "flex w-full items-center gap-2 rounded-lg px-2 py-1.5 text-xs transition",
                    active
                      ? "bg-brand-50 text-brand-800"
                      : "text-slate-500 hover:bg-slate-50 disabled:hover:bg-transparent",
                    "disabled:cursor-default disabled:opacity-60",
                    focusRing,
                  )}
                >
                  <span className="w-9 shrink-0 text-left font-medium">
                    {star} sao
                  </span>
                  <span className="h-1.5 flex-1 overflow-hidden rounded-full bg-slate-100">
                    <span
                      className="block h-full rounded-full bg-amber-400"
                      style={{ width: `${percent}%` }}
                    />
                  </span>
                  <span className="w-5 shrink-0 text-right tabular-nums">
                    {count}
                  </span>
                </button>
              );
            })}
          </div>
        </Card>

        {/* Danh sách */}
        <div className="min-w-0">
          {filter > 0 && (
            <div className="mb-3 flex items-center justify-between rounded-xl bg-slate-50 px-3 py-2 text-sm text-slate-600">
              <span>
                Đang xem <strong>{filter} sao</strong> ({filtered.length} đánh
                giá)
              </span>
              <button
                type="button"
                onClick={() => setFilter(0)}
                className={cn(
                  "rounded-md text-xs font-semibold text-brand-700 hover:text-brand-800",
                  focusRing,
                )}
              >
                Xem tất cả
              </button>
            </div>
          )}

          <div className="space-y-3">
            {shown.map((review) => (
              <article
                key={review.id}
                className="rounded-2xl border border-slate-200 bg-white p-5"
              >
                <div className="flex items-start justify-between gap-3">
                  <div className="flex items-center gap-2">
                    <Stars value={review.rating} />
                    <span className="text-xs font-semibold text-slate-700">
                      {review.rating}/5
                    </span>
                  </div>
                  <time className="shrink-0 text-xs text-slate-400">
                    {formatDateTime(review.createdAt)}
                  </time>
                </div>
                {review.title && (
                  <h3 className="mt-2.5 text-sm font-bold text-slate-900">
                    {review.title}
                  </h3>
                )}
                {review.body && (
                  <p className="mt-1 max-w-3xl text-sm leading-6 text-slate-600">
                    {review.body}
                  </p>
                )}
              </article>
            ))}

            {!loading && !filtered.length && (
              <EmptyState
                icon="star"
                title={filter ? `Chưa có đánh giá ${filter} sao` : "Chưa có đánh giá"}
                description={
                  filter
                    ? "Thử bỏ bộ lọc để xem các đánh giá khác."
                    : "Hãy là người đầu tiên chia sẻ cảm nhận về sản phẩm."
                }
              />
            )}
          </div>

          {filtered.length > visible && (
            <button
              type="button"
              onClick={() => setVisible((value) => value + PAGE)}
              className={cn(buttonClass("secondary", "md"), "mt-4 w-full")}
            >
              Xem thêm {Math.min(PAGE, filtered.length - visible)} đánh giá
            </button>
          )}
        </div>
      </div>
    </section>
  );
}

/* ------------------------------------------------------------------ */
/* Trang chính                                                         */
/* ------------------------------------------------------------------ */

export default function ProductDetailPage() {
  const params = useParams();
  const id = params?.id;
  const { session, hasRole } = useAuth();
  const [activeImage, setActiveImage] = useState("");
  const [reviewVersion, setReviewVersion] = useState(0);
  const [copied, setCopied] = useState(false);
  const [descExpanded, setDescExpanded] = useState(false);

  // SKU đang chọn + giỏ hàng
  const [selectedSkuId, setSelectedSkuId] = useState("");
  const [quantity, setQuantity] = useState(1);
  const [cartMessage, setCartMessage] = useState("");
  const [cartTone, setCartTone] = useState("info");
  const [cartSaving, setCartSaving] = useState(false);
  const [cartAdded, setCartAdded] = useState(false);
  const skuPanelRef = useRef(null);
  const addedTimer = useRef(null);

  useEffect(() => () => clearTimeout(addedTimer.current), []);

  const canCheckout = Boolean(session) && hasRole("CUSTOMER");

  const addToCart = async (sku, qty) => {
    if (!session) {
      setCartTone("info");
      setCartMessage("Vui lòng đăng nhập tài khoản khách hàng để thêm vào giỏ.");
      return;
    }
    if (!hasRole("CUSTOMER")) {
      setCartTone("info");
      setCartMessage(
        "Tài khoản hiện tại không có quyền mua hàng. Hãy dùng tài khoản CUSTOMER.",
      );
      return;
    }
    setCartSaving(true);
    setCartMessage("");
    try {
      await api.order.post("/cart/items", { skuId: sku.id, quantity: qty });
      setCartTone("success");
      setCartMessage(`Đã thêm ${qty} × ${sku.sellerSku} vào giỏ hàng.`);
      setCartAdded(true);
      clearTimeout(addedTimer.current);
      addedTimer.current = setTimeout(() => setCartAdded(false), 2500);
    } catch (error) {
      setCartTone("info");
      setCartMessage(error?.message || "Không thêm được vào giỏ hàng.");
    } finally {
      setCartSaving(false);
    }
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
          skus:
            skus.status === "fulfilled"
              ? await Promise.all(
                skus.value.map(async (sku) => {
                  try {
                    const specification = await api.product.get(
                      `/skus/${sku.id}/specifications`,
                    );
                    return {
                      ...sku,
                      attributes: specification.attributes || {},
                    };
                  } catch {
                    return { ...sku, attributes: {} };
                  }
                }),
              )
              : [],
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
        qs(`/reviews`, { productId: id, size: 50, sort: "createdAt,desc" }),
      ),
    [id, reviewVersion],
  );

  const sellerMap = useMemo(() => {
    const map = new Map();
    (sellers.data || []).forEach((seller) => map.set(seller.id, seller));
    return map;
  }, [sellers.data]);

  const sellerOffers = useMemo(
    () =>
      (detail.data?.listings || [])
        .map((listing) => {
          const seller = sellerMap.get(listing.sellerId) || null;
          const priceStats = getSkuPriceStats(listing.skus);
          return {
            listing,
            seller,
            displayName: sellerDisplayName(seller, listing.sellerId),
            sellerHref: "/sellers/" + listing.sellerId,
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
        }),
    [detail.data, sellerMap],
  );

  // Danh sách phẳng mọi SKU kèm nhà bán/listing của nó
  const skuEntries = useMemo(
    () =>
      sellerOffers.flatMap((offer) =>
        (offer.listing.skus || []).map((sku) => ({ sku, offer })),
      ),
    [sellerOffers],
  );

  // Tự chọn SKU mặc định: SKU mua được đầu tiên (nhà bán giá tốt nhất)
  useEffect(() => {
    if (!skuEntries.length) {
      if (selectedSkuId) setSelectedSkuId("");
      return;
    }
    if (skuEntries.some((entry) => entry.sku.id === selectedSkuId)) return;
    const pick =
      skuEntries.find(
        (entry) => entry.offer.isApproved && entry.sku.skuStatus === "ACTIVE",
      ) || skuEntries[0];
    setSelectedSkuId(pick.sku.id);
  }, [skuEntries, selectedSkuId]);

  const selectedEntry = useMemo(
    () => skuEntries.find((entry) => entry.sku.id === selectedSkuId) || null,
    [skuEntries, selectedSkuId],
  );

  const selectSku = (skuId, { scroll = false } = {}) => {
    if (skuId === selectedSkuId) return;
    setSelectedSkuId(skuId);
    setQuantity(1);
    setCartMessage("");
    setCartAdded(false);
    // Màn hình nhỏ: panel nằm bên dưới, cuộn tới để người dùng thấy thông số
    if (
      scroll &&
      typeof window !== "undefined" &&
      window.matchMedia("(max-width: 1023px)").matches
    ) {
      skuPanelRef.current?.scrollIntoView({
        behavior: "smooth",
        block: "start",
      });
    }
  };

  const mediaItems = useMemo(
    () =>
      (detail.data?.listings || []).flatMap((listing) => listing.media || []),
    [detail.data],
  );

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

  const approvedReviews = useMemo(
    () => reviews.data?.content || [],
    [reviews.data?.content],
  );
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
    ? sellerOffers.find(
      (offer) => offer.isApproved && Number.isFinite(offer.minPrice),
    )?.listing.id
    : null;
  const visibleSellers = sellerOffers.slice(0, 5);
  const hiddenSellerCount = sellerOffers.length - visibleSellers.length;
  const description = product.description || "";
  const longDescription = description.length > 480;

  const mobileBuyable =
    selectedEntry &&
    selectedEntry.offer.isApproved &&
    selectedEntry.sku.skuStatus === "ACTIVE";

  return (
    <div className="shop-container py-6 pb-28 lg:py-10 lg:pb-10">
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
        <div className="lg:sticky lg:top-24 lg:self-start">
          <Gallery
            items={mediaItems}
            active={activeImage}
            onChange={setActiveImage}
            name={product.name}
          />
        </div>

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
              <a
                href="#seller-offers"
                className={buttonClass("primary", "lg", "flex-1")}
              >
                <Icon name="store" size={18} />
                {multiSeller ? "Chọn nhà bán & phiên bản" : "Chọn phiên bản"}
              </a>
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
                        sellerOffers[0].seller?.verificationStatus ===
                        "VERIFIED"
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
        </div>
      </section>

      {/* ========================= NỘI DUNG ========================= */}
      <div className="mt-14 grid gap-10 lg:grid-cols-[minmax(0,1fr)_380px]">
        <div className="min-w-0 space-y-14">
          {/* Mô tả */}
          <section id="description" className="scroll-mt-24">
            <SectionHeading title="Mô tả sản phẩm" />
            <div className="relative mt-3 max-w-3xl">
              <p
                className={cn(
                  "whitespace-pre-line text-[15px] leading-7 text-slate-600",
                  longDescription && !descExpanded && "line-clamp-6",
                )}
              >
                {description ||
                  "Nhà bán chưa cung cấp mô tả chi tiết cho sản phẩm này."}
              </p>
              {longDescription && (
                <button
                  type="button"
                  onClick={() => setDescExpanded((value) => !value)}
                  aria-expanded={descExpanded}
                  className={cn(
                    "mt-2 inline-flex items-center gap-1 rounded-md text-sm font-semibold text-brand-700 hover:text-brand-800",
                    focusRing,
                  )}
                >
                  {descExpanded ? "Thu gọn" : "Xem thêm"}
                  <Icon
                    name="chevronDown"
                    size={14}
                    className={cn("transition", descExpanded && "rotate-180")}
                  />
                </button>
              )}
            </div>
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

          {/* Nhà bán & chào bán */}
          <section id="seller-offers" className="scroll-mt-24">
            <SectionHeading
              title="Chọn nhà bán & phiên bản"
              description="Bấm vào một phiên bản để xem thông số và thêm vào giỏ hàng."
              aside={
                <span className="shrink-0 text-sm font-semibold text-slate-500">
                  {sellerOffers.length} nhà bán
                </span>
              }
            />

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
                  const hasSelected = skus.some(
                    (sku) => sku.id === selectedSkuId,
                  );
                  return (
                    <Card
                      key={listing.id}
                      className={cn(
                        "overflow-hidden transition",
                        hasSelected &&
                        "border-brand-400 shadow-md ring-1 ring-brand-400/60",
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
                              <p className="line-clamp-2 text-sm leading-6 text-slate-600">
                                {listing.description}
                              </p>
                            )}

                            {skus.length > 0 && (
                              <div
                                role="radiogroup"
                                aria-label={`Phiên bản của ${displayName}`}
                                className="grid gap-2 sm:grid-cols-2"
                              >
                                {skus.map((sku) => {
                                  const selected = sku.id === selectedSkuId;
                                  const inactive =
                                    !isApproved || sku.skuStatus !== "ACTIVE";
                                  const hint = Object.values(sku.attributes || {})
                                    .slice(0, 3)
                                    .map(String)
                                    .join(" · ");
                                  return (
                                    <button
                                      key={sku.id}
                                      type="button"
                                      role="radio"
                                      aria-checked={selected}
                                      onClick={() =>
                                        selectSku(sku.id, { scroll: true })
                                      }
                                      className={cn(
                                        "flex min-w-0 flex-col gap-0.5 rounded-xl border bg-white px-3.5 py-2.5 text-left transition",
                                        selected
                                          ? "border-brand-500 bg-brand-50/60 ring-1 ring-brand-500"
                                          : "border-slate-200 hover:border-slate-300 hover:shadow-sm",
                                        inactive && !selected && "opacity-60",
                                        focusRing,
                                      )}
                                    >
                                      <span className="flex items-center justify-between gap-2">
                                        <span className="truncate text-sm font-semibold text-slate-900">
                                          {sku.sellerSku}
                                        </span>
                                        <span
                                          className={cn(
                                            "flex h-4 w-4 shrink-0 items-center justify-center rounded-full border",
                                            selected
                                              ? "border-brand-500 bg-brand-500 text-white"
                                              : "border-slate-300",
                                          )}
                                          aria-hidden="true"
                                        >
                                          {selected && (
                                            <Icon name="check" size={10} />
                                          )}
                                        </span>
                                      </span>
                                      <span className="text-sm font-bold text-brand-700">
                                        {formatMoney(sku.price, sku.currency)}
                                      </span>
                                      {hint && (
                                        <span className="truncate text-xs text-slate-500">
                                          {hint}
                                        </span>
                                      )}
                                      {inactive && (
                                        <span className="text-[11px] font-medium text-amber-700">
                                          {!isApproved
                                            ? "Listing chờ duyệt"
                                            : "Tạm ngừng bán"}
                                        </span>
                                      )}
                                    </button>
                                  );
                                })}
                              </div>
                            )}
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
        </div>

        {/* Cột phải (sticky): thông số SKU đang chọn + thêm vào giỏ */}
        <aside
          ref={skuPanelRef}
          aria-label="Thông số và mua phiên bản đang chọn"
          className="scroll-mt-24 space-y-4 lg:sticky lg:top-24 lg:max-h-[calc(100vh-7rem)] lg:self-start lg:overflow-y-auto lg:overscroll-contain"
        >
          <SelectedSkuPanel
            entry={selectedEntry}
            offers={sellerOffers}
            onSelect={(skuId) => selectSku(skuId)}
            quantity={quantity}
            onQuantityChange={setQuantity}
            onAddToCart={addToCart}
            saving={cartSaving}
            added={cartAdded}
            message={cartMessage}
            messageTone={cartTone}
            canCheckout={canCheckout}
            loginHref={loginHref}
          />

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

      {/* ======================= ĐÁNH GIÁ (bên dưới) ======================= */}
      <ReviewsSection
        product={product}
        reviews={approvedReviews}
        loading={reviews.loading}
        average={average}
        distribution={distribution}
        onCreated={() => setReviewVersion((value) => value + 1)}
      />

      {/* Thanh mua hàng cố định trên mobile */}
      {selectedEntry && (
        <div className="fixed inset-x-0 bottom-0 z-30 border-t border-slate-200 bg-white/95 px-4 pb-[max(0.75rem,env(safe-area-inset-bottom))] pt-3 shadow-[0_-8px_24px_-12px_rgba(15,23,42,0.25)] backdrop-blur lg:hidden">
          <div className="mx-auto flex max-w-xl items-center gap-3">
            <button
              type="button"
              onClick={() =>
                skuPanelRef.current?.scrollIntoView({
                  behavior: "smooth",
                  block: "start",
                })
              }
              className={cn("min-w-0 flex-1 rounded-lg text-left", focusRing)}
              aria-label="Xem thông số phiên bản đang chọn"
            >
              <div className="truncate text-xs text-slate-500">
                {selectedEntry.sku.sellerSku} · Xem thông số
              </div>
              <div className="truncate text-lg font-extrabold text-slate-900">
                {formatMoney(
                  selectedEntry.sku.price,
                  selectedEntry.sku.currency,
                )}
              </div>
            </button>
            <button
              type="button"
              disabled={!mobileBuyable || cartSaving}
              onClick={() => addToCart(selectedEntry.sku, quantity)}
              className={cn(
                buttonClass("primary", "lg"),
                "shrink-0 disabled:cursor-not-allowed disabled:opacity-50",
              )}
            >
              <Icon name={cartAdded ? "check" : "cart"} size={18} />
              {cartSaving ? "Đang thêm…" : cartAdded ? "Đã thêm" : "Thêm vào giỏ"}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
