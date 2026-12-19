"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import { Alert, Button, Card, EmptyState, PageHeader, StatusBadge } from "@/components/ui";
import { AdminTableSkeleton, NanoReveal } from "@/components/nano-loading";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatDateTime, formatMoney } from "@/lib/format";

const FILTERS = [
  ["ALL", "Tất cả"],
  ["AWAITING_SELLER", "Chờ Seller"],
  ["READY_FOR_HANDOVER", "Chờ Admin tiếp nhận"],
  ["PICKED_UP", "Đã tiếp nhận"],
  ["IN_TRANSIT", "Đang vận chuyển"],
  ["DELIVERED", "Đã giao"],
  ["CANT_DELIVER", "Không thể giao"],
  ["CANCELLED", "Đã hủy"],
];

const KNOWN_STATUSES = new Set([
  "AWAITING_SELLER", "READY_FOR_HANDOVER", "PICKED_UP", "IN_TRANSIT",
  "DELIVERED", "CANT_DELIVER", "CANCELLED",
]);

const NEXT_ACTIONS = {
  READY_FOR_HANDOVER: [{ status: "PICKED_UP", label: "Xác nhận đã tiếp nhận", tone: "primary" }, { status: "CANT_DELIVER", label: "Không thể giao", tone: "danger" }],
  PICKED_UP: [{ status: "IN_TRANSIT", label: "Bắt đầu vận chuyển", tone: "primary" }, { status: "CANT_DELIVER", label: "Không thể giao", tone: "danger" }],
  IN_TRANSIT: [{ status: "DELIVERED", label: "Xác nhận đã giao", tone: "primary" }, { status: "CANT_DELIVER", label: "Không thể giao", tone: "danger" }],
  AWAITING_SELLER: [{ status: "CANT_DELIVER", label: "Không thể giao", tone: "danger" }],
};

function shortId(value) {
  return value ? value.slice(0, 8).toUpperCase() : "—";
}

