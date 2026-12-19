"use client";

import { useEffect, useMemo, useState } from "react";
import { AdminOrdersSkeleton, AdminTableSkeleton, NanoReveal, SkeletonLine } from "@/components/nano-loading";
import { Alert, Button, Card, EmptyState, PageHeader, StatusBadge } from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { useSeller } from "@/lib/seller-context";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatMoney } from "@/lib/format";

const FILTERS = [
  { value: "", label: "Tất cả trạng thái" },
  { value: "PROCESSING", label: "Đang xử lý checkout" },
  { value: "PENDING", label: "Chờ xác nhận" },
  { value: "CONFIRMED", label: "Đã xác nhận" },
  { value: "PACKING", label: "Đang đóng gói" },
  { value: "READY", label: "Sẵn sàng bàn giao" },
  { value: "PICKUP", label: "Đã tiếp nhận" },
  { value: "IN_TRANSIT", label: "Đang vận chuyển" },
  { value: "CANT_DELIVER", label: "Không thể giao" },
  { value: "CANCELLED", label: "Đã hủy / từ chối" },
  { value: "COMPLETED", label: "Đã giao" },
  { value: "RETURN", label: "Hoàn hàng" },
];

export default function SellerOrdersPage() {
  const { seller } = useSeller();
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState(null);
  const [statusHistory, setStatusHistory] = useState({});
  const [status, setStatus] = useState("");
  const [keyword, setKeyword] = useState("");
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
    Promise.all((orders.data?.content || []).map(async order => {
      try { return [order.id, await api.order.get("/orders/" + order.id + "/status-history")]; }
      catch { return [order.id, []]; }
    })).then(entries => { if (!cancelled) setStatusHistory(Object.fromEntries(entries)); });
    return () => { cancelled = true; };
  }, [orders.data]);

  const visibleOrders = useMemo(() => {
    const content = orders.data?.content || [];
    const q = keyword.trim().toLowerCase();
    return content.filter(order => {
      if (status && order.status !== status) return false;
      if (!q) return true;
      return [order.id, order.customerId, order.deliveryAddress?.recipientName,
        order.deliveryAddress?.recipientPhone, ...(order.items || []).map(item => item.skuLabel)]
        .filter(Boolean).join(" ").toLowerCase().includes(q);
    });
  }, [orders.data, status, keyword]);

  const shipments = useMemo(
    () => (shipping.data || []).filter(item => item.sellerId === seller?.id),
    [shipping.data, seller?.id],
  );

  async function updateOrder(order, nextStatus) {
    const action = nextStatus === "CONFIRMED" ? "xác nhận" : nextStatus === "PACKING" ? "bắt đầu đóng gói" : nextStatus === "READY" ? "đánh dấu sẵn sàng bàn giao" : "hủy";
    let reasonCode = null;
    let reasonDescription = null;
    if (nextStatus === "CANT_DELIVER") {
      reasonCode = window.prompt("Mã lý do từ chối/hủy đơn (ví dụ: SELLER_OUT_OF_STOCK):") || "";
      if (!reasonCode.trim()) return;
      reasonDescription = window.prompt("Mô tả lý do hủy đơn:") || "";
      if (!reasonDescription.trim()) return;
    }
    if (!window.confirm(`Anh/chị xác nhận ${action} đơn #${order.id.slice(0, 8)}? Thao tác sẽ cập nhật tồn kho tương ứng.`)) return;
    setBusy(order.id);
    setNotice(null);
    try {
      await api.order.patch(`/orders/operations/${order.id}/status`, { status: nextStatus, reasonCode, reasonDescription });
      setNotice({ tone: "success", message: nextStatus === "CONFIRMED" ? "Đã xác nhận đơn. Hãy bắt đầu đóng gói khi sẵn sàng." : nextStatus === "PACKING" ? "Đơn hàng đã chuyển sang trạng thái đang đóng gói." : nextStatus === "READY" ? "Đã báo hàng sẵn sàng; Admin sẽ tiếp nhận và cập nhật các mốc vận chuyển." : "Đã gửi yêu cầu hủy; hệ thống đang giải phóng reservation trước khi chốt trạng thái đơn." });
      await Promise.all([orders.reload(), shipping.reload()]);
    } catch (error) {
      setNotice({ tone: "danger", message: error.message });
    } finally {
      setBusy("");
    }
  }

  if (!seller) return null;

  return (
    <div>
      <PageHeader eyebrow="Vận hành nhà bán" title="Đơn hàng & vận chuyển"
        description="Seller xác nhận đơn, bắt đầu đóng gói và báo sẵn sàng bàn giao. Admin quản lý các mốc vận chuyển sau khi tiếp nhận hàng." />
      {notice && <Alert tone={notice.tone} className="mt-5" onClose={() => setNotice(null)}>{notice.message}</Alert>}
      {(orders.error || shipping.error) && <Alert tone="danger" className="mt-5">{orders.error?.message || shipping.error?.message}</Alert>}

      <div className="mt-5 grid gap-3 sm:grid-cols-3">
        <Card className="p-4"><div className="text-xs text-slate-500">Tổng đơn đang tải</div>{orders.loading ? <SkeletonLine className="mt-2 h-8 w-16" /> : <div className="mt-1 text-2xl font-bold">{orders.data?.totalElements ?? "—"}</div>}</Card>
        <Card className="p-4"><div className="text-xs text-slate-500">Chờ xác nhận</div>{orders.loading ? <SkeletonLine className="mt-2 h-8 w-16" /> : <div className="mt-1 text-2xl font-bold">{(orders.data?.content || []).filter(x => x.status === "PENDING").length}</div>}</Card>
        <Card className="p-4"><div className="text-xs text-slate-500">Shipment</div>{shipping.loading ? <SkeletonLine className="mt-2 h-8 w-16" /> : <div className="mt-1 text-2xl font-bold">{shipments.length}</div>}</Card>
      </div>

      <Card className="mt-5 overflow-hidden">
        <div className="flex flex-col gap-3 border-b border-slate-100 p-4 sm:flex-row">
          <input className="input flex-1" value={keyword} onChange={e => setKeyword(e.target.value)} placeholder="Tìm mã đơn, khách hàng, SKU..." />
          <select className="select sm:w-56" value={status} onChange={e => setStatus(e.target.value)}>
            {FILTERS.map(item => <option key={item.value} value={item.value}>{item.label}</option>)}
          </select>
          <Button variant="secondary" onClick={() => orders.reload()} loading={orders.loading}>Làm mới</Button>
        </div>
        <NanoReveal
          loading={orders.loading}
          className="p-5"
          label="Đang tải đơn hàng…"
          skeleton={<AdminOrdersSkeleton rows={3} label="Đang tải đơn hàng…" />}
        >
        {visibleOrders.length ? <div className="-m-5 divide-y divide-slate-100">
            {visibleOrders.map(order => <article key={order.id} className="p-4 sm:p-5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div><div className="font-bold text-slate-900">Đơn #{order.id.slice(0, 8)}</div><div className="mt-1 text-xs text-slate-500">{formatDateTime(order.createdAt)} · Khách {order.customerId?.slice(0, 8)}</div></div>
                <StatusBadge status={order.status} />
              </div>
              <div className="mt-3 divide-y divide-slate-100 rounded-xl bg-slate-50 px-3">
                {(order.items || []).map(item => <div key={item.id} className="flex justify-between gap-3 py-2 text-sm"><span>{item.skuLabel} × {item.quantity}</span><b>{formatMoney(Number(item.unitPrice) * item.quantity, item.currency)}</b></div>)}
              </div>
              <div className="mt-3 grid gap-2 text-xs text-slate-600 sm:grid-cols-2">
                <div><b className="text-slate-800">Người nhận:</b> {order.deliveryAddress?.recipientName} · {order.deliveryAddress?.recipientPhone}</div>
                <div><b className="text-slate-800">Giao đến:</b> {[order.deliveryAddress?.addressLine1, order.deliveryAddress?.ward, order.deliveryAddress?.district, order.deliveryAddress?.city].filter(Boolean).join(", ")}</div>
              </div>
              <div className="mt-3 flex flex-wrap items-center justify-between gap-3">
                <div className="text-sm"><span className="text-slate-500">Tổng phần hàng của shop: </span><b>{formatMoney(order.sellerSubtotal, order.currency)}</b></div>
                <div className="flex gap-2">
                  {order.status === "PENDING" && <>
                    <button className="btn btn-secondary btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "CANT_DELIVER")}>Từ chối</button>
                    <button className="btn btn-primary btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "CONFIRMED")}>{busy === order.id ? "Đang xử lý..." : "Xác nhận đơn"}</button>
                  </>}
                  {order.status === "CONFIRMED" && <button className="btn btn-primary btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "PACKING")}>Bắt đầu đóng gói</button>}
                  {order.status === "PACKING" && <button className="btn btn-primary btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "READY")}>Sẵn sàng bàn giao</button>}
                  {["CONFIRMED","PACKING","READY"].includes(order.status) && <button className="btn btn-danger btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "CANT_DELIVER")}>Hủy đơn</button>}
                </div>
              </div>
              {statusHistory[order.id]?.length>0&&<div className="mt-4 rounded-xl border border-slate-200 p-3"><b className="text-xs">Lịch sử trạng thái</b><ol className="mt-2 space-y-2">{statusHistory[order.id].map((entry,index)=><li key={index} className="border-l-2 border-slate-200 pl-3 text-xs"><b>{entry.fromStatus||"—"} → {entry.toStatus}</b><div className="text-slate-500">{entry.actorType} · {entry.eventType} · {formatDateTime(entry.createdAt)}</div>{entry.note&&<p className="text-slate-600">{entry.note}</p>}</li>)}</ol></div>}
            </article>)}
          </div> : <div><EmptyState title="Không có đơn phù hợp" description="Thử thay đổi bộ lọc hoặc từ khóa tìm kiếm." /></div>}
        </NanoReveal>
      </Card>

      <Card className="mt-5 overflow-hidden">
        <div className="border-b border-slate-100 p-4"><h2 className="font-bold">Shipment & tracking</h2><p className="mt-1 text-xs text-slate-500">Seller chỉ theo dõi. Admin cập nhật các trạng thái vận chuyển; GHN chỉ được dùng để báo giá.</p></div>
        <NanoReveal
          loading={shipping.loading}
          className="p-4"
          label="Đang tải shipment…"
          skeleton={<AdminTableSkeleton rows={2} cols={4} compactBanner label="Đang tải shipment…" />}
        >
        {shipments.length ? <div className="-m-4 divide-y divide-slate-100">{shipments.map(item => <div key={item.id} className="flex flex-wrap items-center justify-between gap-3 p-4"><div><b>Admin điều phối · #{item.id.slice(0, 8)}</b><div className="mt-1 text-xs text-slate-500">Order {item.orderId} · Cập nhật {formatDateTime(item.updatedAt)}</div>{item.carrierOrderCode&&<div className="mt-1 text-xs text-slate-700">Mã vận đơn: <span className="font-mono">{item.carrierOrderCode}</span></div>}{item.failureReasonDescription&&<div className="mt-1 text-xs text-rose-700">{item.createFailureDescription}</div>}</div><div className="flex items-center gap-3"><span className="text-sm">{formatMoney(item.shippingFee, "VND")}</span><StatusBadge status={item.status} /></div></div>)}</div>
          : <div><EmptyState title="Chưa có shipment" description="Shipment được tạo sau khi seller xác nhận; chỉ có thể bàn giao khi seller báo READY." /></div>}
        </NanoReveal>
      </Card>
    </div>
  );
}
