"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import { AdminTableSkeleton, NanoReveal } from "@/components/nano-loading";
import {
  Alert,
  Badge,
  Button,
  Card,
  EmptyState,
  LoadingPanel,
  Modal,
  PageHeader,
  Pagination,
  Select,
  StatCard,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { useSeller } from "@/lib/seller-context";
import { formatDateTime, formatNumber, shortId } from "@/lib/format";

const PAGE_SIZE = 10;

function Stars({ rating = 0, size = 14 }) {
  return (
    <span
      className="inline-flex items-center gap-0.5"
      aria-label={`${rating} trên 5 sao`}
    >
      {[1, 2, 3, 4, 5].map((value) => (
        <Icon
          key={value}
          name="star"
          size={size}
          className={
            value <= rating ? "fill-amber-400 text-amber-500" : "text-slate-300"
          }
        />
      ))}
    </span>
  );
}

function ReviewDetailModal({ review, open, onClose }) {
  const images = useAsync(
    () => api.product.get(`/reviews/${review.id}/images`),
    [review?.id, open],
    open && Boolean(review?.id),
  );

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={review?.title || "Chi tiết đánh giá"}
      description={
        review
          ? `${shortId(review.productId, 12)} · ${formatDateTime(
              review.createdAt,
            )}`
          : ""
      }
      size="lg"
      footer={
        <Button variant="secondary" onClick={onClose}>
          Đóng
        </Button>
      }
    >
      {review && (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center gap-2">
            <Stars rating={review.rating} size={16} />
            <Badge tone="green">APPROVED</Badge>
          </div>
          <p className="whitespace-pre-line text-sm leading-7 text-slate-600">
            {review.body || "Đánh giá không có nội dung."}
          </p>
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="rounded-xl bg-slate-50 p-3">
              <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                Khách hàng
              </div>
              <div className="mt-1 break-all font-mono text-xs text-slate-700">
                {review.customerId}
              </div>
            </div>
            <div className="rounded-xl bg-slate-50 p-3">
              <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                Đơn hàng
              </div>
              <div className="mt-1 break-all font-mono text-xs text-slate-700">
                {review.orderId}
              </div>
            </div>
            <div className="rounded-xl bg-slate-50 p-3">
              <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                Listing
              </div>
              <div className="mt-1 break-all font-mono text-xs text-slate-700">
                {review.listingId || "—"}
              </div>
            </div>
            <div className="rounded-xl bg-slate-50 p-3">
              <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                Cập nhật
              </div>
              <div className="mt-1 text-sm text-slate-700">
                {formatDateTime(review.updatedAt)}
              </div>
            </div>
          </div>

          <div>
            <div className="text-xs font-bold uppercase tracking-wide text-slate-500">
              Hình ảnh
            </div>
            {images.loading ? (
              <div className="mt-2">
                <LoadingPanel label="Đang tải ảnh…" rows={1} />
              </div>
            ) : images.data?.length ? (
              <div className="mt-2 grid grid-cols-2 gap-2 sm:grid-cols-3">
                {images.data.map((image) => (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img
                    key={image.id}
                    src={image.imageUrl}
                    alt={image.altText || "Ảnh đánh giá"}
                    className="aspect-square w-full rounded-xl object-cover ring-1 ring-slate-200"
                  />
                ))}
              </div>
            ) : (
              <p className="mt-1 text-sm text-slate-500">
                Không có ảnh đính kèm.
              </p>
            )}
          </div>
        </div>
      )}
    </Modal>
  );
}

