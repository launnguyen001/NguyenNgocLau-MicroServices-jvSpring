"use client";

import { useMemo, useState } from "react";
import { AdminOrdersSkeleton, AdminTableSkeleton, NanoReveal, SkeletonLine } from "@/components/nano-loading";
import { Alert, Button, Card, EmptyState, PageHeader, StatusBadge } from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatMoney } from "@/lib/format";

const FILTERS = [
  { value: "", label: "Tất cả trạng thái" },
  { value: "PROCESSING", label: "Đang xử lý checkout" },
  { value: "PENDING", label: "Chờ xác nhận" },
  { value: "FAILED", label: "Checkout thất bại" },
  { value: "CONFIRMED", label: "Đã xác nhận" },
  { value: "PACKING", label: "Đang đóng gói" },
  { value: "READY", label: "Sẵn sàng bàn giao" },
  { value: "PICKUP", label: "Đã lấy hàng" },
  { value: "IN_TRANSIT", label: "Đang vận chuyển" },
  { value: "CANT_DELIVER", label: "Không thể giao" },
  { value: "CANCELLED", label: "Đã hủy" },
  { value: "COMPLETED", label: "Đã giao" },
  { value: "RETURN", label: "Hoàn hàng" },
];

export default function AdminOrdersPage() {
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState("");
  const [keyword, setKeyword] = useState("");
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState(null);
  const orders = useAsync(() => api.order.get(qs("/orders/operations", { page, size: 50 })), [page]);
  const shipping = useAsync(() => api.shipping.get("/shipments/operations"), []);
  const visibleOrders = useMemo(() => (orders.data?.content || []).filter(order => {
    if (status && order.status !== status) return false;
    const q = keyword.trim().toLowerCase();
    return !q || [order.id, order.customerId, order.recipientName, order.recipientPhone,
      ...(order.items || []).flatMap(item => [item.skuLabel, item.sellerId])]
      .filter(Boolean).join(" ").toLowerCase().includes(q);
  }), [orders.data, status, keyword]);

  async function updateOrder(order, nextStatus) {
    const action = nextStatus === "CONFIRMED" ? "xác nhận" : nextStatus === "READY" ? "đánh dấu sẵn sàng bàn giao" : "hủy";
    if (!window.confirm(`Admin xác nhận ${action} đơn #${order.id.slice(0, 8)}? Hệ thống sẽ commit/release/restock tồn kho tương ứng.`)) return;
    setBusy(order.id);
    setNotice(null);
    try {
      await api.order.patch(`/orders/operations/admin/${order.id}/status`, { status: nextStatus });
      setNotice({ tone: "success", message: nextStatus === "CONFIRMED" ? "Đã xác nhận đơn hàng; Seller có thể bắt đầu đóng gói." : nextStatus === "READY" ? "Đã đánh dấu sẵn sàng bàn giao cho Admin." : "Đã hủy đơn và đồng bộ xử lý tồn kho." });
      await Promise.all([orders.reload(), shipping.reload()]);
    } catch (error) {
      setNotice({ tone: "danger", message: error.message });
    } finally {
      setBusy("");
    }
  }

  async function updateShipment(shipment, nextStatus) {
    let reasonCode = "";
    let reasonDescription = "";
    if (nextStatus === "CANT_DELIVER") {
      reasonCode = window.prompt("Mã lý do không thể giao (ví dụ: CUSTOMER_UNREACHABLE):") || "";
      if (!reasonCode.trim()) return;
      reasonDescription = window.prompt("Mô tả lý do không thể giao:") || "";
      if (!reasonDescription.trim()) return;
    }
    const labels = {
      PICKED_UP: "xác nhận đã tiếp nhận hàng",
      IN_TRANSIT: "xác nhận đang vận chuyển",
      DELIVERED: "xác nhận giao hàng thành công",
      CANT_DELIVER: "xác nhận không thể giao và giải phóng tồn kho",
    };
    if (!window.confirm(`Admin ${labels[nextStatus]} cho đơn #${shipment.orderId.slice(0, 8)}?`)) return;
    setBusy(shipment.orderId);
    setNotice(null);
    try {
      await api.shipping.patch(`/shipments/operations/${shipment.orderId}/status`, {
        status: nextStatus,
        reasonCode: reasonCode.trim() || null,
        reasonDescription: reasonDescription.trim() || null,
        note: "Cập nhật bởi Admin trên trang quản trị vận chuyển",
      });
      setNotice({ tone: "success", message: nextStatus === "CANT_DELIVER"
        ? "Đã ghi nhận CANT_DELIVER. Order Service sẽ xử lý release/restock inventory."
        : "Đã cập nhật trạng thái vận chuyển: " + nextStatus });
      await Promise.all([orders.reload(), shipping.reload()]);
    } catch (error) {
      setNotice({ tone: "danger", message: error.message });
    } finally {
      setBusy("");
    }
  }

  return (
    <div>
      <PageHeader eyebrow="Quản trị marketplace" title="Đơn hàng & vận chuyển"
        description="Theo dõi đơn hàng. Seller xử lý xác nhận và đóng gói; Admin trực tiếp cập nhật các mốc vận chuyển trong Shipping Service." />
      {notice && <Alert tone={notice.tone} className="mt-5" onClose={() => setNotice(null)}>{notice.message}</Alert>}
      {(orders.error || shipping.error) && <Alert tone="danger" className="mt-5">{orders.error?.message || shipping.error?.message}</Alert>}
      <div className="mt-5 grid gap-3 sm:grid-cols-3">
        <Card className="p-4"><div className="text-xs text-slate-500">Tổng đơn</div>{orders.loading ? <SkeletonLine className="mt-2 h-8 w-20" /> : <div className="mt-1 text-2xl font-bold">{orders.data?.totalElements ?? "—"}</div>}</Card>
        <Card className="p-4"><div className="text-xs text-slate-500">Chờ xử lý (trang hiện tại)</div>{orders.loading ? <SkeletonLine className="mt-2 h-8 w-20" /> : <div className="mt-1 text-2xl font-bold">{(orders.data?.content || []).filter(x => x.status === "PENDING").length}</div>}</Card>
        <Card className="p-4"><div className="text-xs text-slate-500">Shipment đang xem</div>{shipping.loading ? <SkeletonLine className="mt-2 h-8 w-20" /> : <div className="mt-1 text-2xl font-bold">{shipping.data?.length ?? "—"}</div>}</Card>
      </div>

      <Card className="mt-5 overflow-hidden">
        <div className="flex flex-col gap-3 border-b border-slate-100 p-4 sm:flex-row">
          <input className="input flex-1" value={keyword} onChange={e => setKeyword(e.target.value)} placeholder="Tìm mã đơn, khách hàng, SKU, seller..." />
          <select className="select sm:w-56" value={status} onChange={e => setStatus(e.target.value)}>{FILTERS.map(item => <option key={item.value} value={item.value}>{item.label}</option>)}</select>
          <Button variant="secondary" onClick={() => orders.reload()} loading={orders.loading}>Làm mới</Button>
        </div>
        <NanoReveal
          loading={orders.loading}
          className="p-5"
          label="Đang tải đơn hàng…"
          skeleton={<AdminOrdersSkeleton rows={3} label="Đang tải danh sách đơn hàng…" />}
        >
        {visibleOrders.length ? <div className="-m-5 divide-y divide-slate-100">{visibleOrders.map(order => <article key={order.id} className="p-4 sm:p-5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div><div className="font-bold text-slate-900">Đơn #{order.id.slice(0, 8)}</div><div className="mt-1 text-xs text-slate-500">Customer {order.customerId} · {formatDateTime(order.createdAt)}</div></div>
              <StatusBadge status={order.status} />
            </div>
            <div className="mt-3 divide-y divide-slate-100 rounded-xl bg-slate-50 px-3">
              {(order.items || []).map(item => <div key={item.id} className="flex flex-wrap justify-between gap-2 py-2 text-sm"><span>{item.skuLabel} × {item.quantity}<span className="ml-2 text-xs text-slate-400">Seller {item.sellerId?.slice(0, 8)}</span></span><b>{formatMoney(Number(item.unitPrice) * item.quantity, item.currency)}</b></div>)}
            </div>
            <div className="mt-3 grid gap-2 text-xs text-slate-600 sm:grid-cols-2">
              <div><b className="text-slate-800">Người nhận:</b> {order.recipientName} · {order.recipientPhone}</div>
              <div><b className="text-slate-800">Địa chỉ:</b> {[order.addressLine1, order.ward, order.district, order.city].filter(Boolean).join(", ")}</div>
            </div>
            <div className="mt-3 flex flex-wrap items-center justify-between gap-3">
              <div className="text-sm"><span className="text-slate-500">Giá trị đơn: </span><b>{formatMoney(order.subtotal, order.currency)}</b><span className="text-slate-500"> + ship {formatMoney(order.shippingFee, "VND")}</span></div>
              <div className="flex gap-2">
                {order.status === "PENDING" && <>
                  <button className="btn btn-danger btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "CANCELLED")}>Hủy đơn</button>
                  <button className="btn btn-primary btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "CONFIRMED")}>{busy === order.id ? "Đang xử lý..." : "Xác nhận đơn"}</button>
                </>}
                {order.status === "PACKING" && <button className="btn btn-primary btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "READY")}>Sẵn sàng bàn giao</button>}
                {["CONFIRMED","PACKING","READY"].includes(order.status) && <button className="btn btn-danger btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "CANCELLED")}>Hủy trước bàn giao</button>}
              </div>
            </div>
          </article>)}</div> : <div><EmptyState title="Không có đơn phù hợp" description="Thử thay đổi bộ lọc hoặc từ khóa tìm kiếm." /></div>}
        </NanoReveal>
        <div className="flex items-center justify-between border-t border-slate-100 p-4 text-sm">
          <span className="text-slate-500">Trang {page + 1} / {Math.max(orders.data?.totalPages || 1, 1)}</span>
          <div className="flex gap-2"><button className="btn btn-secondary btn-sm" disabled={page === 0} onClick={() => setPage(p => p - 1)}>Trước</button><button className="btn btn-secondary btn-sm" disabled={!orders.data || page + 1 >= orders.data.totalPages} onClick={() => setPage(p => p + 1)}>Sau</button></div>
        </div>
      </Card>

      <Card className="mt-5 overflow-hidden">
        <div className="border-b border-slate-100 p-4"><h2 className="font-bold">Điều phối vận chuyển toàn marketplace</h2><p className="mt-1 text-xs text-slate-500">GHN chỉ cung cấp báo giá. Admin cập nhật PICKED_UP, IN_TRANSIT, DELIVERED hoặc CANT_DELIVER tại đây.</p></div>
        <NanoReveal
          loading={shipping.loading}
          className="p-4"
          label="Đang tải shipment…"
          skeleton={<AdminTableSkeleton rows={3} cols={4} compactBanner label="Đang tải shipment…" />}
        >
        {shipping.data?.length ? <div className="-m-4 divide-y divide-slate-100">{shipping.data.map(item => <div key={item.id} className="flex flex-wrap items-center justify-between gap-3 p-4"><div><b>Admin điều phối · #{item.id.slice(0, 8)}</b><div className="mt-1 text-xs text-slate-500">Order {item.orderId} · Seller {item.sellerId} · {formatDateTime(item.updatedAt)}</div>{item.carrierOrderCode&&<div className="mt-1 text-xs text-slate-700">Mã vận đơn: <span className="font-mono">{item.carrierOrderCode}</span></div>}{item.createFailureDescription&&<div className="mt-1 text-xs text-rose-700">{item.createFailureDescription}</div>}</div><div className="flex flex-wrap items-center gap-3"><span className="text-sm">{formatMoney(item.shippingFee, "VND")}</span><StatusBadge status={item.status} />
                <div className="flex flex-wrap gap-2">
                  {item.status === "AWAITING_SELLER" && <button className="btn btn-danger btn-sm" disabled={busy === item.orderId} onClick={() => updateShipment(item, "CANT_DELIVER")}>Không thể giao</button>}
                  {item.status === "READY_FOR_HANDOVER" && <>
                    <button className="btn btn-primary btn-sm" disabled={busy === item.orderId} onClick={() => updateShipment(item, "PICKED_UP")}>Đã tiếp nhận hàng</button>
                    <button className="btn btn-danger btn-sm" disabled={busy === item.orderId} onClick={() => updateShipment(item, "CANT_DELIVER")}>Không thể giao</button>
                  </>}
                  {item.status === "PICKED_UP" && <>
                    <button className="btn btn-primary btn-sm" disabled={busy === item.orderId} onClick={() => updateShipment(item, "IN_TRANSIT")}>Đang vận chuyển</button>
                    <button className="btn btn-danger btn-sm" disabled={busy === item.orderId} onClick={() => updateShipment(item, "CANT_DELIVER")}>Không thể giao</button>
                  </>}
                  {item.status === "IN_TRANSIT" && <>
                    <button className="btn btn-primary btn-sm" disabled={busy === item.orderId} onClick={() => updateShipment(item, "DELIVERED")}>Đã giao thành công</button>
                    <button className="btn btn-danger btn-sm" disabled={busy === item.orderId} onClick={() => updateShipment(item, "CANT_DELIVER")}>Không thể giao</button>
                  </>}
                </div>
              </div></div>)}</div>
          : <div className="p-1"><EmptyState title="Chưa có shipment" /></div>}
        </NanoReveal>
      </Card>
    </div>
  );
}
