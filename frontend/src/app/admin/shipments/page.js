"use client";

import Link from "next/link";
import { useEffect, useMemo, useState } from "react";
import Icon from "@/components/icons";
import { Alert, Button, Card, ConfirmModal, EmptyState, Modal, PageHeader, StatusBadge } from "@/components/ui";
import { AdminTableSkeleton, NanoReveal } from "@/components/nano-loading";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatDateTime, formatMoney, statusMeta } from "@/lib/format";

const FILTERS = [
  { value: "ALL", label: "Tất cả" },
  { value: "READY_FOR_HANDOVER", label: "Chờ tiếp nhận" },
  { value: "PICKED_UP", label: "Đã tiếp nhận" },
  { value: "IN_TRANSIT", label: "Đang vận chuyển" },
  { value: "DELIVERED", label: "Đã giao" },
  { value: "CANT_DELIVER", label: "Không thể giao" },
  { value: "RETURN", label: "Đã hoàn trả" },
  { value: "AWAITING_SELLER", label: "Chờ Seller" },
  { value: "CANCELLED", label: "Đã hủy" },
];

const NEXT_ACTIONS = {
  READY_FOR_HANDOVER: [
    { status: "PICKED_UP", label: "Xác nhận đã tiếp nhận", variant: "primary" },
    { status: "CANT_DELIVER", label: "Không thể giao", variant: "danger" },
  ],
  PICKED_UP: [
    { status: "IN_TRANSIT", label: "Bắt đầu vận chuyển", variant: "primary" },
    { status: "CANT_DELIVER", label: "Không thể giao", variant: "danger" },
    { status: "RETURN", label: "Xác nhận hoàn trả", variant: "danger" },
  ],
  IN_TRANSIT: [
    { status: "DELIVERED", label: "Xác nhận đã giao", variant: "primary" },
    { status: "CANT_DELIVER", label: "Không thể giao", variant: "danger" },
    { status: "RETURN", label: "Xác nhận hoàn trả", variant: "danger" },
  ],
  AWAITING_SELLER: [{ status: "CANT_DELIVER", label: "Không thể giao", variant: "danger" }],
};

const GUIDANCE = {
  AWAITING_SELLER: "Seller chưa bàn giao. Chờ seller xác nhận đơn sẵn sàng.",
  READY_FOR_HANDOVER: "Hàng đã sẵn sàng. Hãy xác nhận khi bạn đã tiếp nhận.",
  PICKED_UP: "Đã tiếp nhận hàng. Cập nhật khi bắt đầu vận chuyển.",
  IN_TRANSIT: "Đang vận chuyển. Xác nhận kết quả giao cuối cùng.",
  DELIVERED: "Đơn đã giao thành công.",
  CANT_DELIVER: "Đơn không thể giao. Đã ghi nhận lý do.",
  RETURN: "Hàng đã được hoàn trả. Order Service đang xử lý hoàn kho.",
  CANCELLED: "Shipment đã bị hủy.",
};

function shortId(value) {
  return value ? String(value).slice(0, 8).toUpperCase() : "—";
}

function Stat({ label, value, tone = "slate" }) {
  const tones = { slate: "bg-white", amber: "bg-amber-50 border-amber-200", blue: "bg-sky-50 border-sky-200", green: "bg-emerald-50 border-emerald-200", rose: "bg-rose-50 border-rose-200" };
  return (
    <Card className={`p-4 ${tones[tone] || ""}`}>
      <div className="text-xs font-medium text-slate-500">{label}</div>
      <div className="mt-1 text-2xl font-bold text-slate-900">{value}</div>
    </Card>
  );
}

