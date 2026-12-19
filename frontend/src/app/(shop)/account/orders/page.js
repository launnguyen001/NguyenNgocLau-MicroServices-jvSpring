"use client";
import Link from "next/link";
import { useEffect, useMemo, useState } from "react";
import { Alert, Button, Card, ConfirmModal, EmptyState, LoadingPanel, PageHeader, StatusBadge } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatMoney, statusMeta } from "@/lib/format";

const TABS = [
  { value: "all", label: "Tất cả", match: () => true },
  { value: "processing", label: "Chờ xử lý", match: (s) => ["PROCESSING", "PENDING", "CONFIRMED", "PACKING", "READY"].includes(s) },
  { value: "shipping", label: "Đang giao", match: (s) => ["PICKUP", "IN_TRANSIT"].includes(s) },
  { value: "completed", label: "Hoàn thành", match: (s) => s === "COMPLETED" },
  { value: "attention", label: "Cần chú ý", match: (s) => ["CANT_DELIVER", "CANCELLED", "FAILED", "RETURN"].includes(s) },
];

const TRACK = ["PENDING", "CONFIRMED", "PACKING", "READY", "PICKUP", "IN_TRANSIT", "COMPLETED"];
const TRACK_LABELS = {
  PENDING: "Đặt hàng",
  CONFIRMED: "Đã xác nhận",
  PACKING: "Đóng gói",
  READY: "Sẵn sàng giao",
  PICKUP: "Đã lấy hàng",
  IN_TRANSIT: "Đang giao",
  COMPLETED: "Hoàn thành",
};

function toneFor(status) {
  if (["COMPLETED", "DELIVERED"].includes(status)) return "green";
  if (["CANCELLED", "FAILED", "CANT_DELIVER", "RETURN", "RETURNED"].includes(status)) return "red";
  if (["PENDING", "PROCESSING"].includes(status)) return "amber";
  return "blue";
}

function statusHint(status) {
  const map = {
    PROCESSING: "Hệ thống đang xử lý checkout và kiểm tra tồn kho cho đơn hàng của bạn.",
    PENDING: "Đơn đã được tạo và đang chờ người bán xác nhận.",
    CONFIRMED: "Người bán đã xác nhận. Đơn sẽ sớm được đóng gói.",
    PACKING: "Người bán đang chuẩn bị và đóng gói sản phẩm.",
    READY: "Hàng đã sẵn sàng, chờ bàn giao cho đơn vị vận chuyển.",
    PICKUP: "Đơn vị vận chuyển đã tiếp nhận hàng.",
    IN_TRANSIT: "Đơn hàng đang trên đường giao đến bạn.",
    COMPLETED: "Đơn hàng đã giao thành công. Cảm ơn bạn đã mua sắm.",
    CANT_DELIVER: "Đơn hàng không thể giao. Vui lòng xem lý do và trạng thái xử lý bên dưới.",
    CANCELLED: "Đơn hàng đã được hủy.",
    FAILED: "Checkout thất bại. Không có khoản giữ hàng nào được xác nhận.",
    RETURN: "Đơn hàng đang trong luồng hoàn hàng.",
  };
  return map[status] || "Theo dõi trạng thái mới nhất của đơn hàng tại đây.";
}

function canCancel(status) {
  return ["PENDING", "CONFIRMED", "PACKING", "READY"].includes(status);
}

function trackIndex(status) {
  if (status === "COMPLETED") return TRACK.length - 1;
  if (status === "PICKUP") return 4;
  if (status === "IN_TRANSIT") return 5;
  const idx = TRACK.indexOf(status);
  return idx >= 0 ? idx : -1;
}