export default function AdminShipmentsPage() {
  const [filter, setFilter] = useState("ALL");
  const [keyword, setKeyword] = useState("");
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState(null);
  const [failureTarget, setFailureTarget] = useState(null);
  const [reasonCode, setReasonCode] = useState("");
  const [reasonDescription, setReasonDescription] = useState("");
  const [note, setNote] = useState("");
  const shipping = useAsync(() => api.shipping.get("/shipments/operations"), []);

  const rows = useMemo(() => {
    const q = keyword.trim().toLowerCase();
    return (shipping.data || []).filter(item => {
      if (filter !== "ALL" && item.status !== filter) return false;
      return !q || [item.orderId, item.id, item.sellerId, item.provider, item.failureReasonCode, item.failureReasonDescription]
        .filter(Boolean).join(" ").toLowerCase().includes(q);
    });
  }, [shipping.data, filter, keyword]);

  const counts = useMemo(() => (shipping.data || []).reduce((acc, item) => {
    acc.total += 1;
    acc[item.status] = (acc[item.status] || 0) + 1;
    return acc;
  }, { total: 0 }), [shipping.data]);

  async function applyStatus(item, status, failure = null) {
    setBusy(item.orderId);
    setNotice(null);
    try {
      await api.shipping.patch(`/shipments/operations/${item.orderId}/status`, {
        status,
        reasonCode: failure?.reasonCode?.trim() || null,
        reasonDescription: failure?.reasonDescription?.trim() || null,
        note: failure?.note?.trim() || "Cập nhật bởi Admin trên trang quản lý vận chuyển",
      });
      setFailureTarget(null);
      setReasonCode("");
      setReasonDescription("");
      setNote("");
      setNotice({ tone: "success", message: status === "CANT_DELIVER"
        ? "Đã ghi nhận CANT_DELIVER. Order Service sẽ xử lý release/restock tồn kho."
        : `Đã cập nhật shipment sang ${status}.` });
      await shipping.reload();
    } catch (error) {
      setNotice({ tone: "danger", message: error.message });
    } finally {
      setBusy("");
    }
  }

  function requestStatus(item, action) {
    if (action.status === "CANT_DELIVER") {
      setFailureTarget(item);
      setReasonCode("");
      setReasonDescription("");
      setNote("");
      return;
    }
    if (!window.confirm(`Xác nhận chuyển shipment của đơn #${shortId(item.orderId)} sang ${action.status}?`)) return;
    applyStatus(item, action.status);
  }

  return (
    <div>
      <PageHeader eyebrow="Vận hành · Shipping Service" title="Quản lý vận chuyển"
        description="Admin thay thế đơn vị vận chuyển trong việc xác nhận tiếp nhận, đang vận chuyển, giao thành công hoặc không thể giao. GHN chỉ được sử dụng để lấy báo giá."
        actions={<Button variant="secondary" onClick={() => shipping.reload()} loading={shipping.loading}><Icon name="refresh" size={15}/> Làm mới</Button>} />
      {notice && <Alert tone={notice.tone} className="mt-5" onClose={() => setNotice(null)}>{notice.message}</Alert>}
      {shipping.error && <Alert tone="danger" className="mt-5">{shipping.error.message}</Alert>}

      <div className="mt-5 grid gap-3 grid-cols-2 lg:grid-cols-6">
        {[
          ["Tổng shipment", counts.total],
          ["Chờ Seller", counts.AWAITING_SELLER || 0],
          ["Chờ tiếp nhận", counts.READY_FOR_HANDOVER || 0],
          ["Đã tiếp nhận", counts.PICKED_UP || 0],
          ["Đang vận chuyển", counts.IN_TRANSIT || 0],
          ["Không thể giao", counts.CANT_DELIVER || 0],
        ].map(([label, value]) => <Card key={label} className="p-4"><div className="text-xs text-slate-500">{label}</div><div className="mt-1 text-2xl font-bold text-slate-900">{shipping.loading ? "—" : value}</div></Card>)}
      </div>

      <Card className="mt-5 overflow-hidden">
        <div className="border-b border-slate-100 p-4">
          <div className="flex flex-col gap-3 lg:flex-row">
            <input className="input min-w-0 flex-1" value={keyword} onChange={e => setKeyword(e.target.value)} placeholder="Tìm mã đơn, shipment, seller, lý do..." />
            <div className="flex flex-wrap gap-2">
              {FILTERS.map(([value, label]) => <button key={value} type="button" onClick={() => setFilter(value)}
                className={`rounded-full border px-3 py-2 text-xs font-semibold transition ${filter === value ? "border-slate-900 bg-slate-900 text-white" : "border-slate-200 text-slate-600 hover:bg-slate-50"}`}>{label}</button>)}
            </div>
          </div>
        </div>
        <NanoReveal loading={shipping.loading} className="p-4" label="Đang tải danh sách shipment..."
          skeleton={<AdminTableSkeleton rows={4} cols={5} compactBanner label="Đang tải shipment..." />}>
          {rows.length ? <div className="divide-y divide-slate-100">
            {rows.map(item => <article key={item.id} className="py-4 first:pt-1 last:pb-1">
              <div className="flex flex-col gap-3 xl:flex-row xl:items-center xl:justify-between">
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <b className="text-sm text-slate-900">Đơn #{shortId(item.orderId)}</b>
                    <StatusBadge status={item.status}/>
                    <span className="text-xs text-slate-400">Shipment #{shortId(item.id)}</span>
                  </div>
                  <div className="mt-2 grid gap-x-6 gap-y-1 text-xs text-slate-500 sm:grid-cols-2">
                    <span>Seller: <b className="text-slate-700">{item.sellerId}</b></span>
                    <span>Phí vận chuyển: <b className="text-slate-700">{formatMoney(item.shippingFee, "VND")}</b></span>
                    <span>Tạo lúc: {formatDateTime(item.createdAt)}</span>
                    <span>Cập nhật: {formatDateTime(item.updatedAt)}</span>
                  </div>
                  {item.failureReasonDescription && <div className="mt-2 rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-800"><b>{item.failureReasonCode || "CANT_DELIVER"}:</b> {item.failureReasonDescription}</div>}
                </div>
                <div className="flex flex-wrap gap-2 xl:max-w-[440px] xl:justify-end">
                  {(NEXT_ACTIONS[item.status] || []).map(action => <Button key={action.status} size="sm" variant={action.tone === "danger" ? "danger" : "primary"}
                    disabled={busy === item.orderId} loading={busy === item.orderId}
                    onClick={() => requestStatus(item, action)}>{action.label}</Button>)}
                  {!KNOWN_STATUSES.has(item.status) && <span className="rounded-lg bg-amber-50 px-3 py-2 text-xs font-medium text-amber-800">Trạng thái cũ/chưa được hỗ trợ. Cần đối soát dữ liệu trước khi cập nhật.</span>}
                  <Link href="/admin/orders" className="btn btn-secondary btn-sm">Chi tiết đơn</Link>
                </div>
              </div>
            </article>)}
          </div> : <EmptyState title={shipping.data?.length ? "Không có shipment phù hợp" : "Chưa có shipment"}
            description={shipping.data?.length ? "Thử bộ lọc hoặc từ khóa khác." : "Shipment sẽ xuất hiện sau khi Seller xác nhận đơn hàng."}/>}
        </NanoReveal>
      </Card>

      {failureTarget && <div className="fixed inset-0 z-[90] flex items-center justify-center bg-slate-950/50 p-4">
        <Card className="w-full max-w-lg p-5 shadow-2xl">
          <div className="flex items-start justify-between gap-3">
            <div><h2 className="text-lg font-bold text-slate-900">Xác nhận không thể giao</h2><p className="mt-1 text-xs text-slate-500">Đơn #{shortId(failureTarget.orderId)} · CANT_DELIVER là trạng thái cuối.</p></div>
            <button className="btn btn-ghost btn-sm" onClick={() => setFailureTarget(null)} aria-label="Đóng">✕</button>
          </div>
          <div className="mt-4 space-y-3">
            <label className="block text-sm font-medium text-slate-700">Mã lý do <span className="text-rose-600">*</span><input className="input mt-1" value={reasonCode} onChange={e => setReasonCode(e.target.value)} maxLength={80} placeholder="Ví dụ: CUSTOMER_UNREACHABLE"/></label>
            <label className="block text-sm font-medium text-slate-700">Mô tả lý do <span className="text-rose-600">*</span><textarea className="input mt-1 min-h-24" value={reasonDescription} onChange={e => setReasonDescription(e.target.value)} maxLength={2000} placeholder="Mô tả tình huống không thể giao hàng..."/></label>
            <label className="block text-sm font-medium text-slate-700">Ghi chú nội bộ<textarea className="input mt-1 min-h-20" value={note} onChange={e => setNote(e.target.value)} maxLength={1000} placeholder="Thông tin bổ sung (không bắt buộc)"/></label>
          </div>
          <div className="mt-5 flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setFailureTarget(null)}>Quay lại</Button>
            <Button variant="danger" loading={busy === failureTarget.orderId} disabled={!reasonCode.trim() || !reasonDescription.trim() || busy === failureTarget.orderId}
              onClick={() => applyStatus(failureTarget, "CANT_DELIVER", { reasonCode, reasonDescription, note })}>Xác nhận CANT_DELIVER</Button>
          </div>
        </Card>
      </div>}
    </div>
  );
}
