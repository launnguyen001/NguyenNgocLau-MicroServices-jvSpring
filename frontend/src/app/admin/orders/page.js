"use client";

import Link from "next/link";
import { useEffect, useMemo, useState } from "react";
import { AdminOrdersSkeleton, NanoReveal, SkeletonLine } from "@/components/nano-loading";
import { Alert, Button, Card, ConfirmModal, EmptyState, Modal, PageHeader, StatusBadge } from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatMoney, statusMeta } from "@/lib/format";

const FILTERS = [
  { value: "all", label: "Tất cả", match: () => true },
  { value: "action", label: "Cần chú ý", match: (s) => ["PROCESSING", "PENDING", "PACKING", "READY", "CANT_DELIVER", "FAILED"].includes(s) },
  { value: "processing", label: "Đang xử lý", match: (s) => ["PROCESSING", "PENDING", "CONFIRMED", "PACKING", "READY"].includes(s) },
  { value: "shipping", label: "Đang vận chuyển", match: (s) => ["PICKUP", "IN_TRANSIT"].includes(s) },
  { value: "done", label: "Hoàn tất", match: (s) => s === "COMPLETED" },
  { value: "closed", label: "Đóng/Hủy", match: (s) => ["CANCELLED", "CANT_DELIVER", "FAILED", "RETURN"].includes(s) },
];

function Stat({ label, value, tone = "slate" }) {
  const tones = { slate: "bg-white border-slate-200", amber: "bg-amber-50 border-amber-200", blue: "bg-sky-50 border-sky-200", green: "bg-emerald-50 border-emerald-200", rose: "bg-rose-50 border-rose-200" };
  return (
    <Card className={`p-4 ${tones[tone] || tones.slate}`}>
      <div className="text-xs font-medium text-slate-500">{label}</div>
      {value === null ? <SkeletonLine className="mt-2 h-8 w-16" /> : <div className="mt-1 text-2xl font-bold text-slate-900">{value}</div>}
    </Card>
  );
}

function Timeline({ entries }) {
  if (!entries?.length) return <p className="text-xs text-slate-500">Chưa có lịch sử trạng thái.</p>;
  return (
    <ol className="space-y-3">
      {entries.map((entry, index) => (
        <li key={index} className="relative pl-5">
          <span className="absolute left-0 top-1.5 h-2.5 w-2.5 rounded-full bg-brand-500 ring-4 ring-brand-50" />
          {index !== entries.length - 1 && <span className="absolute left-[4px] top-4 h-[calc(100%-2px)] w-px bg-slate-200" />}
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-xs font-semibold text-slate-900">{entry.fromStatus || "Bắt đầu"} → {entry.toStatus}</span>
            <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[10px] font-medium text-slate-600">{entry.actorType || "Hệ thống"}</span>
          </div>
          <div className="mt-0.5 text-[11px] text-slate-500">{formatDateTime(entry.createdAt)}{entry.eventType ? ` · ${entry.eventType}` : ""}</div>
          {entry.note && <p className="mt-1 text-xs leading-5 text-slate-600">{entry.note}</p>}
        </li>
      ))}
    </ol>
  );
}