function OrderProgress({ status }) {
  const idx = trackIndex(status);
  const isBad = ["CANT_DELIVER", "CANCELLED", "FAILED", "RETURN"].includes(status);
  if (isBad) {
    return (
      <div className="rounded-xl border border-rose-100 bg-rose-50/70 px-4 py-3">
        <div className="flex items-center gap-2 text-sm font-semibold text-rose-700">
          <span className="inline-flex h-6 w-6 items-center justify-center rounded-full bg-rose-100 text-rose-700">!</span>
          {statusMeta(status).label}
        </div>
        <p className="mt-1 text-xs leading-5 text-rose-700/90">{statusHint(status)}</p>
      </div>
    );
  }
  const steps = [
    { key: "PENDING", label: "Đặt hàng" },
    { key: "CONFIRMED", label: "Xác nhận" },
    { key: "PACKING", label: "Đóng gói" },
    { key: "READY", label: "Sẵn sàng" },
    { key: "IN_TRANSIT", label: "Đang giao" },
    { key: "COMPLETED", label: "Hoàn thành" },
  ];
  const mappedIndex = (() => {
    if (status === "PROCESSING") return 0;
    if (status === "PENDING") return 0;
    if (status === "CONFIRMED") return 1;
    if (status === "PACKING") return 2;
    if (status === "READY") return 3;
    if (status === "PICKUP" || status === "IN_TRANSIT") return 4;
    if (status === "COMPLETED") return 5;
    return 0;
  })();
  return (
    <div className="rounded-xl border border-slate-100 bg-slate-50/70 px-4 py-3">
      <div className="flex items-center justify-between gap-3">
        <p className="text-xs font-medium text-slate-600">{statusHint(status)}</p>
      </div>
      <div className="mt-3 grid grid-cols-6 gap-2">
        {steps.map((step, i) => {
          const done = i <= mappedIndex;
          const current = i === mappedIndex;
          return (
            <div key={step.key} className="min-w-0">
              <div className={`h-1.5 rounded-full ${done ? "bg-brand-500" : "bg-slate-200"} ${current ? "ring-2 ring-brand-200 ring-offset-1" : ""}`} />
              <div className={`mt-1.5 truncate text-[11px] ${done ? "font-semibold text-slate-800" : "text-slate-400"}`}>{step.label}</div>
            </div>
          );
        })}
      </div>
    </div>
  );
}

