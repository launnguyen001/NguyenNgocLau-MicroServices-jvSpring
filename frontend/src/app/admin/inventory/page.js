"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import { AdminTableSkeleton, NanoReveal, SkeletonLine } from "@/components/nano-loading";
import {
  Alert,
  Badge,
  Button,
  Card,
  EmptyState,
  EntityFormModal,
  LoadingPanel,
  Modal,
  PageHeader,
  StatusBadge,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import {
  formatDateTime,
  formatNumber,
  shortId,
  uuid,
  valueOrDash,
} from "@/lib/format";

async function safe(promise) {
  try {
    return await promise;
  } catch {
    return null;
  }
}

async function loadSkuCatalog() {
  const [listingsPage, productsPage] = await Promise.all([
    api.product.get("/listings?size=200&sort=createdAt,desc"),
    api.product.get("/products?size=200&sort=name,asc"),
  ]);
  const listings = listingsPage?.content || [];
  const products = new Map(
    (productsPage?.content || []).map((product) => [product.id, product]),
  );
  const arrays = await Promise.all(
    listings.map(async (listing) => {
      const skus = await safe(api.product.get(`/listings/${listing.id}/skus`));
      return (skus || []).map((sku) => ({
        ...sku,
        listingTitle:
          listing.title || `Listing ${shortId(listing.id, 6)}`,
        productName:
          products.get(listing.productId)?.name || shortId(listing.productId, 6),
        listingStatus: listing.listingStatus,
      }));
    }),
  );
  return arrays.flat();
}

const ADJUST_FIELDS = [
  {
    name: "onHandDelta",
    label: "Thay đổi on-hand",
    type: "number",
    step: "1",
    required: true,
    help: "Số dương để nhập thêm, số âm để trừ. Không được bằng 0 và không được để on-hand thấp hơn reserved.",
  },
  {
    name: "reason",
    label: "Lý do điều chỉnh",
    required: true,
    fullWidth: true,
    placeholder: "Nhập hàng, kiểm kê, hao hụt…",
  },
  {
    name: "idempotencyKey",
    label: "Idempotency key",
    required: true,
    fullWidth: true,
    help: "Tối đa 160 ký tự. Mỗi lần điều chỉnh nên dùng một key riêng.",
  },
];

function MovementsModal({ inventory, open, onClose }) {
  const movements = useAsync(
    () => api.product.get(`/inventories/${inventory.id}/movements`),
    [inventory?.id, open],
    open && Boolean(inventory?.id),
  );

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={`Lịch sử tồn kho · ${shortId(inventory?.skuId, 8)}`}
      description="Movement là append-only, ghi nhận mọi thay đổi on-hand và reserved."
      size="xl"
      footer={
        <Button variant="secondary" onClick={onClose}>
          Đóng
        </Button>
      }
    >
      {movements.loading ? (
        <LoadingPanel label="Đang tải movement…" rows={4} />
      ) : movements.error ? (
        <Alert tone="danger">{movements.error.message}</Alert>
      ) : movements.data?.length ? (
        <div className="overflow-x-auto">
          <table className="data-table">
            <thead>
              <tr>
                <th>Loại</th>
                <th>On-hand Δ</th>
                <th>Allocated Δ</th>
                <th>Reserved Δ</th>
                <th>Tham chiếu</th>
                <th>Lý do</th>
                <th>Thời điểm</th>
              </tr>
            </thead>
            <tbody>
              {movements.data.map((movement) => (
                <tr key={movement.id}>
                  <td>
                    <StatusBadge status={movement.movementType} />
                  </td>
                  <td
                    className={`font-semibold ${
                      movement.onHandDelta > 0
                        ? "text-emerald-600"
                        : movement.onHandDelta < 0
                          ? "text-rose-600"
                          : "text-slate-500"
                    }`}
                  >
                    {movement.onHandDelta > 0 ? "+" : ""}
                    {formatNumber(movement.onHandDelta)}
                  </td>
                  <td
                    className={`font-semibold ${
                      Number(movement.allocatedDelta) > 0
                        ? "text-amber-700"
                        : Number(movement.allocatedDelta) < 0
                          ? "text-emerald-700"
                          : "text-slate-500"
                    }`}
                  >
                    {movement.allocatedDelta > 0 ? "+" : ""}
                    {formatNumber(movement.allocatedDelta ?? 0)}
                  </td>
                  <td className="font-semibold text-slate-700">
                    {movement.reservedDelta > 0 ? "+" : ""}
                    {formatNumber(movement.reservedDelta)}
                  </td>
                  <td className="text-xs text-slate-500">
                    {valueOrDash(movement.referenceType)}
                    {movement.referenceId ? (
                      <div className="font-mono text-[10px] text-slate-400">
                        {shortId(movement.referenceId, 12)}
                      </div>
                    ) : null}
                  </td>
                  <td className="max-w-xs text-sm">{valueOrDash(movement.reason)}</td>
                  <td className="text-xs text-slate-500">
                    {formatDateTime(movement.createdAt)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        <EmptyState
          icon="clock"
          title="Chưa có movement"
          description="Các lần điều chỉnh và reservation sẽ xuất hiện ở đây."
        />
      )}
    </Modal>
  );
}

export default function AdminInventoryPage() {
  const [createOpen, setCreateOpen] = useState(false);
  const [adjustTarget, setAdjustTarget] = useState(null);
  const [movementsTarget, setMovementsTarget] = useState(null);
  const [notice, setNotice] = useState("");

  const list = useAsync(() => api.product.get("/inventories"), []);
  const catalog = useAsync(loadSkuCatalog, []);

  const skuMap = useMemo(() => {
    const map = new Map();
    (catalog.data || []).forEach((sku) => map.set(sku.id, sku));
    return map;
  }, [catalog.data]);

  const totals = useMemo(() => {
    return (list.data || []).reduce(
      (acc, item) => {
        acc.onHand += Number(item.onHandQuantity) || 0;
        acc.allocated += Number(item.allocatedQuantity) || 0;
        acc.reserved += Number(item.reservedQuantity) || 0;
        acc.available += Number(item.availableQuantity) || 0;
        return acc;
      },
      { onHand: 0, allocated: 0, reserved: 0, available: 0 },
    );
  }, [list.data]);

  const adjustInitial = useMemo(() => {
    if (!adjustTarget) return {};
    return {
      onHandDelta: "",
      reason: "",
      idempotencyKey: adjustTarget.key,
    };
  }, [adjustTarget]);

  return (
    <div>
      <PageHeader
        eyebrow="Vận hành"
        title="Tồn kho"
        description="Theo dõi lượng hàng khả dụng và lịch sử điều chỉnh. Mọi thay đổi tồn kho đều cần ghi rõ lý do."
        actions={
          <>
            <Button variant="secondary" onClick={() => list.reload()}>
              <Icon name="refresh" size={16} />
              Làm mới
            </Button>
            <Button onClick={() => setCreateOpen(true)}>
              <Icon name="plus" size={16} />
              Tạo inventory
            </Button>
          </>
        }
      />

      {notice && (
        <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>
          {notice}
        </Alert>
      )}
      {list.error && (
        <Alert tone="danger" className="mt-5">
          {list.error.message}
        </Alert>
      )}
      {catalog.error && (
        <Alert tone="warning" className="mt-5">
          Không tải được danh sách SKU: {catalog.error.message}
        </Alert>
      )}

      <div className="mt-6 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {[
          ["On-hand (pool thường)", totals.onHand, "layers", "brand"],
          ["Allocated (Flash Sale)", totals.allocated, "calendar", "amber"],
          ["Đang giữ (reserved)", totals.reserved, "clock", "violet"],
          ["Có thể bán (available)", totals.available, "check", "sky"],
        ].map(([label, value, icon, tone]) => (
          <Card key={label} className="flex items-center gap-4 p-5">
            <span
              className={`flex h-11 w-11 items-center justify-center rounded-xl ${
                tone === "brand"
                  ? "bg-brand-50 text-brand-700"
                  : tone === "amber"
                    ? "bg-amber-50 text-amber-700"
                    : tone === "violet"
                      ? "bg-violet-50 text-violet-700"
                      : "bg-sky-50 text-sky-700"
              }`}
            >
              <Icon name={icon} size={21} />
            </span>
            <div>
              <div className="text-sm font-medium text-slate-500">{label}</div>
              {list.loading ? (
                <SkeletonLine className="mt-1.5 h-7 w-16" />
              ) : (
                <div className="text-2xl font-bold text-slate-900">
                  {formatNumber(value)}
                </div>
              )}
            </div>
          </Card>
        ))}
      </div>

      <Card className="mt-6 overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 px-5 py-4">
          <div className="text-sm text-slate-500">
            Tổng cộng{" "}
            <span className="font-semibold text-slate-800">
              {formatNumber((list.data || []).length)}
            </span>{" "}
            bản ghi tồn kho
          </div>
          <Badge tone="slate">POST only</Badge>
        </div>

        <NanoReveal
          loading={list.loading}
          className="p-5"
          label="Đang tải tồn kho…"
          skeleton={<AdminTableSkeleton rows={6} cols={8} compactBanner label="Đang tải tồn kho…" />}
        >
        {list.data?.length ? (
          <div className="-m-5 overflow-x-auto">
            <table className="data-table">
              <thead>
                <tr>
                  <th>SKU</th>
                  <th>Sản phẩm / listing</th>
                  <th>Kho xuất hàng</th>
                  <th>On-hand</th>
                  <th>Allocated</th>
                  <th>Reserved</th>
                  <th>Available</th>
                  <th>Cập nhật</th>
                  <th className="text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {list.data.map((item) => {
                  const sku = skuMap.get(item.skuId);
                  return (
                    <tr key={item.id}>
                      <td>
                        <div className="font-semibold text-slate-900">
                          {sku?.sellerSku || shortId(item.skuId, 8)}
                        </div>
                        <div className="mt-0.5 font-mono text-[10px] text-slate-400">
                          {item.id}
                        </div>
                      </td>
                      <td className="text-sm">
                        {sku ? (
                          <>
                            <div className="max-w-xs truncate font-medium text-slate-700">
                              {sku.productName}
                            </div>
                            <div className="max-w-xs truncate text-xs text-slate-400">
                              {sku.listingTitle}
                            </div>
                          </>
                        ) : (
                          <span className="font-mono text-xs text-slate-400">
                            {shortId(item.skuId, 12)}
                          </span>
                        )}
                      </td>
                      <td className="text-xs">
                        {sku?.warehouseAddressId ? (
                          <span className="font-mono text-slate-600">
                            {shortId(sku.warehouseAddressId, 8)}
                          </span>
                        ) : (
                          <span className="font-semibold text-amber-600">
                            Chưa gán
                          </span>
                        )}
                        {sku?.listingId && (
                          <Link
                            href={`/admin/listings/${sku.listingId}`}
                            className="ml-2 font-semibold text-brand-700 underline underline-offset-2"
                          >
                            Gán
                          </Link>
                        )}
                      </td>
                      <td className="font-semibold text-slate-900">
                        {formatNumber(item.onHandQuantity)}
                      </td>
                      <td className="font-semibold text-amber-700">
                        {formatNumber(item.allocatedQuantity ?? 0)}
                      </td>
                      <td className="text-violet-700">
                        {formatNumber(item.reservedQuantity)}
                      </td>
                      <td>
                        <span
                          className={
                            item.availableQuantity > 0
                              ? "font-semibold text-emerald-600"
                              : "font-semibold text-rose-600"
                          }
                        >
                          {formatNumber(item.availableQuantity)}
                        </span>
                      </td>
                      <td className="text-xs text-slate-500">
                        {formatDateTime(item.updatedAt)}
                      </td>
                      <td>
                        <div className="flex justify-end gap-1">
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2"
                            onClick={() => setMovementsTarget(item)}
                            aria-label="Xem movement"
                            title="Lịch sử movement"
                          >
                            <Icon name="clock" size={15} />
                          </button>
                          <Button
                            size="sm"
                            variant="secondary"
                            onClick={() =>
                              setAdjustTarget({ inventory: item, key: uuid() })
                            }
                          >
                            <Icon name="edit" size={14} />
                            Điều chỉnh
                          </Button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        ) : (
          <div>
            <EmptyState
              icon="layers"
              title="Chưa có inventory"
              description="Tạo inventory cho một SKU trước khi điều chỉnh hoặc giữ hàng."
              action={
                <Button size="sm" onClick={() => setCreateOpen(true)}>
                  <Icon name="plus" size={14} />
                  Tạo inventory
                </Button>
              }
            />
          </div>
        )}
        </NanoReveal>
      </Card>

      <EntityFormModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Tạo inventory"
        description="Tạo bản ghi tồn kho cho một SKU chưa có kho quản lý."
        fields={[
          {
            name: "skuId",
            label: "SKU",
            type: "select",
            required: true,
            fullWidth: true,
            options: (catalog.data || []).map((sku) => ({
              value: sku.id,
              label: `${sku.sellerSku} — ${sku.productName}`,
            })),
            help: catalog.data?.length
              ? "Danh sách lấy từ toàn bộ listing hiện có."
              : "Chưa tải được SKU nào. Hãy tạo listing và SKU trước.",
          },
        ]}
        initialValues={{ skuId: "" }}
        onSubmit={async (values) => {
          await api.product.post("/inventories", { skuId: values.skuId });
          setNotice("Đã tạo bản ghi tồn kho cho SKU.");
          await list.reload();
        }}
      />

      <EntityFormModal
        open={Boolean(adjustTarget)}
        onClose={() => setAdjustTarget(null)}
        title="Điều chỉnh tồn kho"
        description={
          adjustTarget
            ? `SKU ${adjustTarget.inventory.skuId} · on-hand hiện tại ${formatNumber(
                adjustTarget.inventory.onHandQuantity,
              )}`
            : ""
        }
        fields={ADJUST_FIELDS}
        initialValues={adjustInitial}
        size="lg"
        submitLabel="Áp dụng điều chỉnh"
        onSubmit={async (values) => {
          const delta = Number(values.onHandDelta);
          if (!Number.isFinite(delta) || delta === 0) {
            throw new Error("On-hand delta phải là số khác 0.");
          }
          await api.product.post(
            `/inventories/${adjustTarget.inventory.id}/adjustments`,
            {
              onHandDelta: Math.trunc(delta),
              reason: values.reason.trim(),
              idempotencyKey: values.idempotencyKey.trim(),
            },
          );
          setNotice(
            `Đã điều chỉnh on-hand ${delta > 0 ? "+" : ""}${formatNumber(delta)}.`,
          );
          await list.reload();
        }}
      />

      <MovementsModal
        inventory={movementsTarget}
        open={Boolean(movementsTarget)}
        onClose={() => setMovementsTarget(null)}
      />
    </div>
  );
}
