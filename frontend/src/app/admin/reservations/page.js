"use client";

import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import { AdminTableSkeleton, NanoReveal } from "@/components/nano-loading";
import {
  Alert,
  Badge,
  Button,
  Card,
  ConfirmModal,
  EmptyState,
  EntityFormModal,
  PageHeader,
  Pagination,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import {
  formatDateTime,
  formatNumber,
  hoursFromNowLocal,
  shortId,
  uuid,
} from "@/lib/format";

const SIZE = 10;

const RESERVATION_META = {
  ACTIVE: { label: "Đang giữ", tone: "amber" },
  COMMITTED: { label: "Đã chốt", tone: "green" },
  RELEASED: { label: "Đã giải phóng", tone: "blue" },
  EXPIRED: { label: "Hết hạn", tone: "red" },
};

function ReservationBadge({ status }) {
  const meta = RESERVATION_META[status] || { label: status || "—", tone: "slate" };
  return <Badge tone={meta.tone}>{meta.label}</Badge>;
}

const CREATE_FIELDS = [
  {
    name: "inventoryId",
    label: "Inventory",
    type: "select",
    required: true,
    fullWidth: true,
    options: [],
    help: "Mỗi reservation gắn với một bản ghi tồn kho.",
  },
  {
    name: "orderId",
    label: "Order ID",
    required: true,
    fullWidth: true,
    placeholder: "UUID đơn hàng (Order Service chưa triển khai)",
    help: "Đây là định danh ngoài, Product Service không kiểm tra chéo.",
  },
  {
    name: "quantity",
    label: "Số lượng",
    type: "number",
    min: 1,
    step: "1",
    required: true,
  },
  {
    name: "expiresAt",
    label: "Hết hạn lúc",
    type: "datetime-local",
    required: true,
    help: "Phải là thời điểm trong tương lai.",
  },
  {
    name: "idempotencyKey",
    label: "Idempotency key",
    required: true,
    fullWidth: true,
    help: "Tối đa 160 ký tự, dùng để chống tạo trùng.",
  },
];

export default function AdminReservationsPage() {
  const [page, setPage] = useState(0);
  const [createOpen, setCreateOpen] = useState(false);
  const [createDefaults, setCreateDefaults] = useState({});
  const [actionTarget, setActionTarget] = useState(null);
  const [notice, setNotice] = useState("");

  const list = useAsync(
    () =>
      api.product.get(
        qs("/inventory-reservations", {
          page,
          size: SIZE,
          sort: "createdAt,desc",
        }),
      ),
    [page],
  );

  const inventories = useAsync(() => api.product.get("/inventories"), []);

  const inventoryMap = useMemo(() => {
    const map = new Map();
    (inventories.data || []).forEach((item) => map.set(item.id, item));
    return map;
  }, [inventories.data]);

  const fields = useMemo(
    () =>
      CREATE_FIELDS.map((field) =>
        field.name === "inventoryId"
          ? {
              ...field,
              options: (inventories.data || []).map((item) => ({
                value: item.id,
                label: `${shortId(item.skuId, 8)} · available ${formatNumber(
                  item.availableQuantity,
                )}`,
              })),
            }
          : field,
      ),
    [inventories.data],
  );

  const openCreate = () => {
    setCreateDefaults({
      inventoryId: "",
      orderId: "",
      quantity: 1,
      expiresAt: hoursFromNowLocal(24),
      idempotencyKey: uuid(),
    });
    setCreateOpen(true);
  };

  const runAction = async (target, action) => {
    await api.product.post(
      `/inventory-reservations/${target.reservation.id}/${action}`,
    );
    setNotice(
      action === "commit"
        ? "Đã commit reservation và trừ cả on-hand lẫn reserved."
        : "Đã release reservation và trả lại available.",
    );
    await Promise.all([list.reload(), inventories.reload()]);
  };

  const currentAction = actionTarget
    ? {
        title:
          actionTarget.action === "commit"
            ? "Commit reservation"
            : "Release reservation",
        confirmLabel:
          actionTarget.action === "commit" ? "Commit" : "Release",
        tone: actionTarget.action === "commit" ? "primary" : "danger",
        description:
          actionTarget.action === "commit"
            ? `Chốt giữ ${formatNumber(
                actionTarget.reservation.quantity,
              )} đơn vị cho order ${shortId(
                actionTarget.reservation.orderId,
                8,
              )}? On-hand và reserved sẽ cùng giảm.`
            : `Giải phóng ${formatNumber(
                actionTarget.reservation.quantity,
              )} đơn vị cho order ${shortId(
                actionTarget.reservation.orderId,
                8,
              )}? Reserved sẽ giảm và hàng trở lại available.`,
      }
    : null;

  return (
    <div>
      <PageHeader
        eyebrow="Vận hành"
        title="Reservation"
        description="Theo dõi lượng hàng đang giữ cho đơn; xác nhận hoặc giải phóng reservation đang hoạt động ngay trên danh sách."
        actions={
          <>
            <Button variant="secondary" onClick={() => list.reload()}>
              <Icon name="refresh" size={16} />
              Làm mới
            </Button>
            <Button onClick={openCreate}>
              <Icon name="plus" size={16} />
              Tạo reservation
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
      {inventories.error && (
        <Alert tone="warning" className="mt-5">
          Không tải được inventory: {inventories.error.message}
        </Alert>
      )}

      <Card className="mt-6 overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 px-5 py-4">
          <div className="text-sm text-slate-500">
            Tổng cộng{" "}
            <span className="font-semibold text-slate-800">
              {list.data?.totalElements === undefined
                ? "—"
                : formatNumber(list.data.totalElements)}
            </span>{" "}
            reservation
          </div>
          <Badge tone="blue">Redis Lua + PostgreSQL</Badge>
        </div>

        <NanoReveal
          loading={list.loading}
          className="p-5"
          label="Đang tải reservation…"
          skeleton={<AdminTableSkeleton rows={6} cols={7} compactBanner label="Đang tải reservation…" />}
        >
        {list.data?.content?.length ? (
          <>
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Reservation</th>
                    <th>Inventory</th>
                    <th>Order</th>
                    <th>Số lượng</th>
                    <th>Trạng thái</th>
                    <th>Hết hạn</th>
                    <th className="text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {list.data.content.map((reservation) => {
                    const inventory = inventoryMap.get(reservation.inventoryId);
                    const active = reservation.reservationStatus === "ACTIVE";
                    return (
                      <tr key={reservation.id}>
                        <td>
                          <div className="font-mono text-xs text-slate-600">
                            {shortId(reservation.id, 12)}
                          </div>
                          <div className="mt-0.5 text-[10px] text-slate-400">
                            {formatDateTime(reservation.createdAt)}
                          </div>
                        </td>
                        <td className="text-sm">
                          {inventory ? (
                            <>
                              <div className="font-mono text-xs text-slate-700">
                                {shortId(inventory.skuId, 8)}
                              </div>
                              <div className="text-[11px] text-slate-400">
                                available {formatNumber(inventory.availableQuantity)}
                              </div>
                            </>
                          ) : (
                            <span className="font-mono text-xs text-slate-400">
                              {shortId(reservation.inventoryId, 12)}
                            </span>
                          )}
                        </td>
                        <td className="font-mono text-xs text-slate-500">
                          {shortId(reservation.orderId, 12)}
                        </td>
                        <td className="font-semibold text-slate-900">
                          {formatNumber(reservation.quantity)}
                        </td>
                        <td>
                          <ReservationBadge status={reservation.reservationStatus} />
                        </td>
                        <td className="text-xs text-slate-500">
                          {formatDateTime(reservation.expiresAt)}
                        </td>
                        <td>
                          <div className="flex justify-end gap-1">
                            <Button
                              size="sm"
                              variant="secondary"
                              disabled={!active}
                              onClick={() =>
                                setActionTarget({ reservation, action: "commit" })
                              }
                            >
                              <Icon name="check" size={14} />
                              Commit
                            </Button>
                            <Button
                              size="sm"
                              variant="ghost"
                              disabled={!active}
                              className="text-rose-600 hover:bg-rose-50"
                              onClick={() =>
                                setActionTarget({ reservation, action: "release" })
                              }
                            >
                              <Icon name="close" size={14} />
                              Release
                            </Button>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
            <div className="-mx-5 -mb-5 border-t border-slate-100 px-5 py-4">
              <Pagination
                page={list.data.number}
                totalPages={list.data.totalPages}
                onPageChange={setPage}
              />
            </div>
          </>
        ) : (
          <div>
            <EmptyState
              icon="calendar"
              title="Chưa có reservation"
              description="Tạo reservation để giữ hàng cho một order. Chỉ reservation ACTIVE mới commit/release được."
              action={
                <Button size="sm" onClick={openCreate}>
                  <Icon name="plus" size={14} />
                  Tạo reservation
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
        title="Tạo reservation"
        description="Chỉ có thể giữ số lượng đang khả dụng; mỗi yêu cầu cần một mã chống tạo trùng."
        fields={fields}
        initialValues={createDefaults}
        size="lg"
        onSubmit={async (values) => {
          const quantity = Number(values.quantity);
          const expiresAt = new Date(values.expiresAt);
          if (!Number.isFinite(quantity) || quantity <= 0) {
            throw new Error("Số lượng phải lớn hơn 0.");
          }
          if (Number.isNaN(expiresAt.getTime()) || expiresAt.getTime() <= Date.now()) {
            throw new Error("Thời điểm hết hạn phải ở tương lai.");
          }
          await api.product.post("/inventory-reservations", {
            inventoryId: values.inventoryId,
            orderId: values.orderId.trim(),
            quantity: Math.trunc(quantity),
            idempotencyKey: values.idempotencyKey.trim(),
            expiresAt: expiresAt.toISOString(),
          });
          setNotice("Đã tạo reservation và giữ hàng.");
          await Promise.all([list.reload(), inventories.reload()]);
        }}
      />

      {currentAction && actionTarget && (
        <ConfirmModal
          open
          onClose={() => setActionTarget(null)}
          onConfirm={() => runAction(actionTarget, actionTarget.action)}
          title={currentAction.title}
          description={currentAction.description}
          confirmLabel={currentAction.confirmLabel}
          tone={currentAction.tone}
        />
      )}
    </div>
  );
}