export default function AdminOrdersPage() {
  const [page, setPage] = useState(0);
  const [filter, setFilter] = useState("all");
  const [keyword, setKeyword] = useState("");
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState(null);
  const [statusHistory, setStatusHistory] = useState({});
  const [openId, setOpenId] = useState(null);
  const [actionTarget, setActionTarget] = useState(null);
  const [cancelTarget, setCancelTarget] = useState(null);
  const [reasonCode, setReasonCode] = useState("");
  const [reasonDescription, setReasonDescription] = useState("");
  const [actionError, setActionError] = useState("");
  const orders = useAsync(() => api.order.get(qs("/orders/operations", { page, size: 50 })), [page]);
  const shipping = useAsync(() => api.shipping.get("/shipments/operations"), []);

  useEffect(() => {
    let cancelled = false;
    Promise.all((orders.data?.content || []).map(async (order) => {
      try { return [order.id, await api.order.get("/orders/" + order.id + "/status-history")]; }
      catch { return [order.id, []]; }
    })).then((entries) => { if (!cancelled) setStatusHistory(Object.fromEntries(entries)); });
    return () => { cancelled = true; };
  }, [orders.data]);

  const shipmentByOrder = useMemo(() => {
    const map = {};
    for (const s of (shipping.data || [])) map[s.orderId] = s;
    return map;
  }, [shipping.data]);

  const list = useMemo(() => orders.data?.content || [], [orders.data]);
  const visibleOrders = useMemo(() => {
    const q = keyword.trim().toLowerCase();
    const matcher = FILTERS.find((f) => f.value === filter) || FILTERS[0];
    return list.filter((order) => {
      if (!matcher.match(order.status)) return false;
      if (!q) return true;
      return [order.id, order.customerId, order.recipientName, order.recipientPhone,
        ...(order.items || []).flatMap((item) => [item.skuLabel, item.sellerId])]
        .filter(Boolean).join(" ").toLowerCase().includes(q);
    });
  }, [list, filter, keyword]);

  const counts = useMemo(() => {
    const c = { all: list.length, action: 0, processing: 0, shipping: 0, done: 0, closed: 0 };
    for (const o of list) for (const f of FILTERS) if (f.value !== "all" && f.match(o.status)) c[f.value] += 1;
    return c;
  }, [list]);

  function openAction(order, nextStatus, label) {
    setActionError("");
    if (nextStatus === "CANT_DELIVER") {
      setReasonCode("");
      setReasonDescription("");
      setCancelTarget({ order, nextStatus, label });
      return;
    }
    setActionTarget({ order, nextStatus, label });
  }

  async function submitAction() {
    if (!actionTarget) return;
    const { order, nextStatus } = actionTarget;
    setBusy(order.id);
    setNotice(null);
    try {
      await api.order.patch(`/orders/operations/admin/${order.id}/status`, { status: nextStatus, reasonCode: null, reasonDescription: null });
      setNotice({ tone: "success", message: nextStatus === "CONFIRMED" ? "Đã xác nhận đơn hàng." : nextStatus === "READY" ? "Đã đánh dấu sẵn sàng bàn giao." : "Đã cập nhật trạng thái đơn hàng." });
      setActionTarget(null);
      await Promise.all([orders.reload(), shipping.reload()]);
    } catch (error) {
      setNotice({ tone: "danger", message: error.message });
      throw error;
    } finally {
      setBusy("");
    }
  }

  async function submitCancel() {
    if (!cancelTarget) return;
    if (!reasonCode.trim() || !reasonDescription.trim()) {
      setActionError("Vui lòng nhập đầy đủ mã lý do và mô tả.");
      return;
    }
    const { order, nextStatus } = cancelTarget;
    setBusy(order.id);
    setNotice(null);
    setActionError("");
    try {
      await api.order.patch(`/orders/operations/admin/${order.id}/status`, { status: nextStatus, reasonCode: reasonCode.trim(), reasonDescription: reasonDescription.trim() });
      setNotice({ tone: "success", message: "Đã gửi yêu cầu hủy; Saga đang giải phóng reservation trước khi chốt trạng thái." });
      setCancelTarget(null);
      await Promise.all([orders.reload(), shipping.reload()]);
    } catch (error) {
      setNotice({ tone: "danger", message: error.message });
      setActionError(error.message);
    } finally {
      setBusy("");
    }
  }

  return (
    <div>
      <PageHeader
        eyebrow="Quản trị marketplace"
        title="Đơn hàng"
        description="Theo dõi toàn bộ đơn hàng trên hệ thống. Seller xử lý xác nhận/đóng gói; Admin giám sát, can thiệp khi cần và quản lý vận chuyển ở màn hình chuyên biệt."
        actions={<div className="flex gap-2"><Link href="/admin/shipments" className="btn btn-primary btn-sm">Quản lý vận chuyển</Link><Button variant="secondary" size="sm" onClick={() => { orders.reload(); shipping.reload(); }} loading={orders.loading || shipping.loading}>Làm mới</Button></div>}
      />
      {notice && <Alert tone={notice.tone} className="mt-5" onClose={() => setNotice(null)}>{notice.message}</Alert>}
      {(orders.error || shipping.error) && <Alert tone="danger" className="mt-5">{orders.error?.message || shipping.error?.message}</Alert>}

      <div className="mt-5 grid gap-3 sm:grid-cols-2 xl:grid-cols-5">
        <Stat label="Tổng đơn (trang)" value={orders.loading ? null : list.length} />
        <Stat label="Cần chú ý" value={orders.loading ? null : counts.action} tone="amber" />
        <Stat label="Đang vận chuyển" value={orders.loading ? null : counts.shipping} tone="blue" />
        <Stat label="Hoàn tất" value={orders.loading ? null : counts.done} tone="green" />
        <Stat label="Tổng bản ghi" value={orders.loading ? null : (orders.data?.totalElements ?? "—")} />
      </div>

      <Card className="mt-5 p-4">
        <div className="flex flex-col gap-3 xl:flex-row xl:items-center xl:justify-between">
          <div className="flex flex-wrap gap-2">
            {FILTERS.map((f) => (
              <button key={f.value} type="button" onClick={() => { setFilter(f.value); }}
                className={`inline-flex items-center gap-2 rounded-full border px-3 py-2 text-sm font-medium transition ${filter === f.value ? "border-slate-900 bg-slate-900 text-white" : "border-slate-200 bg-white text-slate-600 hover:bg-slate-50"}`}>
                <span>{f.label}</span>
                <span className={`rounded-full px-1.5 py-0.5 text-[10px] font-bold ${filter === f.value ? "bg-white/20 text-white" : "bg-slate-100 text-slate-600"}`}>{counts[f.value] ?? 0}</span>
              </button>
            ))}
          </div>
          <div className="w-full xl:w-96">
            <input className="input" value={keyword} onChange={(e) => setKeyword(e.target.value)} placeholder="Tìm mã đơn, khách hàng, SKU, seller, SĐT..." />
          </div>
        </div>
      </Card>

      <div className="mt-5">
        <NanoReveal loading={orders.loading} label="Đang tải đơn hàng…" skeleton={<AdminOrdersSkeleton rows={3} label="Đang tải danh sách đơn hàng…" />}>
          {visibleOrders.length ? (
            <div className="space-y-4">
              {visibleOrders.map((order) => {
                const shipment = shipmentByOrder[order.id];
                const history = statusHistory[order.id] || [];
                const open = openId === order.id;
                return (
                  <Card key={order.id} className="overflow-hidden">
                    <div className="border-b border-slate-100 px-5 py-4">
                      <div className="flex flex-col gap-3 lg:flex-row lg:items-start lg:justify-between">
                        <div className="min-w-0">
                          <div className="flex flex-wrap items-center gap-2">
                            <h2 className="text-base font-bold text-slate-900">Đơn #{order.id.slice(0, 8).toUpperCase()}</h2>
                            <StatusBadge status={order.status} />
                            {shipment?.status && <span className="inline-flex items-center rounded-full bg-slate-100 px-2.5 py-1 text-[11px] font-semibold text-slate-700">Vận chuyển: {statusMeta(shipment.status).label}</span>}
                          </div>
                          <div className="mt-1 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-500">
                            <span>{formatDateTime(order.createdAt)}</span>
                            <span>Khách: <span className="font-mono text-slate-600">{order.customerId}</span></span>
                            <span className="font-mono text-slate-400">{order.id}</span>
                          </div>
                        </div>
                        <div className="text-left lg:text-right">
                          <div className="text-xs text-slate-500">Giá trị đơn</div>
                          <div className="text-lg font-bold text-slate-900">{formatMoney(order.subtotal, order.currency)}</div>
                          <div className="text-xs text-slate-500">+ ship {formatMoney(order.shippingFee, "VND")}</div>
                        </div>
                      </div>
                    </div>

                    <div className="grid gap-0 xl:grid-cols-[minmax(0,1.5fr)_minmax(320px,1fr)]">
                      <div className="border-b border-slate-100 p-5 xl:border-b-0 xl:border-r">
                        <h3 className="text-sm font-semibold text-slate-900">Sản phẩm</h3>
                        <div className="mt-3 divide-y divide-slate-100">
                          {(order.items || []).map((item) => (
                            <div key={item.id} className="flex items-start justify-between gap-4 py-3 first:pt-0 last:pb-0">
                              <div className="min-w-0">
                                <div className="text-sm font-medium text-slate-900">{item.skuLabel} <span className="text-slate-400">× {item.quantity}</span></div>
                                <div className="mt-1 text-xs text-slate-500">Seller: <span className="font-mono">{item.sellerId?.slice(0, 8)}</span></div>
                              </div>
                              <div className="text-sm font-semibold text-slate-900">{formatMoney(Number(item.unitPrice) * item.quantity, item.currency)}</div>
                            </div>
                          ))}
                        </div>
                        <div className="mt-4 grid gap-2 text-xs text-slate-600 sm:grid-cols-2">
                          <div className="rounded-lg bg-slate-50 p-3"><span className="font-semibold text-slate-800">Người nhận: </span>{order.recipientName} · {order.recipientPhone}</div>
                          <div className="rounded-lg bg-slate-50 p-3"><span className="font-semibold text-slate-800">Địa chỉ: </span>{[order.addressLine1, order.ward, order.district, order.city].filter(Boolean).join(", ") || "—"}</div>
                        </div>
                      </div>

                      <div className="p-5">
                        <h3 className="text-sm font-semibold text-slate-900">Quản trị</h3>
                        <div className="mt-3 flex flex-wrap gap-2">
                          {order.status === "PENDING" && <>
                            <Button size="sm" loading={busy === order.id && actionTarget?.order?.id === order.id} onClick={() => openAction(order, "CONFIRMED", "Xác nhận đơn")}>Xác nhận đơn</Button>
                            <Button variant="danger" size="sm" disabled={busy === order.id} onClick={() => openAction(order, "CANT_DELIVER", "Hủy đơn")}>Hủy đơn</Button>
                          </>}
                          {order.status === "PACKING" && <Button size="sm" loading={busy === order.id && actionTarget?.order?.id === order.id} onClick={() => openAction(order, "READY", "Sẵn sàng bàn giao")}>Sẵn sàng bàn giao</Button>}
                          {["CONFIRMED", "PACKING", "READY"].includes(order.status) && order.status !== "PENDING" && <Button variant="danger" size="sm" disabled={busy === order.id} onClick={() => openAction(order, "CANT_DELIVER", "Hủy trước bàn giao")}>Hủy trước bàn giao</Button>}
                          {shipment && <Link href="/admin/shipments" className="btn btn-secondary btn-sm">Mở vận chuyển</Link>}
                          <Button variant="secondary" size="sm" onClick={() => setOpenId(open ? null : order.id)}>{open ? "Ẩn lịch sử" : "Lịch sử"}</Button>
                        </div>

                        <div className="mt-4 rounded-xl border border-slate-200 p-3">
                          <div className="flex items-center justify-between gap-2">
                            <span className="text-xs font-semibold text-slate-800">Vận chuyển</span>
                            {shipment?.status ? <StatusBadge status={shipment.status} /> : <span className="text-[11px] text-slate-500">Chưa có shipment</span>}
                          </div>
                          {shipment ? (
                            <div className="mt-2 space-y-1 text-xs text-slate-600">
                              <div>Shipment: <span className="font-mono">{shipment.id?.slice(0, 8)}</span></div>
                              <div>Seller: <span className="font-mono">{shipment.sellerId?.slice(0, 8)}</span></div>
                              {shipment.carrierOrderCode && <div>Mã đối tác: <span className="font-mono font-medium text-slate-800">{shipment.carrierOrderCode}</span></div>}
                              {shipment.failureReasonDescription && <div className="mt-2 rounded-lg bg-rose-50 px-2 py-1.5 text-rose-700">{shipment.failureReasonCode ? `${shipment.failureReasonCode}: ` : ""}{shipment.failureReasonDescription}</div>}
                              <div>Cập nhật: {formatDateTime(shipment.updatedAt)}</div>
                            </div>
                          ) : (
                            <p className="mt-2 text-xs leading-5 text-slate-500">Chưa có shipment. Shipment được tạo khi seller xác nhận đơn.</p>
                          )}
                        </div>
                        <div className="mt-3 text-xs text-slate-500">Tổng thu: <b className="text-slate-800">{formatMoney(Number(order.subtotal || 0) + Number(order.shippingFee || 0), order.currency || "VND")}</b></div>
                      </div>
                    </div>

                    {open && (
                      <div className="border-t border-slate-100 bg-slate-50/60 px-5 py-4">
                        <h3 className="text-sm font-semibold text-slate-900">Lịch sử trạng thái</h3>
                        <div className="mt-4"><Timeline entries={history} /></div>
                      </div>
                    )}
                  </Card>
                );
              })}
            </div>
          ) : (
            <Card className="p-6"><EmptyState title="Không có đơn phù hợp" description="Thử thay đổi bộ lọc hoặc từ khóa tìm kiếm." /></Card>
          )}
        </NanoReveal>
      </div>

      <div className="mt-5 flex items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white px-4 py-3 text-sm">
        <span className="text-slate-500">Trang {page + 1} / {Math.max(orders.data?.totalPages || 1, 1)} · {orders.data?.totalElements ?? 0} đơn</span>
        <div className="flex gap-2">
          <button className="btn btn-secondary btn-sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Trước</button>
          <button className="btn btn-secondary btn-sm" disabled={!orders.data || page + 1 >= orders.data.totalPages} onClick={() => setPage((p) => p + 1)}>Sau</button>
        </div>
      </div>

      <ConfirmModal
        open={!!actionTarget}
        onClose={() => { if (busy) return; setActionTarget(null); setActionError(""); }}
        onConfirm={submitAction}
        title={actionTarget?.label || "Xác nhận thao tác"}
        description={actionTarget ? `Xác nhận "${actionTarget.label.toLowerCase()}" cho đơn #${actionTarget.order.id.slice(0, 8).toUpperCase()}? Hệ thống sẽ cập nhật trạng thái và tồn kho tương ứng.` : ""}
        confirmLabel={actionTarget?.label || "Xác nhận"}
        tone="primary"
      />

      <Modal
        open={!!cancelTarget}
        onClose={() => { if (busy) return; setCancelTarget(null); setActionError(""); }}
        title={cancelTarget?.label || "Hủy đơn"}
        description={cancelTarget ? `Đơn #${cancelTarget.order.id.slice(0, 8).toUpperCase()} · Cần nhập lý do để lưu vết xử lý.` : ""}
        size="md"
        footer={<>
          <Button variant="secondary" onClick={() => setCancelTarget(null)} disabled={!!busy}>Quay lại</Button>
          <Button variant="danger" onClick={submitCancel} loading={!!busy} disabled={!reasonCode.trim() || !reasonDescription.trim()}>Xác nhận hủy</Button>
        </>}
      >
        {actionError && <Alert tone="danger" className="mb-3">{actionError}</Alert>}
        <div className="space-y-3">
          <label className="block text-sm font-medium text-slate-700">Mã lý do <span className="text-rose-600">*</span>
            <input className="input mt-1" value={reasonCode} onChange={(e) => setReasonCode(e.target.value)} maxLength={80} placeholder="Ví dụ: ADMIN_POLICY" />
          </label>
          <label className="block text-sm font-medium text-slate-700">Mô tả lý do <span className="text-rose-600">*</span>
            <textarea className="input mt-1 min-h-24" value={reasonDescription} onChange={(e) => setReasonDescription(e.target.value)} maxLength={2000} placeholder="Mô tả ngắn gọn lý do hủy đơn..." />
          </label>
        </div>
      </Modal>
    </div>
  );
}