function Stat({ label, value, tone = "slate" }) {
  const tones = {
    slate: "bg-white border-slate-200 text-slate-900",
    amber: "bg-amber-50 border-amber-200 text-amber-900",
    blue: "bg-sky-50 border-sky-200 text-sky-900",
    green: "bg-emerald-50 border-emerald-200 text-emerald-900",
    red: "bg-rose-50 border-rose-200 text-rose-900",
  };
  return (
    <div className={`rounded-2xl border px-4 py-3 ${tones[tone] || tones.slate}`}>
      <div className="text-xs font-medium text-slate-500">{label}</div>
      <div className="mt-1 text-2xl font-bold tracking-tight">{value}</div>
    </div>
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
          <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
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

export default function CustomerOrdersPage() {
  const { session, ready, hasRole } = useAuth();
  const [shipments, setShipments] = useState({});
  const [deliveryReasons, setDeliveryReasons] = useState({});
  const [statusHistory, setStatusHistory] = useState({});
  const [tab, setTab] = useState("all");
  const [q, setQ] = useState("");
  const [openId, setOpenId] = useState(null);
  const [cancelTarget, setCancelTarget] = useState(null);

  const orders = useAsync(() => api.order.get(qs("/orders", { page: 0, size: 100 })), [session?.userId], Boolean(session?.userId));

  useEffect(() => {
    let cancelled = false;
    const list = orders.data?.content || [];
    Promise.all(list.map(async (order) => {
      const needsTracking = ["CONFIRMED", "PACKING", "READY", "PICKUP", "IN_TRANSIT", "COMPLETED", "RETURN", "CANT_DELIVER"].includes(order.status);
      const [shipmentResult, reasonResult, historyResult] = await Promise.allSettled([
        needsTracking ? api.shipping.get("/shipments/orders/" + order.id) : Promise.resolve(null),
        api.order.get("/orders/" + order.id + "/cant-deliver-reasons"),
        api.order.get("/orders/" + order.id + "/status-history"),
      ]);
      return {
        id: order.id,
        shipment: shipmentResult.status === "fulfilled" ? shipmentResult.value : null,
        reasons: reasonResult.status === "fulfilled" ? reasonResult.value : [],
        history: historyResult.status === "fulfilled" ? historyResult.value : [],
      };
    })).then((results) => {
      if (cancelled) return;
      setShipments(Object.fromEntries(results.map((item) => [item.id, item.shipment])));
      setDeliveryReasons(Object.fromEntries(results.map((item) => [item.id, item.reasons])));
      setStatusHistory(Object.fromEntries(results.map((item) => [item.id, item.history])));
    });
    return () => { cancelled = true; };
  }, [orders.data]);

  const list = useMemo(() => orders.data?.content || [], [orders.data]);
  const counts = useMemo(() => {
    const c = { all: list.length, processing: 0, shipping: 0, completed: 0, attention: 0 };
    for (const o of list) {
      for (const t of TABS) if (t.value !== "all" && t.match(o.status)) c[t.value] += 1;
    }
    return c;
  }, [list]);

  const visible = useMemo(() => {
    const query = q.trim().toLowerCase();
    return list.filter((order) => {
      if (!TABS.find((t) => t.value === tab)?.match(order.status)) return false;
      if (!query) return true;
      const hay = [order.id, order.recipientName, order.recipientPhone, order.status, ...(order.items || []).map((i) => i.skuLabel)].filter(Boolean).join(" ").toLowerCase();
      return hay.includes(query);
    });
  }, [list, tab, q]);

  async function confirmCancel() {
    if (!cancelTarget) return;
    await api.order.post(`/orders/${cancelTarget.id}/cancel`);
    await orders.reload();
  }

  if (!ready) return <div className="shop-container py-10"><LoadingPanel label="Đang tải..." rows={3} /></div>;
  if (!session || !hasRole("CUSTOMER")) return <div className="shop-container py-10"><Card className="p-6"><h1 className="text-xl font-bold">Đăng nhập tài khoản khách hàng</h1><p className="mt-2 text-sm text-slate-500">Bạn cần đăng nhập để theo dõi và quản lý đơn hàng của mình.</p><Link href="/login?next=%2Faccount%2Forders" className="btn btn-primary mt-4">Đăng nhập</Link></Card></div>;

  return (
    <div className="shop-container py-10">
      <PageHeader
        eyebrow="Tài khoản"
        title="Đơn mua của tôi"
        description="Theo dõi trạng thái đơn hàng, tiến trình vận chuyển và lịch sử xử lý ở một nơi. Thông tin được cập nhật theo trạng thái thực tế từ hệ thống."
        actions={<Link href="/products" className="btn btn-secondary btn-sm">Tiếp tục mua sắm</Link>}
      />

      {orders.error && <Alert tone="danger" className="mt-5">{orders.error.message}</Alert>}

      <div className="mt-6 grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <Stat label="Tổng đơn hàng" value={orders.loading ? "—" : counts.all} />
        <Stat label="Đang xử lý" value={orders.loading ? "—" : counts.processing} tone="amber" />
        <Stat label="Đang giao" value={orders.loading ? "—" : counts.shipping} tone="blue" />
        <Stat label="Hoàn thành" value={orders.loading ? "—" : counts.completed} tone="green" />
      </div>

      <Card className="mt-5 p-4">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
          <div className="flex flex-wrap gap-2">
            {TABS.map((t) => (
              <button
                key={t.value}
                type="button"
                onClick={() => setTab(t.value)}
                className={`inline-flex items-center gap-2 rounded-full border px-3 py-2 text-sm font-medium transition ${tab === t.value ? "border-slate-900 bg-slate-900 text-white" : "border-slate-200 bg-white text-slate-600 hover:bg-slate-50"}`}
              >
                <span>{t.label}</span>
                <span className={`rounded-full px-1.5 py-0.5 text-[10px] font-bold ${tab === t.value ? "bg-white/20 text-white" : "bg-slate-100 text-slate-600"}`}>{counts[t.value] ?? 0}</span>
              </button>
            ))}
          </div>
          <div className="w-full lg:w-80">
            <input className="input" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Tìm theo mã đơn, sản phẩm, người nhận..." />
          </div>
        </div>
      </Card>

      {orders.loading ? (
        <div className="mt-5"><LoadingPanel label="Đang tải đơn hàng..." rows={4} /></div>
      ) : visible.length ? (
        <div className="mt-5 space-y-4">
          {visible.map((order) => {
            const shipment = shipments[order.id];
            const reasons = deliveryReasons[order.id] || [];
            const history = statusHistory[order.id] || [];
            const open = openId === order.id;
            const total = Number(order.subtotal || 0) + Number(order.shippingFee || 0);
            return (
              <Card key={order.id} className="overflow-hidden">
                <div className="border-b border-slate-100 bg-white px-5 py-4">
                  <div className="flex flex-col gap-3 lg:flex-row lg:items-start lg:justify-between">
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <h2 className="text-base font-bold text-slate-900">Đơn hàng #{order.id.slice(0, 8).toUpperCase()}</h2>
                        <StatusBadge status={order.status} />
                        {shipment?.status && <span className="inline-flex items-center rounded-full bg-slate-100 px-2.5 py-1 text-[11px] font-semibold text-slate-700">Vận chuyển: {statusMeta(shipment.status).label}</span>}
                      </div>
                      <div className="mt-1 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-500">
                        <span>Đặt lúc {formatDateTime(order.createdAt)}</span>
                        <span>Mã đầy đủ: <span className="font-mono text-slate-600">{order.id}</span></span>
                        <span>{order.items?.length || 0} sản phẩm</span>
                      </div>
                    </div>
                    <div className="text-left lg:text-right">
                      <div className="text-xs text-slate-500">Tổng thanh toán</div>
                      <div className="text-lg font-bold text-slate-900">{formatMoney(total, order.currency || "VND")}</div>
                    </div>
                  </div>
                  <div className="mt-4"><OrderProgress status={order.status} /></div>
                </div>

                <div className="grid gap-0 lg:grid-cols-[minmax(0,1.7fr)_minmax(320px,1fr)]">
                  <div className="border-b border-slate-100 p-5 lg:border-b-0 lg:border-r">
                    <div className="mb-3 flex items-center justify-between">
                      <h3 className="text-sm font-semibold text-slate-900">Sản phẩm</h3>
                      <span className="text-xs text-slate-500">Tạm tính {formatMoney(order.subtotal, order.currency)}</span>
                    </div>
                    <div className="divide-y divide-slate-100">
                      {(order.items || []).map((item) => (
                        <div key={item.id} className="flex items-start justify-between gap-4 py-3 first:pt-0 last:pb-0">
                          <div className="min-w-0">
                            <div className="text-sm font-medium text-slate-900">{item.skuLabel || "Sản phẩm"}</div>
                            <div className="mt-1 text-xs text-slate-500">Số lượng: {item.quantity} · Đơn giá: {formatMoney(item.unitPrice, item.currency)}</div>
                          </div>
                          <div className="shrink-0 text-sm font-semibold text-slate-900">{formatMoney(Number(item.unitPrice) * Number(item.quantity), item.currency)}</div>
                        </div>
                      ))}
                    </div>
                  </div>

                  <div className="p-5">
                    <h3 className="text-sm font-semibold text-slate-900">Giao nhận & thanh toán</h3>
                    <dl className="mt-3 space-y-2 text-sm">
                      <div className="flex justify-between gap-3"><dt className="text-slate-500">Người nhận</dt><dd className="text-right font-medium text-slate-900">{order.recipientName || "—"}</dd></div>
                      <div className="flex justify-between gap-3"><dt className="text-slate-500">Số điện thoại</dt><dd className="text-right text-slate-700">{order.recipientPhone || "—"}</dd></div>
                      <div className="flex justify-between gap-3"><dt className="text-slate-500">Địa chỉ</dt><dd className="max-w-[220px] text-right text-slate-700">{[order.addressLine1, order.addressLine2, order.ward, order.district, order.city].filter(Boolean).join(", ") || "—"}</dd></div>
                      <div className="border-t border-slate-100 pt-2" />
                      <div className="flex justify-between gap-3"><dt className="text-slate-500">Phí vận chuyển</dt><dd className="text-slate-700">{formatMoney(order.shippingFee, "VND")}</dd></div>
                      <div className="flex justify-between gap-3"><dt className="text-slate-500">Báo giá bởi</dt><dd className="text-slate-700">{order.shippingProvider || "—"}</dd></div>
                      <div className="flex justify-between gap-3 border-t border-slate-100 pt-2 text-base"><dt className="font-semibold text-slate-900">Tổng cộng</dt><dd className="font-bold text-slate-900">{formatMoney(total, order.currency || "VND")}</dd></div>
                    </dl>

                    {shipment && (
                      <div className="mt-4 rounded-xl border border-slate-200 bg-slate-50 p-3">
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-xs font-semibold text-slate-800">Thông tin vận chuyển</span>
                          <StatusBadge status={shipment.status} />
                        </div>
                        <div className="mt-2 space-y-1 text-xs text-slate-600">
                          <div>Mã vận đơn nội bộ: <span className="font-mono">{shipment.id?.slice(0, 8)}</span></div>
                          {shipment.carrierOrderCode && <div>Mã vận đơn đối tác: <span className="font-mono font-medium text-slate-800">{shipment.carrierOrderCode}</span></div>}
                          {shipment.updatedAt && <div>Cập nhật: {formatDateTime(shipment.updatedAt)}</div>}
                        </div>
                      </div>
                    )}

                    {reasons.length > 0 && (
                      <div className="mt-4 rounded-xl border border-rose-200 bg-rose-50 p-3">
                        <div className="text-xs font-semibold text-rose-800">Vấn đề giao hàng / hủy đơn</div>
                        {reasons.some((r) => r.resolutionStatus === "PENDING") && <p className="mt-1 text-xs font-medium text-rose-700">Yêu cầu đang được xử lý. Trạng thái cuối chỉ chốt sau khi hoàn tất xử lý tồn kho.</p>}
                        <ul className="mt-2 space-y-2">
                          {reasons.map((reason) => (
                            <li key={reason.id} className="text-xs leading-5 text-rose-800">
                              <span className="font-medium">{reason.reasonDescription || reason.reasonCode}</span>
                              <div className="mt-0.5 text-[11px] text-rose-700">Mã: {reason.reasonCode} · Trách nhiệm: {reason.responsibleParty} · Xử lý: {reason.resolutionStatus}</div>
                            </li>
                          ))}
                        </ul>
                      </div>
                    )}

                    <div className="mt-4 flex flex-wrap gap-2">
                      {canCancel(order.status) && (
                        <Button variant="danger" size="sm" onClick={() => setCancelTarget(order)}>Hủy đơn hàng</Button>
                      )}
                      <Button variant="secondary" size="sm" onClick={() => setOpenId(open ? null : order.id)}>{open ? "Ẩn lịch sử" : "Xem lịch sử trạng thái"}</Button>
                    </div>
                    {["PICKUP", "IN_TRANSIT", "COMPLETED", "CANT_DELIVER", "RETURN"].includes(order.status) && (
                      <p className="mt-3 text-xs text-slate-500">Đơn đã qua giai đoạn có thể tự hủy. Nếu cần hỗ trợ, vui lòng liên hệ người bán/quản trị.</p>
                    )}
                  </div>
                </div>

                {open && (
                  <div className="border-t border-slate-100 bg-slate-50/60 px-5 py-4">
                    <h3 className="text-sm font-semibold text-slate-900">Lịch sử trạng thái</h3>
                    <p className="mt-1 text-xs text-slate-500">Theo dõi đầy đủ các lần chuyển trạng thái của đơn hàng.</p>
                    <div className="mt-4"><Timeline entries={history} /></div>
                  </div>
                )}
              </Card>
            );
          })}
        </div>
      ) : (
        <Card className="mt-5 p-6">
          <EmptyState
            icon="box"
            title={list.length ? "Không tìm thấy đơn phù hợp" : "Chưa có đơn hàng"}
            description={list.length ? "Thử đổi bộ lọc hoặc từ khóa tìm kiếm." : "Đơn hàng bạn đặt sẽ xuất hiện tại đây để bạn dễ dàng theo dõi."}
            action={<Link href="/products" className="btn btn-primary btn-sm">Khám phá sản phẩm</Link>}
          />
        </Card>
      )}

      <ConfirmModal
        open={!!cancelTarget}
        onClose={() => setCancelTarget(null)}
        onConfirm={confirmCancel}
        title="Hủy đơn hàng"
        description={cancelTarget ? `Bạn chắc chắn muốn hủy đơn #${cancelTarget.id.slice(0, 8).toUpperCase()}? Hành động này không thể hoàn tác.` : ""}
        confirmLabel="Hủy đơn hàng"
        tone="danger"
      />
    </div>
  );
}