export default function AdminShipmentsPage() {
  const [filter, setFilter] = useState("ALL");
  const [keyword, setKeyword] = useState("");
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState(null);
  const [failureTarget, setFailureTarget] = useState(null);
  const [failureStatus, setFailureStatus] = useState("CANT_DELIVER");
  const [actionTarget, setActionTarget] = useState(null); // {item, action}
  const [reasonCode, setReasonCode] = useState("");
  const [reasonDescription, setReasonDescription] = useState("");
  const [note, setNote] = useState("");
  const [actionError, setActionError] = useState("");
  const [selectedId, setSelectedId] = useState(null);
  const shipping = useAsync(() => api.shipping.get("/shipments/operations"), []);

  // Order events reach Shipping asynchronously through Kafka. Refresh the operations
  // list while this page is mounted so newly-created/advanced shipments appear without
  // requiring the admin to reload the browser or click Refresh.
  useEffect(() => {
    let active = true;
    const refresh = () => {
      if (active && document.visibilityState === "visible") {
        shipping.reload().catch(() => {});
      }
    };
    const timer = window.setInterval(refresh, 5000);
    const onVisibilityChange = () => {
      if (document.visibilityState === "visible") refresh();
    };
    document.addEventListener("visibilitychange", onVisibilityChange);
    return () => {
      active = false;
      window.clearInterval(timer);
      document.removeEventListener("visibilitychange", onVisibilityChange);
    };
  }, [shipping.reload]);

  const rows = useMemo(() => {
    const q = keyword.trim().toLowerCase();
    return (shipping.data || []).filter((item) => {
      if (filter !== "ALL" && item.status !== filter) return false;
      return !q || [item.orderId, item.id, item.sellerId, item.provider, item.carrierOrderCode, item.failureReasonCode, item.failureReasonDescription]
        .filter(Boolean).join(" ").toLowerCase().includes(q);
    });
  }, [shipping.data, filter, keyword]);

  const counts = useMemo(() => (shipping.data || []).reduce((acc, item) => {
    acc.total += 1;
    acc[item.status] = (acc[item.status] || 0) + 1;
    return acc;
  }, { total: 0 }), [shipping.data]);

  const selected = useMemo(() => (shipping.data || []).find((s) => s.id === selectedId) || rows[0] || null, [shipping.data, rows, selectedId]);

  async function applyStatus(item, status, failure = null) {
    setBusy(item.orderId);
    setNotice(null);
    setActionError("");
    try {
      await api.shipping.patch(`/shipments/operations/${item.id}/status`, {
        status,
        reasonCode: failure?.reasonCode?.trim() || null,
        reasonDescription: failure?.reasonDescription?.trim() || null,
        note: failure?.note?.trim() || "Cập nhật bởi Admin trên trang quản lý vận chuyển",
      });
      setFailureTarget(null);
      setActionTarget(null);
      setReasonCode("");
      setReasonDescription("");
      setNote("");
      setNotice({
        tone: "success",
        message: ["CANT_DELIVER", "RETURN"].includes(status)
          ? `Đã ghi nhận ${status}. Order Service sẽ xử lý release/restock tồn kho trước khi chốt trạng thái đơn.`
          : `Đã cập nhật shipment sang ${statusMeta(status).label}.`,
      });
      await shipping.reload();
    } catch (error) {
      setNotice({ tone: "danger", message: error.message });
      setActionError(error.message);
      throw error;
    } finally {
      setBusy("");
    }
  }

  function requestStatus(item, action) {
    setActionError("");
    if (["CANT_DELIVER", "RETURN"].includes(action.status)) {
      setFailureTarget(item);
      setFailureStatus(action.status);
      setReasonCode("");
      setReasonDescription("");
      setNote("");
      return;
    }
    setActionTarget({ item, action });
  }

  return (
    <div>
      <PageHeader
        eyebrow="Vận hành · Shipping Service"
        title="Quản lý vận chuyển"
        description="Bảng điều phối dành cho Admin: tiếp nhận hàng, cập nhật trạng thái vận chuyển và ghi nhận sự cố giao hàng. GHN chỉ dùng để báo giá."
        actions={<Button variant="secondary" onClick={() => shipping.reload()} loading={shipping.loading}><Icon name="refresh" size={15} /> Làm mới</Button>}
      />

      {notice && <Alert tone={notice.tone} className="mt-5" onClose={() => setNotice(null)}>{notice.message}</Alert>}
      {shipping.error && <Alert tone="danger" className="mt-5">{shipping.error.message}</Alert>}

      <div className="mt-5 grid gap-3 grid-cols-2 lg:grid-cols-7">
        <Stat label="Tổng shipment" value={shipping.loading ? "—" : counts.total} />
        <Stat label="Chờ tiếp nhận" value={shipping.loading ? "—" : (counts.READY_FOR_HANDOVER || 0)} tone="amber" />
        <Stat label="Đã tiếp nhận" value={shipping.loading ? "—" : (counts.PICKED_UP || 0)} tone="blue" />
        <Stat label="Đang vận chuyển" value={shipping.loading ? "—" : (counts.IN_TRANSIT || 0)} tone="blue" />
        <Stat label="Đã giao" value={shipping.loading ? "—" : (counts.DELIVERED || 0)} tone="green" />
        <Stat label="Không thể giao" value={shipping.loading ? "—" : (counts.CANT_DELIVER || 0)} tone="rose" />
        <Stat label="Đã hoàn trả" value={shipping.loading ? "—" : (counts.RETURN || 0)} tone="amber" />
      </div>

      <div className="mt-5 grid gap-5 xl:grid-cols-[minmax(0,1.7fr)_minmax(340px,1fr)]">
        <Card className="overflow-hidden">
          <div className="border-b border-slate-100 p-4">
            <div className="flex flex-col gap-3">
              <input className="input" value={keyword} onChange={(e) => setKeyword(e.target.value)} placeholder="Tìm mã đơn, shipment, seller, mã vận đơn, lý do..." />
              <div className="flex flex-wrap gap-2">
                {FILTERS.map((f) => (
                  <button key={f.value} type="button" onClick={() => setFilter(f.value)}
                    className={`rounded-full border px-3 py-2 text-xs font-semibold transition ${filter === f.value ? "border-slate-900 bg-slate-900 text-white" : "border-slate-200 text-slate-600 hover:bg-slate-50"}`}>
                    {f.label}{f.value !== "ALL" ? <span className="ml-1 opacity-70">{counts[f.value] || 0}</span> : ""}
                  </button>
                ))}
              </div>
            </div>
          </div>

          <NanoReveal loading={shipping.loading} className="p-0" label="Đang tải shipment..." skeleton={<div className="p-4"><AdminTableSkeleton rows={4} cols={5} compactBanner label="Đang tải shipment..." /></div>}>
            {rows.length ? (
              <div className="overflow-x-auto">
                <table className="min-w-full text-sm">
                  <thead className="bg-slate-50 text-left text-xs uppercase tracking-wide text-slate-500">
                    <tr>
                      <th className="px-4 py-3 font-semibold">Đơn hàng</th>
                      <th className="px-4 py-3 font-semibold">Trạng thái</th>
                      <th className="px-4 py-3 font-semibold">Seller</th>
                      <th className="px-4 py-3 font-semibold">Phí ship</th>
                      <th className="px-4 py-3 font-semibold">Cập nhật</th>
                      <th className="px-4 py-3 font-semibold text-right">Thao tác</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {rows.map((item) => {
                      const active = selected?.id === item.id;
                      const next = (NEXT_ACTIONS[item.status] || [])[0];
                      return (
                        <tr key={item.id} className={`cursor-pointer align-top transition hover:bg-slate-50/80 ${active ? "bg-brand-50/40" : ""}`} onClick={() => setSelectedId(item.id)}>
                          <td className="px-4 py-3">
                            <div className="font-semibold text-slate-900">#{shortId(item.orderId)}</div>
                            <div className="mt-1 text-xs text-slate-500">Shipment {shortId(item.id)}</div>
                            {item.carrierOrderCode && <div className="mt-1 text-[11px] text-slate-500">Mã ĐVVC: <span className="font-mono text-slate-700">{item.carrierOrderCode}</span></div>}
                          </td>
                          <td className="px-4 py-3">
                            <StatusBadge status={item.status} />
                            {item.failureReasonCode && <div className="mt-1 text-[11px] text-rose-600">{item.failureReasonCode}</div>}
                          </td>
                          <td className="px-4 py-3 text-xs text-slate-600"><span className="font-mono">{item.sellerId?.slice(0, 8)}</span></td>
                          <td className="px-4 py-3 font-medium text-slate-800">{formatMoney(item.shippingFee, "VND")}</td>
                          <td className="px-4 py-3 text-xs text-slate-500">{formatDateTime(item.updatedAt)}</td>
                          <td className="px-4 py-3 text-right" onClick={(e) => e.stopPropagation()}>
                            {next ? (
                              <Button size="sm" variant={next.variant === "danger" ? "danger" : "primary"} disabled={busy === item.orderId} loading={busy === item.orderId && !["CANT_DELIVER", "RETURN"].includes(next.status)} onClick={() => requestStatus(item, next)}>
                                {next.label}
                              </Button>
                            ) : (
                              <span className="text-xs text-slate-400">Không có thao tác</span>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            ) : (
              <div className="p-6"><EmptyState title={shipping.data?.length ? "Không có shipment phù hợp" : "Chưa có shipment"} description={shipping.data?.length ? "Thử bộ lọc hoặc từ khóa khác." : "Shipment sẽ xuất hiện sau khi Seller xác nhận đơn hàng."} /></div>
            )}
          </NanoReveal>
        </Card>

        <div className="space-y-5">
          <Card className="p-5">
            <div className="flex items-start justify-between gap-3">
              <div>
                <div className="text-xs font-bold uppercase tracking-[0.14em] text-slate-500">Chi tiết shipment</div>
                <h2 className="mt-1 text-lg font-bold text-slate-900">{selected ? `Đơn #${shortId(selected.orderId)}` : "Chưa chọn"}</h2>
              </div>
              {selected && <StatusBadge status={selected.status} />}
            </div>

            {selected ? (
              <>
                <p className="mt-3 rounded-xl bg-slate-50 px-3 py-2 text-sm leading-6 text-slate-600">{GUIDANCE[selected.status] || "Theo dõi và cập nhật shipment này."}</p>
                <dl className="mt-4 space-y-3 text-sm">
                  <div className="flex justify-between gap-3"><dt className="text-slate-500">Mã đơn</dt><dd className="font-mono text-slate-800">{selected.orderId}</dd></div>
                  <div className="flex justify-between gap-3"><dt className="text-slate-500">Mã shipment</dt><dd className="font-mono text-slate-800">{selected.id}</dd></div>
                  <div className="flex justify-between gap-3"><dt className="text-slate-500">Seller</dt><dd className="font-mono text-slate-800">{selected.sellerId}</dd></div>
                  <div className="flex justify-between gap-3"><dt className="text-slate-500">Phí vận chuyển</dt><dd className="font-medium text-slate-900">{formatMoney(selected.shippingFee, "VND")}</dd></div>
                  <div className="flex justify-between gap-3"><dt className="text-slate-500">Đối tác</dt><dd className="text-slate-800">{selected.provider || "—"}</dd></div>
                  <div className="flex justify-between gap-3"><dt className="text-slate-500">Mã vận đơn ĐVVC</dt><dd className="font-mono text-slate-800">{selected.carrierOrderCode || "—"}</dd></div>
                  <div className="flex justify-between gap-3"><dt className="text-slate-500">Tạo lúc</dt><dd className="text-slate-800">{formatDateTime(selected.createdAt)}</dd></div>
                  <div className="flex justify-between gap-3"><dt className="text-slate-500">Cập nhật</dt><dd className="text-slate-800">{formatDateTime(selected.updatedAt)}</dd></div>
                </dl>

                {selected.failureReasonDescription && (
                  <div className="mt-4 rounded-xl border border-rose-200 bg-rose-50 p-3">
                    <div className="text-xs font-semibold text-rose-800">Lý do không thể giao</div>
                    <div className="mt-1 text-sm text-rose-900">{selected.failureReasonDescription}</div>
                    <div className="mt-1 text-[11px] text-rose-700">Mã: {selected.failureReasonCode || "—"}</div>
                  </div>
                )}

                <div className="mt-5 flex flex-wrap gap-2">
                  {(NEXT_ACTIONS[selected.status] || []).map((action) => (
                    <Button key={action.status} size="sm" variant={action.variant === "danger" ? "danger" : "primary"} disabled={busy === selected.orderId} loading={busy === selected.orderId && !["CANT_DELIVER", "RETURN"].includes(action.status)} onClick={() => requestStatus(selected, action)}>
                      {action.label}
                    </Button>
                  ))}
                  <Link href="/admin/orders" className="btn btn-secondary btn-sm">Xem danh sách đơn</Link>
                </div>
              </>
            ) : (
              <p className="mt-3 text-sm text-slate-500">Chọn một shipment để xem chi tiết và thao tác.</p>
            )}
          </Card>

          <Card className="p-5">
            <h3 className="text-sm font-semibold text-slate-900">Nguyên tắc xử lý</h3>
            <ul className="mt-3 space-y-2 text-xs leading-5 text-slate-600">
              <li className="flex gap-2"><span className="mt-0.5 h-1.5 w-1.5 shrink-0 rounded-full bg-brand-500" />Chỉ cập nhật theo luồng thực tế: chờ tiếp nhận → đã tiếp nhận → đang vận chuyển → đã giao.</li>
              <li className="flex gap-2"><span className="mt-0.5 h-1.5 w-1.5 shrink-0 rounded-full bg-brand-500" />Khi chọn <b>Không thể giao</b>, phải nhập mã và mô tả lý do để phục vụ đối soát.</li>
              <li className="flex gap-2"><span className="mt-0.5 h-1.5 w-1.5 shrink-0 rounded-full bg-brand-500" />CANT_DELIVER và RETURN là trạng thái cuối của shipment; cả hai kích hoạt luồng release/restock tồn kho phía Order/Inventory.</li>
            </ul>
          </Card>
        </div>
      </div>

      <ConfirmModal
        open={!!actionTarget}
        onClose={() => { if (busy) return; setActionTarget(null); setActionError(""); }}
        onConfirm={async () => { if (!actionTarget) return; await applyStatus(actionTarget.item, actionTarget.action.status); }}
        title="Xác nhận cập nhật vận chuyển"
        description={actionTarget ? `Xác nhận chuyển shipment đơn #${shortId(actionTarget.item.orderId)} sang "${statusMeta(actionTarget.action.status).label}"?` : ""}
        confirmLabel={actionTarget?.action?.label || "Xác nhận"}
        tone="primary"
      />

      <Modal
        open={!!failureTarget}
        onClose={() => { if (busy) return; setFailureTarget(null); setActionError(""); }}
        title={failureStatus === "RETURN" ? "Xác nhận hoàn trả" : "Xác nhận không thể giao"}
        description={failureTarget ? `Đơn #${shortId(failureTarget.orderId)} · Hành động này không thể hoàn tác.` : ""}
        size="md"
        footer={<>
          <Button variant="secondary" onClick={() => { setFailureTarget(null); setActionError(""); }} disabled={!!busy}>Quay lại</Button>
          <Button variant="danger" loading={!!busy && !!failureTarget} disabled={!reasonCode.trim() || !reasonDescription.trim() || !!busy} onClick={async () => { if (!failureTarget) return; if (!reasonCode.trim() || !reasonDescription.trim()) { setActionError("Vui lòng nhập đầy đủ mã lý do và mô tả."); return; } try { await applyStatus(failureTarget, failureStatus, { reasonCode, reasonDescription, note }); } catch {} }}>{failureStatus === "RETURN" ? "Xác nhận RETURN" : "Xác nhận CANT_DELIVER"}</Button>
        </>}
      >
        {actionError && <Alert tone="danger" className="mb-3">{actionError}</Alert>}
        <div className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-xs leading-5 text-amber-800">Vui lòng ghi rõ lý do để bộ phận CS/vận hành có thể đối soát và xử lý với khách hàng hoặc người bán.</div>
        <div className="mt-4 space-y-3">
          <label className="block text-sm font-medium text-slate-700">Mã lý do <span className="text-rose-600">*</span>
            <input className="input mt-1" value={reasonCode} onChange={(e) => setReasonCode(e.target.value)} maxLength={80} placeholder="Ví dụ: CUSTOMER_UNREACHABLE" />
          </label>
          <label className="block text-sm font-medium text-slate-700">Mô tả lý do <span className="text-rose-600">*</span>
            <textarea className="input mt-1 min-h-24" value={reasonDescription} onChange={(e) => setReasonDescription(e.target.value)} maxLength={2000} placeholder="Mô tả tình huống không thể giao hàng..." />
          </label>
          <label className="block text-sm font-medium text-slate-700">Ghi chú nội bộ
            <textarea className="input mt-1 min-h-20" value={note} onChange={(e) => setNote(e.target.value)} maxLength={1000} placeholder="Thông tin bổ sung (không bắt buộc)" />
          </label>
        </div>
      </Modal>
    </div>
  );
}
