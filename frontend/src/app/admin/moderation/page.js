"use client";

import { useState } from "react";
import Icon from "@/components/icons";
import { AdminModerationSkeleton, NanoReveal } from "@/components/nano-loading";
import { Alert, Badge, Button, Card, EmptyState, PageHeader, Select, StatusBadge } from "@/components/ui";
import ModerationRowActions from "@/components/admin/moderation-row-actions";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, shortId } from "@/lib/format";

const RESOURCES = [
  { value: "brands", label: "Thương hiệu", pending: "PENDING_REVIEW" },
  { value: "categories", label: "Danh mục", pending: "PENDING_REVIEW" },
  { value: "products", label: "Catalog Product", pending: "PENDING_REVIEW" },
  { value: "listings", label: "Seller Listing", pending: "PENDING_REVIEW" },
  { value: "reviews", label: "Đánh giá", pending: "PENDING" },
];

export default function AdminModerationPage() {
  const [resource, setResource] = useState("brands");
  const [status, setStatus] = useState("PENDING");
  const [query, setQuery] = useState("");
  const selected = RESOURCES.find((item) => item.value === resource);
  const actualStatus = status === "PENDING" ? selected.pending : status;
  const list = useAsync(
    () => api.product.get(qs(`/admin/moderation/${resource}`, { status: actualStatus, page: 0, size: 100 })),
    [resource, actualStatus],
  );
  const counts = useAsync(() => api.product.get("/admin/moderation/pending-counts"), []);

  return (
    <div>
      <PageHeader
        eyebrow="Catalog governance"
        title="Hàng chờ kiểm duyệt"
        description="Duyệt thương hiệu, danh mục, catalog product, seller listing và đánh giá. Mọi quyết định đều ghi nhận admin thực hiện, thời điểm và lý do từ chối."
        actions={<Button variant="secondary" loading={list.loading || counts.loading} onClick={() => { list.reload(); counts.reload(); }}>{!(list.loading || counts.loading) && <Icon name="refresh" size={15} />} Làm mới</Button>}
      />
      {list.error && <Alert tone="danger" className="mt-5">{list.error.message}</Alert>}
      {counts.error && <Alert tone="danger" className="mt-5">Không tải được số lượng chờ kiểm duyệt. Hãy khởi động lại Product Service để cập nhật API: {counts.error.message}</Alert>}
      <div className="mt-5">
        <div role="tablist" aria-label="Loại nội dung cần kiểm duyệt" className="grid grid-cols-2 gap-2 md:grid-cols-5">
          {RESOURCES.map((item) => {
            const active = item.value === resource;
            const count = Number(counts.data?.[item.value] || 0);
            return (
              <button
                key={item.value}
                type="button"
                role="tab"
                aria-selected={active}
                onClick={() => { setResource(item.value); setStatus("PENDING"); setQuery(""); }}
                className={`flex min-w-0 items-center justify-between gap-2 rounded-xl border px-3.5 py-3 text-sm font-semibold transition ${active ? "border-brand-600 bg-brand-600 text-white shadow-sm" : "border-slate-200 bg-white text-slate-600 hover:border-brand-200 hover:bg-brand-50 hover:text-brand-700"}`}
              >
                <span className="truncate">{item.label}</span>
                <span className={`min-w-6 rounded-full px-1.5 py-0.5 text-center text-xs font-bold tabular-nums ${active ? "bg-white/20 text-white" : count ? "bg-rose-100 text-rose-700" : "bg-slate-100 text-slate-500"}`}>
                  {counts.loading && !counts.data ? <span className="inline-block h-3 w-5 animate-pulse rounded bg-current opacity-30" /> : count}
                </span>
              </button>
            );
          })}
        </div>
      </div>

      <Card className="mt-4 p-4 sm:p-5">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-end lg:justify-between">
          <div className="min-w-0 flex-1">
            <label htmlFor="moderation-search" className="mb-1.5 block text-sm font-medium text-slate-700">
              Tìm kiếm trong {selected?.label?.toLowerCase() || "danh sách"}
            </label>
            <div className="relative">
              <Icon name="search" size={16} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
              <input
                id="moderation-search"
                value={query}
                onChange={(event) => setQuery(event.target.value)}
                className="input pl-9"
                placeholder="Tìm theo tên, mô tả, slug, ID, seller..."
              />
            </div>
          </div>
          <div className="w-full lg:w-72">
            <label htmlFor="moderation-status" className="mb-1.5 block text-sm font-medium text-slate-700">
              Trạng thái
            </label>
            <Select id="moderation-status" value={status} onChange={(event) => setStatus(event.target.value)}>
              <option value="PENDING">Chờ duyệt</option>
              <option value="REJECTED">Đã từ chối</option>
              <option value="APPROVED">Đã duyệt</option>
              {resource !== "reviews" && <option value="SUSPENDED">Tạm ngưng</option>}
              {resource === "listings" && <option value="PAUSED">Tạm dừng bởi seller</option>}
              {resource === "listings" && <option value="ARCHIVED">Đã lưu trữ</option>}
            </Select>
          </div>
        </div>
      </Card>
      <Card className="mt-5 overflow-hidden">
        <NanoReveal
          loading={list.loading}
          className="p-5"
          label="Đang tải hàng chờ kiểm duyệt…"
          skeleton={<AdminModerationSkeleton />}
        >
        {
          (() => {
            const items = Array.isArray(list.data) ? list.data : [];
            const needle = query.trim().toLowerCase();
            const filtered = !needle ? items : items.filter((item) => {
              const haystack = [
                item.name, item.title, item.description, item.body, item.slug,
                item.id, item.productId, item.sellerId, item.customerId, item.reason, item.status,
              ].filter(Boolean).join(" ").toLowerCase();
              return haystack.includes(needle);
            });
            if (!filtered.length) {
              return <div className="p-2"><EmptyState icon="shield" title={items.length ? "Không tìm thấy kết quả" : "Không có bản ghi"} description={items.length ? "Thử từ khóa khác hoặc đổi trạng thái lọc." : "Không có dữ liệu ở trạng thái đang chọn."} /></div>;
            }
            return <div className="-m-5 divide-y divide-slate-100">
            {filtered.map((item) => (
              <div key={item.id} className="grid gap-4 p-5 lg:grid-cols-[minmax(0,1fr)_minmax(280px,0.8fr)]">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <h2 className="font-semibold text-slate-900">{item.name || item.title || "Đánh giá"}</h2>
                    <StatusBadge status={item.status} />
                    {item.rating ? <Badge tone="amber">{item.rating}/5 sao</Badge> : null}
                  </div>
                  <p className="mt-1 break-words text-sm text-slate-600">{item.description || item.body || item.slug || "—"}</p>
                  <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-400">
                    <span>ID: {shortId(item.id, 12)}</span>
                    <span>Tạo lúc: {formatDateTime(item.createdAt)}</span>
                    {item.productId && <span>Product: {shortId(item.productId, 12)}</span>}
                    {item.sellerId && <span>Seller: {shortId(item.sellerId, 12)}</span>}
                    {item.customerId && <span>Customer: {shortId(item.customerId, 12)}</span>}
                  </div>
                  {item.reason && <p className="mt-2 text-xs text-rose-600">Lý do: {item.reason}</p>}
                </div>
                <ModerationRowActions
                  resource={resource}
                  item={{ id: item.id, name: item.name, title: item.title, status: item.status }}
                  onUpdated={() => Promise.all([list.reload(), counts.reload()])}
                />
              </div>
            ))}
          </div>;
          })()}
        </NanoReveal>
      </Card>
    </div>
  );
}
