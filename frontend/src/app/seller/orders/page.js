"use client";

import { useEffect, useMemo, useState } from "react";
import { Alert, Button, Card, ConfirmModal, EmptyState, Modal, PageHeader, StatusBadge } from "@/components/ui";
import { AdminOrdersSkeleton, NanoReveal, SkeletonLine } from "@/components/nano-loading";
import { useAsync } from "@/lib/hooks";
import { useSeller } from "@/lib/seller-context";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatMoney, statusMeta } from "@/lib/format";

const FILTERS = [
  { value: "all", label: "Tất cả", match: () => true },
  { value: "action", label: "Cần xử lý", match: (s) => ["PENDING", "CONFIRMED", "PACKING"].includes(s) },
  { value: "ready", label: "Chờ bàn giao", match: (s) => s === "READY" },
  { value: "shipping", label: "Đang vận chuyển", match: (s) => ["PICKUP", "IN_TRANSIT"].includes(s) },
  { value: "done", label: "Hoàn tất", match: (s) => s === "COMPLETED" },
  { value: "issue", label: "Có vấn đề", match: (s) => ["CANT_DELIVER", "CANCELLED", "FAILED", "RETURN"].includes(s) },
];

function nextAction(status) {
  if (status === "PENDING") return { label: "Xác nhận đơn", next: "CONFIRMED", variant: "primary" };
  if (status === "CONFIRMED") return { label: "Bắt đầu đóng gói", next: "PACKING", variant: "primary" };
  if (status === "PACKING") return { label: "Sẵn sàng bàn giao", next: "READY", variant: "primary" };
  return null;
}

function hint(status) {
  const map = {
    PROCESSING: "Đơn đang được hệ thống xử lý checkout.",
    PENDING: "Khách đã đặt hàng. Hãy xác nhận để bắt đầu xử lý.",
    CONFIRMED: "Bạn đã xác nhận. Khi bắt đầu chuẩn bị hàng, chuyển sang đóng gói.",
    PACKING: "Đơn đang được đóng gói. Sau khi hoàn tất, đánh dấu sẵn sàng bàn giao.",
    READY: "Đơn đã sẵn sàng. Admin sẽ tiếp nhận và cập nhật vận chuyển.",
    PICKUP: "Admin/đơn vị vận chuyển đã tiếp nhận hàng.",
    IN_TRANSIT: "Đơn đang được vận chuyển đến khách.",
    COMPLETED: "Đơn đã giao thành công.",
    CANT_DELIVER: "Đơn gặp sự cố giao/hủy. Kiểm tra lý do và lịch sử.",
    CANCELLED: "Đơn đã bị hủy.",
    FAILED: "Checkout thất bại.",
    RETURN: "Đơn đã được hoàn trả.",
  };
  return map[status] || "Theo dõi trạng thái đơn hàng.";
}