export default function SellerReviewsPage() {
  const { seller } = useSeller();
  const sellerId = seller?.id;
  const [page, setPage] = useState(0);
  const [productId, setProductId] = useState("");
  const [search, setSearch] = useState("");
  const [detail, setDetail] = useState(null);

  const data = useAsync(
    async () => {
      const [listingsPage, productsPage, reviewsPage] = await Promise.all([
        api.product.get("/listings?size=200&sort=createdAt,desc"),
        api.product.get("/products?size=200&sort=name,asc"),
        api.product.get("/reviews?size=200&sort=createdAt,desc"),
      ]);
      const listings = (listingsPage?.content || []).filter(
        (item) => item.sellerId === sellerId,
      );
      const productIds = new Set(listings.map((item) => item.productId));
      const products = productsPage?.content || [];
      const productMap = new Map(products.map((item) => [item.id, item]));
      const reviews = (reviewsPage?.content || []).filter((review) =>
        productIds.has(review.productId),
      );
      const sellerProducts = products.filter((item) => productIds.has(item.id));
      return {
        listings,
        productIds,
        products: sellerProducts,
        productMap,
        reviews,
        truncated: Boolean(reviewsPage?.last === false),
      };
    },
    [sellerId],
    Boolean(sellerId),
  );

  const reviews = useMemo(() => data.data?.reviews || [], [data.data]);
  const sellerProducts = data.data?.products || [];
  const productMap = data.data?.productMap;

  const filtered = useMemo(() => {
    const needle = search.trim().toLowerCase();
    return reviews.filter((review) => {
      if (productId && review.productId !== productId) return false;
      if (!needle) return true;
      return `${review.title || ""} ${review.body || ""} ${review.customerId} ${
        productMap?.get(review.productId)?.name || ""
      }`
        .toLowerCase()
        .includes(needle);
    });
  }, [reviews, productId, search, productMap]);

  const summary = useMemo(() => {
    if (!filtered.length) {
      return { average: 0, fiveStars: 0 };
    }
    const total = filtered.reduce((sum, review) => sum + review.rating, 0);
    return {
      average: total / filtered.length,
      fiveStars: filtered.filter((review) => review.rating === 5).length,
    };
  }, [filtered]);

  const totalPages = Math.max(1, Math.ceil(filtered.length / PAGE_SIZE));
  const safePage = Math.min(page, totalPages - 1);
  const paged = filtered.slice(
    safePage * PAGE_SIZE,
    safePage * PAGE_SIZE + PAGE_SIZE,
  );

  if (!seller) return null;

  return (
    <div>
      <PageHeader
        eyebrow="Kinh doanh"
        title="Đánh giá của khách hàng"
        description={`Đánh giá gắn với sản phẩm đang có listing của ${seller.displayName}.`}
        actions={
          <Button variant="secondary" onClick={() => data.reload()}>
            <Icon name="refresh" size={16} />
            Làm mới
          </Button>
        }
      />

      <Alert tone="warning" className="mt-5" title="Giới hạn của API hiện tại">
        <code>GET /reviews</code> chỉ trả về đánh giá <code>APPROVED</code> và
        chỉ lọc được theo <code>productId</code>, không có tham số{" "}
        <code>sellerId</code>/<code>listingId</code>. Trang này tải tối đa 200
        đánh giá gần nhất rồi lọc theo sản phẩm của cửa hàng, nên số liệu có thể
        chưa đầy đủ khi hệ thống có nhiều đánh giá.
      </Alert>

      {data.error && (
        <Alert tone="danger" className="mt-5">
          {data.error.message}
        </Alert>
      )}

      <div className="mt-6 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard
          label="Đánh giá đã duyệt"
          value={formatNumber(filtered.length)}
          icon="star"
          tone="amber"
          trend={`${formatNumber(reviews.length)} đánh giá của cửa hàng`}
        />
        <StatCard
          label="Điểm trung bình"
          value={
            filtered.length ? summary.average.toFixed(1) : "—"
          }
          icon="sparkles"
          tone="brand"
          trend="Thang điểm 5"
        />
        <StatCard
          label="Đánh giá 5 sao"
          value={formatNumber(summary.fiveStars)}
          icon="check"
          tone="sky"
          trend={
            filtered.length
              ? `${Math.round((summary.fiveStars / filtered.length) * 100)}% tổng số`
              : "Chưa có dữ liệu"
          }
        />
        <StatCard
          label="Sản phẩm được đánh giá"
          value={formatNumber(
            new Set(filtered.map((review) => review.productId)).size,
          )}
          icon="box"
          tone="violet"
          trend={`${formatNumber(sellerProducts.length)} sản phẩm có listing`}
        />
      </div>

      <Card className="mt-6 overflow-hidden">
        <div className="grid gap-3 border-b border-slate-100 px-5 py-4 sm:grid-cols-[1fr_260px_auto] sm:items-center">
          <div className="relative">
            <Icon
              name="search"
              size={16}
              className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400"
            />
            <input
              value={search}
              onChange={(event) => {
                setSearch(event.target.value);
                setPage(0);
              }}
              className="input pl-9"
              placeholder="Lọc theo tiêu đề, nội dung, khách hàng…"
            />
          </div>
          <Select
            value={productId}
            onChange={(event) => {
              setProductId(event.target.value);
              setPage(0);
            }}
          >
            <option value="">Tất cả sản phẩm của cửa hàng</option>
            {sellerProducts.map((product) => (
              <option key={product.id} value={product.id}>
                {product.name}
              </option>
            ))}
          </Select>
          <div className="text-sm text-slate-500 sm:text-right">
            <span className="font-semibold text-slate-800">
              {formatNumber(filtered.length)}
            </span>{" "}
            / {formatNumber(reviews.length)}
          </div>
        </div>

        <NanoReveal
          loading={data.loading}
          className="p-5"
          label="Đang tải đánh giá…"
          skeleton={<AdminTableSkeleton rows={5} cols={5} compactBanner label="Đang tải đánh giá…" />}
        >
        {paged.length ? (
          <>
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Đánh giá</th>
                    <th>Sản phẩm</th>
                    <th>Khách hàng</th>
                    <th>Thời điểm</th>
                    <th className="text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {paged.map((review) => {
                    const product = productMap?.get(review.productId);
                    return (
                      <tr key={review.id}>
                        <td>
                          <Stars rating={review.rating} />
                          <div className="mt-1 max-w-sm truncate font-semibold text-slate-900">
                            {review.title || "(Không có tiêu đề)"}
                          </div>
                          <div className="mt-0.5 max-w-md truncate text-xs text-slate-400">
                            {review.body || "—"}
                          </div>
                        </td>
                        <td className="text-sm">
                          {product ? (
                            <Link
                              href={`/products/${review.productId}`}
                              target="_blank"
                              className="font-medium text-slate-700 hover:text-brand-700"
                            >
                              {product.name}
                            </Link>
                          ) : (
                            <span className="font-mono text-xs text-slate-400">
                              {shortId(review.productId, 8)}
                            </span>
                          )}
                        </td>
                        <td className="font-mono text-xs text-slate-500">
                          {shortId(review.customerId, 8)}
                        </td>
                        <td className="text-xs text-slate-500">
                          {formatDateTime(review.createdAt)}
                        </td>
                        <td>
                          <div className="flex justify-end">
                            <button
                              type="button"
                              className="btn btn-ghost btn-sm px-2"
                              onClick={() => setDetail(review)}
                              aria-label="Xem chi tiết đánh giá"
                            >
                              <Icon name="eye" size={15} />
                            </button>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
            <div className="-mx-5 -mb-5 border-t border-slate-100 px-5 py-4">
              <Pagination
                page={safePage}
                totalPages={totalPages}
                onPageChange={setPage}
              />
            </div>
          </>
        ) : (
          <div>
            <EmptyState
              icon="star"
              title={
                reviews.length
                  ? "Không khớp bộ lọc"
                  : "Cửa hàng chưa có đánh giá đã duyệt"
              }
              description={
                reviews.length
                  ? "Thử xoá từ khoá hoặc chọn sản phẩm khác."
                  : "Đánh giá mới ở trạng thái PENDING và chỉ hiển thị sau khi được duyệt."
              }
            />
          </div>
        )}
        </NanoReveal>
      </Card>

      <ReviewDetailModal
        review={detail}
        open={Boolean(detail)}
        onClose={() => setDetail(null)}
      />
    </div>
  );
}
