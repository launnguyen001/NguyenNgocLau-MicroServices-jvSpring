"use client";

import Link from "next/link";
import { useEffect, useMemo, useState } from "react";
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
  const [statusHistory, setStatusHistory] = useState({});
  const orders = useAsync(() => api.order.get(qs("/orders/operations", { page, size: 50 })), [page]);
  const shipping = useAsync(() => api.shipping.get("/shipments/operations"), []);
  useEffect(() => {
    let cancelled = false;
    Promise.all((orders.data?.content || []).map(async order => {
      try { return [order.id, await api.order.get("/orders/" + order.id + "/status-history")]; }
      catch { return [order.id, []]; }
    })).then(entries => { if (!cancelled) setStatusHistory(Object.fromEntries(entries)); });
    return () => { cancelled = true; };
  }, [orders.data]);

  const visibleOrders = useMemo(() => (orders.data?.content || []).filter(order => {
    if (status && order.status !== status) return false;
    const q = keyword.trim().toLowerCase();
    return !q || [order.id, order.customerId, order.recipientName, order.recipientPhone,
      ...(order.items || []).flatMap(item => [item.skuLabel, item.sellerId])]
      .filter(Boolean).join(" ").toLowerCase().includes(q);
  }), [orders.data, status, keyword]);

  async function updateOrder(order, nextStatus) {
    const action = nextStatus === "CONFIRMED" ? "xác nhận" : nextStatus === "READY" ? "đánh dấu sẵn sàng bàn giao" : "hủy";
    let reasonCode = null;
    let reasonDescription = null;
    if (nextStatus === "CANT_DELIVER") {
      reasonCode = window.prompt("Mã lý do hủy đơn (ví dụ: ADMIN_POLICY):") || "";
      if (!reasonCode.trim()) return;
      reasonDescription = window.prompt("Mô tả lý do hủy đơn:") || "";
      if (!reasonDescription.trim()) return;
    }
    if (!window.confirm(`Admin xác nhận ${action} đơn #${order.id.slice(0, 8)}? Hệ thống sẽ commit/release/restock tồn kho tương ứng.`)) return;
    setBusy(order.id);
    setNotice(null);
    try {
      await api.order.patch(`/orders/operations/admin/${order.id}/status`, { status: nextStatus, reasonCode, reasonDescription });
      setNotice({ tone: "success", message: nextStatus === "CONFIRMED" ? "Đã xác nhận đơn hàng; Seller có thể bắt đầu đóng gói." : nextStatus === "READY" ? "Đã đánh dấu sẵn sàng bàn giao cho Admin." : "Đã gửi yêu cầu hủy; Saga đang giải phóng reservation trước khi chốt trạng thái đơn." });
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
      await api.shipping.patch(`/shipments/operations/${shipment.id}/status`, {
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
                  <button className="btn btn-danger btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "CANT_DELIVER")}>Hủy đơn</button>
                  <button className="btn btn-primary btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "CONFIRMED")}>{busy === order.id ? "Đang xử lý..." : "Xác nhận đơn"}</button>
                </>}
                {order.status === "PACKING" && <button className="btn btn-primary btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "READY")}>Sẵn sàng bàn giao</button>}
                {["CONFIRMED","PACKING","READY"].includes(order.status) && <button className="btn btn-danger btn-sm" disabled={busy === order.id} onClick={() => updateOrder(order, "CANT_DELIVER")}>Hủy trước bàn giao</button>}
              </div>
            </div>
          {statusHistory[order.id]?.length>0&&<div className="mt-4 rounded-xl border border-slate-200 p-3"><b className="text-xs">Lịch sử trạng thái</b><ol className="mt-2 space-y-2">{statusHistory[order.id].map((entry,index)=><li key={index} className="border-l-2 border-slate-200 pl-3 text-xs"><b>{entry.fromStatus||"—"} → {entry.toStatus}</b><div className="text-slate-500">{entry.actorType} · {entry.eventType} · {formatDateTime(entry.createdAt)}</div>{entry.note&&<p className="text-slate-600">{entry.note}</p>}</li>)}</ol></div>}
            </article>)}</div> : <div><EmptyState title="Không có đơn phù hợp" description="Thử thay đổi bộ lọc hoặc từ khóa tìm kiếm." /></div>}
        </NanoReveal>
        <div className="flex items-center justify-between border-t border-slate-100 p-4 text-sm">
          <span className="text-slate-500">Trang {page + 1} / {Math.max(orders.data?.totalPages || 1, 1)}</span>
          <div className="flex gap-2"><button className="btn btn-secondary btn-sm" disabled={page === 0} onClick={() => setPage(p => p - 1)}>Trước</button><button className="btn btn-secondary btn-sm" disabled={!orders.data || page + 1 >= orders.data.totalPages} onClick={() => setPage(p => p + 1)}>Sau</button></div>
        </div>
      </Card>

      <Card className="mt-5 flex flex-wrap items-center justify-between gap-3 p-4">
        <div><h2 className="font-bold text-slate-900">Điều phối vận chuyển</h2><p className="mt-1 text-xs text-slate-500">Mở màn hình chuyên biệt để Admin cập nhật trạng thái shipment thay đơn vị vận chuyển.</p></div>
        <Link href="/admin/shipments" className="btn btn-primary btn-sm">Mở quản lý vận chuyển</Link>
      </Card>
    </div>
  );
}