function Stat({ label, value, tone = "slate" }) {
  const tones = {
    slate: "bg-white border-slate-200",
    amber: "bg-amber-50 border-amber-200",
    blue: "bg-sky-50 border-sky-200",
    green: "bg-emerald-50 border-emerald-200",
    rose: "bg-rose-50 border-rose-200",
  };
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

export default function SellerOrdersPage() {
  const { seller } = useSeller();
  const [busy, setBusy] = useState("");
  const [confirmingOrderId, setConfirmingOrderId] = useState("");
  const [confirmingSince, setConfirmingSince] = useState(0);
  const [notice, setNotice] = useState(null);
  const [statusHistory, setStatusHistory] = useState({});
  const [filter, setFilter] = useState("all");
  const [keyword, setKeyword] = useState("");
  const [openId, setOpenId] = useState(null);
  const [actionTarget, setActionTarget] = useState(null); // {order,nextStatus,label}
  const [cancelTarget, setCancelTarget] = useState(null);
  const [reasonCode, setReasonCode] = useState("");
  const [reasonDescription, setReasonDescription] = useState("");
  const [actionError, setActionError] = useState("");

  const orders = useAsync(
    () => api.order.get(qs("/orders/operations", { sellerId: seller?.id, page: 0, size: 100 })),
    [seller?.id],
    Boolean(seller?.id),
  );
  const shipping = useAsync(
    () => api.shipping.get("/shipments/operations"),
    [seller?.id],
    Boolean(seller?.id),
  );

  useEffect(() => {
    let cancelled = false;
    Promise.all((orders.data?.content || []).map(async (order) => {
      try { return [order.id, await api.order.get("/orders/" + order.id + "/status-history")]; }
      catch { return [order.id, []]; }
    })).then((entries) => { if (!cancelled) setStatusHistory(Object.fromEntries(entries)); });
    return () => { cancelled = true; };
  }, [orders.data]);

  // Seller confirmation is asynchronous: the API acknowledges the Saga command before
  // Product commits reservations and Order transitions from PENDING to CONFIRMED.
  useEffect(() => {
    if (!confirmingOrderId) return undefined;
    let cancelled = false;
    const timer = window.setInterval(async () => {
      try {
        const [freshOrders, freshShipments] = await Promise.all([
          api.order.get(qs("/orders/operations", { sellerId: seller?.id, page: 0, size: 100 })),
          api.shipping.get("/shipments/operations"),
        ]);
        orders.setData(freshOrders);
        shipping.setData(freshShipments);
      } catch { /* Keep polling; the next refresh may recover. */ }
      if (cancelled) return;
      const current = (orders.data?.content || []).find((item) => item.id === confirmingOrderId);
      const shipmentCreated = (shipping.data || []).some((item) => item.orderId === confirmingOrderId);
      if (current && current.status !== "PENDING"
          && (current.status !== "CONFIRMED" || shipmentCreated)) {
        setConfirmingOrderId("");
        setConfirmingSince(0);
        setNotice({ tone: current.status === "CONFIRMED" ? "success" : "danger",
          message: current.status === "CONFIRMED"
            ? "Đơn đã được xác nhận và shipment đã xuất hiện trong hệ thống vận chuyển."
            : `Trạng thái đơn đã thay đổi thành ${current.status}.` });
      } else if (confirmingSince && Date.now() - confirmingSince >= 60000) {
        setConfirmingOrderId("");
        setConfirmingSince(0);
        setNotice({ tone: "warning", message: "Chưa hoàn tất đồng bộ xác nhận đơn và shipment sau 60 giây. Hãy làm mới, kiểm tra Kafka/Saga trước khi thử lại." });
      }
    }, 3000);
    return () => { cancelled = true; window.clearInterval(timer); };
  }, [confirmingOrderId, confirmingSince, orders.data, orders.setData, seller?.id, shipping.data, shipping.setData]);

  const shipmentByOrder = useMemo(() => {
    const map = {};
    for (const s of (shipping.data || [])) {
      if (s.sellerId === seller?.id) map[s.orderId] = s;
    }
    return map;
  }, [shipping.data, seller?.id]);

  const list = useMemo(() => orders.data?.content || [], [orders.data]);

  const visibleOrders = useMemo(() => {
    const q = keyword.trim().toLowerCase();
    const matcher = FILTERS.find((f) => f.value === filter) || FILTERS[0];
    return list.filter((order) => {
      if (!matcher.match(order.status)) return false;
      if (!q) return true;
      return [order.id, order.customerId, order.deliveryAddress?.recipientName,
        order.deliveryAddress?.recipientPhone, ...(order.items || []).map((item) => item.skuLabel)]
        .filter(Boolean).join(" ").toLowerCase().includes(q);
    });
  }, [list, filter, keyword]);

  const counts = useMemo(() => {
    const c = { all: list.length, action: 0, ready: 0, shipping: 0, done: 0, issue: 0 };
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
      await api.order.patch(`/orders/operations/${order.id}/status`, { status: nextStatus, reasonCode: null, reasonDescription: null });
      if (nextStatus === "CONFIRMED") { setConfirmingOrderId(order.id); setConfirmingSince(Date.now()); }
      setNotice({ tone: "success", message: nextStatus === "CONFIRMED" ? "Đã gửi yêu cầu xác nhận. Hệ thống đang commit reservation; trạng thái sẽ tự cập nhật." : nextStatus === "PACKING" ? "Đơn đã chuyển sang đang đóng gói." : nextStatus === "READY" ? "Đã báo sẵn sàng bàn giao. Admin sẽ xử lý vận chuyển." : "Đã cập nhật trạng thái đơn hàng." });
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
      await api.order.patch(`/orders/operations/${order.id}/status`, { status: nextStatus, reasonCode: reasonCode.trim(), reasonDescription: reasonDescription.trim() });
      setNotice({ tone: "success", message: "Đã gửi yêu cầu hủy; hệ thống đang giải phóng reservation trước khi chốt trạng thái." });
      setCancelTarget(null);
      await Promise.all([orders.reload(), shipping.reload()]);
    } catch (error) {
      setNotice({ tone: "danger", message: error.message });
      setActionError(error.message);
    } finally {
      setBusy("");
    }
  }

  if (!seller) return null;

  return (
    <div>
      <PageHeader
        eyebrow="Vận hành nhà bán"
        title="Đơn hàng"
        description="Xử lý đơn theo luồng rõ ràng: xác nhận, đóng gói, bàn giao. Theo dõi vận chuyển và lịch sử trạng thái ngay trên từng đơn."
        actions={<Button variant="secondary" onClick={() => { orders.reload(); shipping.reload(); }} loading={orders.loading || shipping.loading}>Làm mới</Button>}
      />

      {notice && <Alert tone={notice.tone} className="mt-5" onClose={() => setNotice(null)}>{notice.message}</Alert>}
      {(orders.error || shipping.error) && <Alert tone="danger" className="mt-5">{orders.error?.message || shipping.error?.message}</Alert>}

      <div className="mt-5 grid gap-3 sm:grid-cols-2 xl:grid-cols-5">
        <Stat label="Tổng đơn" value={orders.loading ? null : (orders.data?.totalElements ?? list.length)} />
        <Stat label="Cần xử lý" value={orders.loading ? null : counts.action} tone="amber" />
        <Stat label="Chờ bàn giao" value={orders.loading ? null : counts.ready} tone="blue" />
        <Stat label="Đang vận chuyển" value={orders.loading ? null : counts.shipping} tone="blue" />
        <Stat label="Có vấn đề" value={orders.loading ? null : counts.issue} tone="rose" />
      </div>

      <Card className="mt-5 p-4">
        <div className="flex flex-col gap-3 xl:flex-row xl:items-center xl:justify-between">
          <div className="flex flex-wrap gap-2">
            {FILTERS.map((f) => (
              <button key={f.value} type="button" onClick={() => setFilter(f.value)}
                className={`inline-flex items-center gap-2 rounded-full border px-3 py-2 text-sm font-medium transition ${filter === f.value ? "border-slate-900 bg-slate-900 text-white" : "border-slate-200 bg-white text-slate-600 hover:bg-slate-50"}`}>
                <span>{f.label}</span>
                <span className={`rounded-full px-1.5 py-0.5 text-[10px] font-bold ${filter === f.value ? "bg-white/20 text-white" : "bg-slate-100 text-slate-600"}`}>{counts[f.value] ?? 0}</span>
              </button>
            ))}
          </div>
          <div className="w-full xl:w-80">
            <input className="input" value={keyword} onChange={(e) => setKeyword(e.target.value)} placeholder="Tìm mã đơn, khách, SKU, SĐT..." />
          </div>
        </div>
      </Card>

      <div className="mt-5">
        <NanoReveal loading={orders.loading} label="Đang tải đơn hàng…" skeleton={<AdminOrdersSkeleton rows={3} label="Đang tải đơn hàng…" />}>
          {visibleOrders.length ? (
            <div className="space-y-4">
              {visibleOrders.map((order) => {
                const shipment = shipmentByOrder[order.id];
                const history = statusHistory[order.id] || [];
                const action = nextAction(order.status);
                const open = openId === order.id;
                const addr = order.deliveryAddress || {};
                return (
                  <Card key={order.id} className="overflow-hidden">
                    <div className="border-b border-slate-100 px-5 py-4">
                      <div className="flex flex-col gap-3 lg:flex-row lg:items-start lg:justify-between">
                        <div>
                          <div className="flex flex-wrap items-center gap-2">
                            <h2 className="text-base font-bold text-slate-900">Đơn #{order.id.slice(0, 8).toUpperCase()}</h2>
                            <StatusBadge status={order.status} />
                            {shipment?.status && <span className="inline-flex items-center rounded-full bg-slate-100 px-2.5 py-1 text-[11px] font-semibold text-slate-700">Vận chuyển: {statusMeta(shipment.status).label}</span>}
                          </div>
                          <div className="mt-1 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-500">
                            <span>Tạo lúc {formatDateTime(order.createdAt)}</span>
                            <span>Khách: <span className="font-mono text-slate-600">{order.customerId?.slice(0, 8)}</span></span>
                            <span>{order.items?.length || 0} sản phẩm</span>
                          </div>
                          <p className="mt-2 text-sm text-slate-600">{hint(order.status)}</p>
                        </div>
                        <div className="rounded-xl bg-slate-50 px-4 py-3 text-left lg:text-right">
                          <div className="text-xs text-slate-500">Giá trị phần hàng của shop</div>
                          <div className="text-lg font-bold text-slate-900">{formatMoney(order.sellerSubtotal, order.currency)}</div>
                        </div>
                      </div>
                    </div>

                    <div className="grid gap-0 xl:grid-cols-[minmax(0,1.5fr)_minmax(320px,1fr)]">
                      <div className="border-b border-slate-100 p-5 xl:border-b-0 xl:border-r">
                        <h3 className="text-sm font-semibold text-slate-900">Sản phẩm trong đơn</h3>
                        <div className="mt-3 divide-y divide-slate-100">
                          {(order.items || []).map((item) => (
                            <div key={item.id} className="flex items-start justify-between gap-4 py-3 first:pt-0 last:pb-0">
                              <div className="min-w-0">
                                <div className="text-sm font-medium text-slate-900">{item.skuLabel}</div>
                                <div className="mt-1 text-xs text-slate-500">SKU: <span className="font-mono">{item.skuId?.slice(0, 8)}</span> · SL: {item.quantity}</div>
                              </div>
                              <div className="text-sm font-semibold text-slate-900">{formatMoney(Number(item.unitPrice) * item.quantity, item.currency)}</div>
                            </div>
                          ))}
                        </div>
                        <div className="mt-4 rounded-xl border border-slate-200 bg-slate-50 p-3">
                          <div className="text-xs font-semibold text-slate-800">Địa chỉ giao hàng</div>
                          <div className="mt-1 text-sm text-slate-700">{addr.recipientName || "—"} · {addr.recipientPhone || "—"}</div>
                          <div className="mt-1 text-xs leading-5 text-slate-500">{[addr.addressLine1, addr.addressLine2, addr.ward, addr.district, addr.city].filter(Boolean).join(", ") || "—"}</div>
                        </div>
                      </div>

                      <div className="p-5">
                        <h3 className="text-sm font-semibold text-slate-900">Thao tác xử lý</h3>
                        <div className="mt-3 flex flex-wrap gap-2">
                          {action && <Button size="sm" disabled={!!confirmingOrderId && confirmingOrderId !== order.id} loading={busy === order.id || confirmingOrderId === order.id} onClick={() => openAction(order, action.next, action.label)}>{confirmingOrderId === order.id ? "Đang xác nhận…" : action.label}</Button>}
                          {order.status === "PENDING" && <Button variant="secondary" size="sm" disabled={busy === order.id} onClick={() => openAction(order, "CANT_DELIVER", "Từ chối đơn")}>Từ chối</Button>}
                          {["CONFIRMED", "PACKING", "READY"].includes(order.status) && <Button variant="danger" size="sm" disabled={busy === order.id} onClick={() => openAction(order, "CANT_DELIVER", "Hủy đơn")}>Hủy đơn</Button>}
                          <Button variant="secondary" size="sm" onClick={() => setOpenId(open ? null : order.id)}>{open ? "Ẩn lịch sử" : "Lịch sử trạng thái"}</Button>
                        </div>

                        <div className="mt-4 rounded-xl border border-slate-200 p-3">
                          <div className="flex items-center justify-between gap-2">
                            <span className="text-xs font-semibold text-slate-800">Vận chuyển</span>
                            {shipment?.status ? <StatusBadge status={shipment.status} /> : <span className="text-[11px] text-slate-500">Chưa có shipment</span>}
                          </div>
                          {shipment ? (
                            <div className="mt-2 space-y-1 text-xs text-slate-600">
                              <div>Mã vận đơn nội bộ: <span className="font-mono">{shipment.id?.slice(0, 8)}</span></div>
                              {shipment.carrierOrderCode && <div>Mã vận đơn đối tác: <span className="font-mono font-medium text-slate-800">{shipment.carrierOrderCode}</span></div>}
                              <div>Cập nhật: {formatDateTime(shipment.updatedAt)}</div>
                              {shipment.failureReasonDescription && <div className="mt-2 rounded-lg bg-rose-50 px-2 py-1.5 text-rose-700">{shipment.failureReasonCode ? `${shipment.failureReasonCode}: ` : ""}{shipment.failureReasonDescription}</div>}
                            </div>
                          ) : (
                            <p className="mt-2 text-xs leading-5 text-slate-500">Shipment sẽ xuất hiện sau khi đơn được xác nhận. Admin sẽ cập nhật các mốc vận chuyển.</p>
                          )}
                        </div>

                        <p className="mt-3 text-xs leading-5 text-slate-500">Ghi chú: Seller chỉ xử lý đến bước sẵn sàng bàn giao. Các mốc tiếp nhận/đang giao/đã giao do Admin cập nhật.</p>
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

      <ConfirmModal
        open={!!actionTarget}
        onClose={() => { if (busy) return; setActionTarget(null); setActionError(""); }}
        onConfirm={submitAction}
        title={actionTarget?.label || "Xác nhận thao tác"}
        description={actionTarget ? `Xác nhận "${actionTarget.label.toLowerCase()}" cho đơn #${actionTarget.order.id.slice(0, 8).toUpperCase()}? Thao tác sẽ cập nhật trạng thái và tồn kho liên quan.` : ""}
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
            <input className="input mt-1" value={reasonCode} onChange={(e) => setReasonCode(e.target.value)} maxLength={80} placeholder="Ví dụ: SELLER_OUT_OF_STOCK" />
          </label>
          <label className="block text-sm font-medium text-slate-700">Mô tả lý do <span className="text-rose-600">*</span>
            <textarea className="input mt-1 min-h-24" value={reasonDescription} onChange={(e) => setReasonDescription(e.target.value)} maxLength={2000} placeholder="Mô tả ngắn gọn lý do từ chối/hủy đơn..." />
          </label>
          <p className="text-xs leading-5 text-slate-500">Lý do sẽ được lưu vào lịch sử xử lý đơn và dùng cho đối soát vận hành.</p>
        </div>
      </Modal>
    </div>
  );
}
