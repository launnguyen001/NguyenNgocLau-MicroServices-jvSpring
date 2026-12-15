"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import { AdminTableSkeleton, NanoReveal } from "@/components/nano-loading";
import {
  Alert,
  Button,
  Card,
  EmptyState,
  LoadingPanel,
  Modal,
  PageHeader,
  Pagination,
  Select,
  StatusBadge,
} from "@/components/ui";
import ModerationRowActions from "@/components/admin/moderation-row-actions";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatNumber, shortId } from "@/lib/format";

const SIZE = 10;

function Stars({ rating = 0 }) {
  return (
    <span className="inline-flex items-center gap-0.5" aria-label={`${rating} trên 5 sao`}>
      {[1, 2, 3, 4, 5].map((value) => (
        <Icon
          key={value}
          name="star"
          size={14}
          className={value <= rating ? "fill-amber-400 text-amber-500" : "text-slate-300"}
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
          ? `${review.productId} · ${formatDateTime(review.createdAt)}`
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
            <Stars rating={review.rating} />
            <StatusBadge status={review.status} />
          </div>
          <p className="whitespace-pre-line text-sm leading-7 text-slate-600">
            {review.body || "Đánh giá không có nội dung."}
          </p>
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="rounded-xl bg-slate-50 p-3">
              <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                Customer
              </div>
              <div className="mt-1 break-all font-mono text-xs text-slate-700">
                {review.customerId}
              </div>
            </div>
            <div className="rounded-xl bg-slate-50 p-3">
              <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                Order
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
              <p className="mt-1 text-sm text-slate-500">Không có ảnh đính kèm.</p>
            )}
          </div>
        </div>
      )}
    </Modal>
  );
}

export default function AdminReviewsPage() {
  const [page, setPage] = useState(0);
  const [productId, setProductId] = useState("");
  const [status, setStatus] = useState("PENDING");
  const [detail, setDetail] = useState(null);

  const products = useAsync(
    () => api.product.get("/products?size=200&sort=name,asc"),
    [],
  );

  const productMap = useMemo(() => {
    const map = new Map();
    (products.data?.content || []).forEach((item) => map.set(item.id, item));
    return map;
  }, [products.data]);

  const list = useAsync(
    () =>
      api.product.get(
        qs("/admin/moderation/reviews", {
          page,
          size: 100,
          status,
        }),
      ),
    [page, status],
  );
  const visibleReviews = (list.data || []).filter((review) => !productId || review.productId === productId);

  return (
    <div>
      <PageHeader
        eyebrow="Vận hành"
        title="Đánh giá"
        description="Kiểm duyệt đánh giá trực tiếp trong danh sách. Mở chi tiết để xem nội dung và ảnh trước khi quyết định."
        actions={
          <Button variant="secondary" onClick={() => list.reload()}>
            <Icon name="refresh" size={16} />
            Làm mới
          </Button>
        }
      />

      {list.error && (
        <Alert tone="danger" className="mt-5">
          {list.error.message}
        </Alert>
      )}
      {products.error && (
        <Alert tone="warning" className="mt-5">
          Không tải được danh sách sản phẩm: {products.error.message}
        </Alert>
      )}

      <Card className="mt-6 overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4">
          <div className="flex flex-wrap items-center gap-2">
            <Icon name="filter" size={16} className="text-slate-400" />
            <Select
              value={productId}
              onChange={(event) => {
                setProductId(event.target.value);
                setPage(0);
              }}
              className="w-full max-w-sm"
            >
              <option value="">Tất cả sản phẩm</option>
              {(products.data?.content || []).map((product) => (
                <option key={product.id} value={product.id}>
                  {product.name}
                </option>
              ))}
            </Select>
            <Select value={status} onChange={(event) => { setStatus(event.target.value); setPage(0); }} className="w-full max-w-48" aria-label="Lọc trạng thái đánh giá">
              <option value="PENDING">Chờ duyệt</option>
              <option value="REJECTED">Đã từ chối</option>
              <option value="APPROVED">Đã duyệt</option>
            </Select>
          </div>
          <div className="text-sm text-slate-500">
            Đang hiển thị{" "}
            <span className="font-semibold text-slate-800">
              {formatNumber(visibleReviews.length)}
            </span>{" "}
            đánh giá
          </div>
        </div>

        <NanoReveal
          loading={list.loading}
          className="p-5"
          label="Đang tải đánh giá…"
          skeleton={<AdminTableSkeleton rows={6} cols={7} compactBanner label="Đang tải đánh giá…" />}
        >
        {visibleReviews.length ? (
          <>
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Đánh giá</th>
                    <th>Sản phẩm</th>
                    <th>Khách hàng</th>
                    <th>Order</th>
                    <th>Thời điểm</th>
                    <th>Trạng thái</th>
                    <th className="text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {visibleReviews.map((review) => {
                    const product = productMap.get(review.productId);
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
                        <td className="font-mono text-xs text-slate-500">
                          {shortId(review.orderId, 8)}
                        </td>
                        <td className="text-xs text-slate-500">
                          {formatDateTime(review.createdAt)}
                        </td>
                        <td><StatusBadge status={review.status} /></td>
                        <td>
                          <div className="flex flex-wrap justify-end gap-1.5">
                            <ModerationRowActions resource="reviews" item={{ id: review.id, title: review.title, status: review.status }} onUpdated={list.reload} />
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
                page={page}
                totalPages={list.data.length === 100 ? page + 2 : page + 1}
                onPageChange={setPage}
              />
            </div>
          </>
        ) : (
          <div>
            <EmptyState
              icon="star"
              title={status === "PENDING" ? "Không có đánh giá đang chờ" : "Không có đánh giá"}
              description="Thử chọn trạng thái khác hoặc bỏ lọc sản phẩm."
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
