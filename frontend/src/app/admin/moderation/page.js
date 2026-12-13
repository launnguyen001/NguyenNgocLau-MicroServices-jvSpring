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

  async function moderate(item, nextStatus) {
    const reason = reasons[item.id] || "";
    if (nextStatus === "REJECTED" && !reason.trim()) {
      setNotice("Cần nhập lý do từ chối trước khi thực hiện.");
      return;
    }
    setBusy(item.id);
    try {
      await api.product.patch(`/admin/moderation/${resource}/${item.id}`, {
        status: nextStatus,
        reason: nextStatus === "REJECTED" ? reason.trim() : null,
      });
      setNotice(`Đã ${nextStatus === "APPROVED" ? "duyệt" : "từ chối"} ${item.name || item.title || shortId(item.id)}.`);
      await list.reload();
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
        actions={<Button variant="secondary" onClick={() => list.reload()}><Icon name="refresh" size={15} /> Làm mới</Button>}
      />
      {notice && <Alert tone="info" className="mt-5" onClose={() => setNotice("")}>{notice}</Alert>}
      {list.error && <Alert tone="danger" className="mt-5">{list.error.message}</Alert>}
      <div className="mt-5 flex flex-wrap gap-3">
        <Select value={resource} onChange={(event) => { setResource(event.target.value); setStatus("PENDING"); }}>
          {RESOURCES.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
        </Select>
        <Select value={status} onChange={(event) => setStatus(event.target.value)}>
          <option value="PENDING">Chờ duyệt</option>
          <option value="REJECTED">Đã từ chối</option>
          <option value="APPROVED">Đã duyệt</option>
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
                {item.status !== "APPROVED" && (
                  <div className="flex flex-col gap-2">
                    <textarea className="textarea min-h-16" placeholder="Lý do từ chối (bắt buộc nếu từ chối)" value={reasons[item.id] || ""} onChange={(event) => setReasons((current) => ({ ...current, [item.id]: event.target.value }))} />
                    <div className="flex flex-wrap justify-end gap-2">
                      <Button size="sm" variant="danger" disabled={busy === item.id} onClick={() => moderate(item, "REJECTED")}>Từ chối</Button>
                      <Button size="sm" disabled={busy === item.id} onClick={() => moderate(item, "APPROVED")}>Duyệt</Button>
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
