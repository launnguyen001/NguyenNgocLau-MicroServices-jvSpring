"use client";

import { useState } from "react";
import Icon from "@/components/icons";
import { Alert, Badge, Button, Card, EmptyState, LoadingPanel, PageHeader, Select, StatusBadge } from "@/components/ui";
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
  const [reasons, setReasons] = useState({});
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState("");
  const selected = RESOURCES.find((item) => item.value === resource);
  const actualStatus = status === "PENDING" ? selected.pending : status;
  const list = useAsync(
    () => api.product.get(qs(`/admin/moderation/${resource}`, { status: actualStatus, page: 0, size: 100 })),
    [resource, actualStatus],
  );
  const counts = useAsync(() => api.product.get("/admin/moderation/pending-counts"), []);

  async function moderate(item, nextStatus) {
    const reason = reasons[item.id] || "";
    if (["REJECTED", "SUSPENDED"].includes(nextStatus) && !reason.trim()) {
      setNotice("Cần nhập lý do từ chối hoặc tạm ngưng trước khi thực hiện.");
      return;
    }
    setBusy(item.id);
    try {
      await api.product.patch(`/admin/moderation/${resource}/${item.id}`, {
        status: nextStatus,
        reason: ["REJECTED", "SUSPENDED"].includes(nextStatus) ? reason.trim() : null,
      });
      setNotice(`Đã ${nextStatus === "APPROVED" ? "duyệt" : "từ chối"} ${item.name || item.title || shortId(item.id)}.`);
      await list.reload();
      await counts.reload();
    } catch (error) {
      setNotice(error.message);
    } finally {
      setBusy("");
    }
  }

  return (
    <div>
      <PageHeader
        eyebrow="Catalog governance"
        title="Hàng chờ kiểm duyệt"
        description="Duyệt thương hiệu, danh mục, catalog product, seller listing và đánh giá. Mọi quyết định đều ghi nhận admin thực hiện, thời điểm và lý do từ chối."
        actions={<Button variant="secondary" onClick={() => { list.reload(); counts.reload(); }}><Icon name="refresh" size={15} /> Làm mới</Button>}
      />
      {notice && <Alert tone="info" className="mt-5" onClose={() => setNotice("")}>{notice}</Alert>}
      {list.error && <Alert tone="danger" className="mt-5">{list.error.message}</Alert>}
      {counts.error && <Alert tone="danger" className="mt-5">Không tải được số lượng chờ kiểm duyệt. Hãy khởi động lại Product Service để cập nhật API: {counts.error.message}</Alert>}
      <div className="mt-5 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div role="tablist" aria-label="Loại nội dung cần kiểm duyệt" className="flex min-w-0 gap-2 overflow-x-auto pb-1">
          {RESOURCES.map((item) => {
            const active = item.value === resource;
            const count = Number(counts.data?.[item.value] || 0);
            return (
              <button
                key={item.value}
                type="button"
                role="tab"
                aria-selected={active}
                onClick={() => { setResource(item.value); setStatus("PENDING"); }}
                className={`inline-flex shrink-0 items-center gap-2 rounded-xl border px-3.5 py-2.5 text-sm font-semibold transition ${active ? "border-brand-600 bg-brand-600 text-white shadow-sm" : "border-slate-200 bg-white text-slate-600 hover:border-brand-200 hover:bg-brand-50 hover:text-brand-700"}`}
              >
                {item.label}
                <span className={`min-w-6 rounded-full px-1.5 py-0.5 text-xs font-bold tabular-nums ${active ? "bg-white/20 text-white" : count ? "bg-rose-100 text-rose-700" : "bg-slate-100 text-slate-500"}`}>
                  {counts.loading && !counts.data ? "–" : count}
                </span>
              </button>
            );
          })}
        </div>
        <Select value={status} onChange={(event) => setStatus(event.target.value)}>
          <option value="PENDING">Chờ duyệt</option>
          <option value="REJECTED">Đã từ chối</option>
          <option value="APPROVED">Đã duyệt</option>
          {resource !== "reviews" && <option value="SUSPENDED">Tạm ngưng</option>}
          {resource === "listings" && <option value="PAUSED">Tạm dừng bởi seller</option>}
          {resource === "listings" && <option value="ARCHIVED">Đã lưu trữ</option>}
        </Select>
      </div>
      <Card className="mt-5 overflow-hidden">
        {list.loading ? <div className="p-5"><LoadingPanel label="Đang tải hàng chờ..." rows={4} /></div> :
          list.data?.length ? <div className="divide-y divide-slate-100">
            {list.data.map((item) => (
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
                {(item.status !== "APPROVED" || resource !== "reviews") && (
                  <div className="flex flex-col gap-2">
                    <textarea className="textarea min-h-16" placeholder="Lý do từ chối hoặc yêu cầu chỉnh sửa (bắt buộc)" value={reasons[item.id] || ""} onChange={(event) => setReasons((current) => ({ ...current, [item.id]: event.target.value }))} />
                    <div className="flex flex-wrap justify-end gap-2">
                      {item.status === "APPROVED" ? (
                        resource !== "reviews" && <Button size="sm" variant="danger" disabled={busy === item.id} onClick={() => moderate(item, "SUSPENDED")}>Tạm ngưng, yêu cầu chỉnh sửa</Button>
                      ) : <>
                        <Button size="sm" variant="danger" disabled={busy === item.id} onClick={() => moderate(item, "REJECTED")}>Từ chối</Button>
                        <Button size="sm" disabled={busy === item.id} onClick={() => moderate(item, "APPROVED")}>{item.status === "SUSPENDED" ? "Duyệt lại" : "Duyệt"}</Button>
                      </>}
                    </div>
                  </div>
                )}
              </div>
            ))}
          </div> : <div className="p-6"><EmptyState icon="shield" title="Không có bản ghi" description="Không có dữ liệu ở trạng thái đang chọn." /></div>}
      </Card>
    </div>
  );
}
