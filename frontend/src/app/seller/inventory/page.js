"use client";

import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import { AdminTableSkeleton, NanoReveal, SkeletonLine } from "@/components/nano-loading";
import {
  Alert, Badge, Button, Card, EmptyState, EntityFormModal, LoadingPanel,
  Modal, PageHeader, StatusBadge,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { useSeller } from "@/lib/seller-context";
import { formatDateTime, formatNumber, shortId, uuid } from "@/lib/format";

const ADJUST_FIELDS = [
  { name: "onHandDelta", label: "Thay đổi on-hand", type: "number", step: "1", required: true,
    help: "Số dương để nhập thêm, số âm để trừ. Không được để on-hand thấp hơn reserved." },
  { name: "reason", label: "Lý do điều chỉnh", required: true, fullWidth: true },
  { name: "idempotencyKey", label: "Idempotency key", required: true, fullWidth: true,
    help: "Mỗi lần điều chỉnh cần một key riêng để tránh ghi nhận trùng." },
];

async function loadSellerInventory(sellerId) {
  const [inventoryRows, listingsPage] = await Promise.all([
    api.product.get("/inventories/mine"),
    api.product.get("/listings?size=200&sort=createdAt,desc"),
  ]);
  const listings = (listingsPage?.content || []).filter((listing) => listing.sellerId === sellerId);
  const skuGroups = await Promise.all(listings.map(async (listing) => {
    const [product, skus] = await Promise.all([
      api.product.get(`/products/${listing.productId}`).catch(() => null),
      api.product.get(`/listings/${listing.id}/skus`),
    ]);
    return (skus || []).map((sku) => ({
      ...sku,
      listingId: listing.id,
      listingTitle: listing.title || `Listing ${shortId(listing.id, 8)}`,
      productName: product?.name || shortId(listing.productId, 8),
      listingStatus: listing.listingStatus,
    }));
  }));
  const skus = skuGroups.flat();
  const skuMap = new Map(skus.map((sku) => [sku.id, sku]));
  return {
    skus,
    inventories: (inventoryRows || [])
      .filter((inventory) => skuMap.has(inventory.skuId))
      .map((inventory) => ({ ...inventory, sku: skuMap.get(inventory.skuId) })),
  };
}

function MovementsModal({ inventory, open, onClose }) {
  const movements = useAsync(
    () => api.product.get(`/inventories/${inventory.id}/movements`),
    [inventory?.id, open],
    open && Boolean(inventory?.id),
  );
  return (
    <Modal open={open} onClose={onClose} title={`Lịch sử tồn kho · ${shortId(inventory?.skuId, 8)}`}
      description="Movement là append-only, ghi nhận mọi lần nhập, điều chỉnh và reservation." size="xl"
      footer={<Button variant="secondary" onClick={onClose}>Đóng</Button>}>
      {movements.loading ? <LoadingPanel label="Đang tải movement…" rows={4} /> :
        movements.error ? <Alert tone="danger">{movements.error.message}</Alert> :
        movements.data?.length ? (
          <div className="overflow-x-auto">
            <table className="data-table">
              <thead><tr><th>Loại</th><th>On-hand Δ</th><th>Allocated Δ</th><th>Reserved Δ</th><th>Lý do</th><th>Thời điểm</th></tr></thead>
              <tbody>{movements.data.map((movement) => (
                <tr key={movement.id}>
                  <td><StatusBadge status={movement.movementType} /></td>
                  <td className="font-semibold">{movement.onHandDelta > 0 ? "+" : ""}{formatNumber(movement.onHandDelta)}</td>
                  <td className={`font-semibold ${Number(movement.allocatedDelta) > 0 ? "text-amber-700" : Number(movement.allocatedDelta) < 0 ? "text-emerald-700" : "text-slate-500"}`}>{movement.allocatedDelta > 0 ? "+" : ""}{formatNumber(movement.allocatedDelta ?? 0)}</td>
                  <td>{movement.reservedDelta > 0 ? "+" : ""}{formatNumber(movement.reservedDelta)}</td>
                  <td className="text-sm">{movement.reason || "—"}</td>
                  <td className="text-xs text-slate-500">{formatDateTime(movement.createdAt)}</td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        ) : <EmptyState icon="clock" title="Chưa có movement" description="Lịch sử điều chỉnh và reservation sẽ xuất hiện tại đây." />}
    </Modal>
  );
}

export default function SellerInventoryPage() {
  const { seller, role } = useSeller();
  const [createOpen, setCreateOpen] = useState(false);
  const [adjustTarget, setAdjustTarget] = useState(null);
  const [movementTarget, setMovementTarget] = useState(null);
  const [notice, setNotice] = useState("");
  const list = useAsync(
    () => loadSellerInventory(seller.id),
    [seller?.id],
    Boolean(seller?.id),
  );
  const canAdjust = role === "OWNER" || role === "MANAGER";
  const inventoryBySku = useMemo(() => new Map((list.data?.inventories || []).map((item) => [item.skuId, item])), [list.data]);
  const availableSkus = (list.data?.skus || []).filter((sku) => !inventoryBySku.has(sku.id) && sku.listingStatus !== "ARCHIVED");
  const totals = (list.data?.inventories || []).reduce((acc, item) => {
    acc.onHand += Number(item.onHandQuantity) || 0;
    acc.allocated += Number(item.allocatedQuantity) || 0;
    acc.reserved += Number(item.reservedQuantity) || 0;
    acc.available += Number(item.availableQuantity) || 0;
    return acc;
  }, { onHand: 0, allocated: 0, reserved: 0, available: 0 });

  if (!seller) return null;

  return (
    <div>
      <PageHeader eyebrow="Vận hành" title="Tồn kho cửa hàng"
        description="Quản lý tồn kho theo từng SKU của cửa hàng đang chọn. Nhập/xuất kho phải đi qua adjustment và được ghi thành movement."
        actions={<>
          <Button variant="secondary" onClick={() => list.reload()}><Icon name="refresh" size={16} /> Làm mới</Button>
          {canAdjust && <Button onClick={() => setCreateOpen(true)} disabled={!availableSkus.length}><Icon name="plus" size={16} /> Tạo inventory</Button>}
        </>} />
      {notice && <Alert tone="info" className="mt-5" onClose={() => setNotice("")}>{notice}</Alert>}
      {list.error && <Alert tone="danger" className="mt-5">{list.error.message}</Alert>}
      {!canAdjust && <Alert tone="warning" className="mt-5">Vai trò STAFF chỉ có quyền xem tồn kho và lịch sử movement. OWNER/MANAGER mới được tạo inventory hoặc điều chỉnh số lượng.</Alert>}
      <div className="mt-6 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {[
          ["On-hand (pool thường)", totals.onHand, "layers", "bg-brand-50 text-brand-700"],
          ["Allocated (Flash Sale)", totals.allocated, "calendar", "bg-amber-50 text-amber-700"],
          ["Reserved (đang giữ)", totals.reserved, "clock", "bg-violet-50 text-violet-700"],
          ["Available (có thể bán)", totals.available, "check", "bg-emerald-50 text-emerald-700"],
        ].map(([label, value, icon, tone]) => (
          <Card key={label} className="flex items-center gap-4 p-5">
            <span className={`flex h-11 w-11 items-center justify-center rounded-xl ${tone}`}><Icon name={icon} size={21} /></span>
            <div><div className="text-sm font-medium text-slate-500">{label}</div>{list.loading ? <SkeletonLine className="mt-1.5 h-7 w-16" /> : <div className="text-2xl font-bold text-slate-900">{formatNumber(value)}</div>}</div>
          </Card>
        ))}
      </div>
      <Card className="mt-6 overflow-hidden">
        <div className="flex items-center justify-between border-b border-slate-100 px-5 py-4">
          <div className="text-sm text-slate-500">{formatNumber(list.data?.inventories?.length || 0)} inventory</div>
          <Badge tone="slate">SKU-level stock</Badge>
        </div>
        <NanoReveal
          loading={list.loading}
          className="p-5"
          label="Đang tải tồn kho…"
          skeleton={<AdminTableSkeleton rows={5} cols={6} compactBanner label="Đang tải tồn kho…" />}
        >
        {list.data?.inventories?.length ? (
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead><tr><th>SKU</th><th>Product / Listing</th><th>On-hand</th><th>Allocated</th><th>Reserved</th><th>Available</th><th>Thao tác</th></tr></thead>
                <tbody>{list.data.inventories.map((item) => (
                  <tr key={item.id}>
                    <td><div className="font-semibold">{item.sku?.sellerSku || shortId(item.skuId, 8)}</div><div className="font-mono text-[10px] text-slate-400">{shortId(item.id, 12)}</div></td>
                    <td><div className="font-medium">{item.sku?.productName}</div><div className="text-xs text-slate-500">{item.sku?.listingTitle}</div><div className="mt-1"><StatusBadge status={item.sku?.listingStatus} /></div></td>
                    <td className="font-semibold">{formatNumber(item.onHandQuantity)}</td>
                    <td className="text-amber-700 font-semibold">{formatNumber(item.allocatedQuantity ?? 0)}</td>
                    <td>{formatNumber(item.reservedQuantity)}</td>
                    <td className="font-semibold text-emerald-700">{formatNumber(item.availableQuantity)}</td>
                    <td><div className="flex gap-1">
                      <Button size="sm" variant="secondary" onClick={() => setMovementTarget(item)}>Lịch sử</Button>
                      {canAdjust && <Button size="sm" onClick={() => setAdjustTarget({ item, key: uuid() })}>Điều chỉnh</Button>}
                    </div></td>
                  </tr>
                ))}</tbody>
              </table>
            </div>
          ) : <div><EmptyState icon="layers" title="Chưa có inventory" description="Tạo inventory cho SKU trước khi ghi nhận số lượng tồn kho." action={canAdjust && availableSkus.length ? <Button size="sm" onClick={() => setCreateOpen(true)}>Tạo inventory</Button> : null} /></div>}
        </NanoReveal>
      </Card>

      <EntityFormModal open={createOpen} onClose={() => setCreateOpen(false)} title="Tạo inventory"
        description="Mỗi SKU chỉ có một inventory. Số lượng ban đầu bằng 0; dùng adjustment để nhập hàng."
        fields={[{ name: "skuId", label: "SKU", type: "select", required: true, options: availableSkus.map((sku) => ({ value: sku.id, label: `${sku.productName} · ${sku.sellerSku} · ${sku.listingTitle}` })) }]}
        initialValues={{ skuId: "" }}
        onSubmit={async (values) => { await api.product.post("/inventories", { skuId: values.skuId }); setNotice("Đã tạo inventory."); await list.reload(); }} />

      <EntityFormModal open={Boolean(adjustTarget)} onClose={() => setAdjustTarget(null)}
        title={`Điều chỉnh tồn kho · ${adjustTarget?.item.sku?.sellerSku || ""}`}
        description="Số lượng được cập nhật trong transaction có khóa dòng và ghi movement append-only."
        fields={ADJUST_FIELDS}
        initialValues={{ onHandDelta: "", reason: "", idempotencyKey: adjustTarget?.key || "" }}
        onSubmit={async (values) => {
          await api.product.post(`/inventories/${adjustTarget.item.id}/adjustments`, {
            onHandDelta: Number(values.onHandDelta), reason: values.reason.trim(), idempotencyKey: values.idempotencyKey.trim(),
          });
          setNotice("Đã ghi nhận điều chỉnh tồn kho."); setAdjustTarget(null); await list.reload();
        }} />
      <MovementsModal inventory={movementTarget} open={Boolean(movementTarget)} onClose={() => setMovementTarget(null)} />
    </div>
  );
}
