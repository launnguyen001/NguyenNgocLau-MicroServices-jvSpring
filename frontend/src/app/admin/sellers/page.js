"use client";

import Link from "next/link";
import { useState } from "react";
import Icon from "@/components/icons";
import { AdminTableSkeleton, NanoReveal } from "@/components/nano-loading";
import {
  Alert,
  Button,
  Card,
  ConfirmModal,
  EmptyState,
  EntityFormModal,
  PageHeader,
  Pagination,
  Select,
  StatusBadge,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatNumber, shortId } from "@/lib/format";

const SIZE = 10;
const SELLER_ACCOUNT_STATUSES = ["PENDING", "ACTIVE", "SUSPENDED", "CLOSED"];
const INLINE_SELLER_ACCOUNT_STATUSES = ["PENDING", "ACTIVE", "SUSPENDED"];
const SELLER_VERIFICATION_STATUSES = [
  "DRAFT",
  "PENDING_REVIEW",
  "VERIFIED",
  "REJECTED",
];

export default function AdminSellersPage() {
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [createOpen, setCreateOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [closing, setClosing] = useState(null);
  const [notice, setNotice] = useState("");
  const [accountFilter, setAccountFilter] = useState("");
  const [verificationFilter, setVerificationFilter] = useState("");
  const [statusBusy, setStatusBusy] = useState("");
  const [statusError, setStatusError] = useState("");

  const list = useAsync(
    () =>
      api.user.get(
        qs("/sellers", { page, size: SIZE, sort: "createdAt,desc" }),
      ),
    [page],
  );

  const users = useAsync(() => api.user.get("/users?size=200&sort=displayName,asc"), []);
  const needle = search.trim().toLowerCase();
  const rows = (list.data?.content || []).filter((seller) =>
    (!accountFilter || seller.accountStatus === accountFilter) &&
    (!verificationFilter || seller.verificationStatus === verificationFilter) &&
    (!needle || `${seller.displayName || ""} ${seller.slug || ""} ${seller.id}`.toLowerCase().includes(needle)));

  async function updateSellerStatus(seller, field, value) {
    setStatusBusy(seller.id);
    setStatusError("");
    const next = {
      accountStatus: field === "accountStatus" ? value : seller.accountStatus,
      verificationStatus: field === "verificationStatus" ? value : seller.verificationStatus,
    };
    try {
      await api.user.put(`/sellers/${seller.id}`, {
        displayName: seller.displayName,
        legalName: seller.legalName || null,
        ...next,
      });
      setNotice(`Đã cập nhật trạng thái nhà bán: ${next.accountStatus} · ${next.verificationStatus}.`);
      await list.reload();
    } catch (error) {
      setStatusError(error.message || "Không cập nhật được trạng thái nhà bán.");
    } finally {
      setStatusBusy("");
    }
  }

  return (
    <div>
      <PageHeader
        eyebrow="Tổ chức"
        title="Nhà bán"
        description="Quản lý hồ sơ nhà bán, trạng thái xác minh và quyền hoạt động ngay trên danh sách."
        actions={
          <>
            <Button variant="secondary" onClick={() => list.reload()}>
              <Icon name="refresh" size={16} />
              Làm mới
            </Button>
            <Button onClick={() => setCreateOpen(true)}>
              <Icon name="plus" size={16} />
              Thêm nhà bán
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
      {statusError && <Alert tone="danger" className="mt-5">{statusError}</Alert>}
      {users.error && (
        <Alert tone="warning" className="mt-5">
          Không tải được danh sách người dùng: {users.error.message}
        </Alert>
      )}

      <Card className="mt-6 overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4">
          <div className="flex flex-wrap items-center gap-2">
            <input className="input w-full sm:w-64" value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Tìm tên, slug hoặc ID nhà bán" aria-label="Tìm nhà bán" />
            <Select className="w-44" aria-label="Lọc trạng thái tài khoản nhà bán" value={accountFilter} onChange={(event) => setAccountFilter(event.target.value)}>
              <option value="">Mọi tài khoản</option>
              {SELLER_ACCOUNT_STATUSES.map((status) => <option key={status} value={status}>{status}</option>)}
            </Select>
            <Select className="w-44" aria-label="Lọc trạng thái xác minh nhà bán" value={verificationFilter} onChange={(event) => setVerificationFilter(event.target.value)}>
              <option value="">Mọi xác minh</option>
              {SELLER_VERIFICATION_STATUSES.map((status) => <option key={status} value={status}>{status}</option>)}
            </Select>
          </div>
          <div className="text-sm text-slate-500">
            Tổng cộng{" "}
            <span className="font-semibold text-slate-800">
              {list.data?.totalElements === undefined
                ? "—"
                : formatNumber(list.data.totalElements)}
            </span>{" "}
            nhà bán
          </div>
          <span className="text-xs text-slate-400">
            Đủ điều kiện bán: ACTIVE + VERIFIED · {formatNumber(rows.length)} mục đang hiện trên trang
          </span>
        </div>

        <NanoReveal
          loading={list.loading}
          className="p-5"
          label="Đang tải nhà bán…"
          skeleton={<AdminTableSkeleton rows={6} cols={5} compactBanner label="Đang tải nhà bán…" />}
        >
        {rows.length ? (
          <>
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Nhà bán</th>
                    <th>Tài khoản</th>
                    <th>Xác minh</th>
                    <th>Cập nhật</th>
                    <th className="text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {rows.map((seller) => (
                    <tr key={seller.id}>
                      <td>
                        <Link
                          href={`/admin/sellers/${seller.id}`}
                          className="font-semibold text-slate-900 hover:text-brand-700"
                        >
                          {seller.displayName}
                        </Link>
                        <div className="mt-0.5 text-[11px] text-slate-400">
                          <code className="rounded bg-slate-100 px-1 py-0.5">
                            {seller.slug}
                          </code>{" "}
                          · {shortId(seller.id, 8)}
                        </div>
                      </td>
                      <td>
                        <div className="space-y-1.5">
                          <StatusBadge status={seller.accountStatus} />
                          {seller.accountStatus !== "CLOSED" && (
                            <Select className="h-8 w-36 text-xs" aria-label={`Đổi trạng thái tài khoản ${seller.displayName}`} value={seller.accountStatus} disabled={statusBusy === seller.id} onChange={(event) => updateSellerStatus(seller, "accountStatus", event.target.value)}>
                              {INLINE_SELLER_ACCOUNT_STATUSES.map((status) => <option key={status} value={status}>{status}</option>)}
                            </Select>
                          )}
                        </div>
                      </td>
                      <td>
                        <div className="space-y-1.5">
                          <StatusBadge status={seller.verificationStatus} />
                          <Select className="h-8 w-40 text-xs" aria-label={`Đổi xác minh ${seller.displayName}`} value={seller.verificationStatus} disabled={statusBusy === seller.id} onChange={(event) => updateSellerStatus(seller, "verificationStatus", event.target.value)}>
                            {SELLER_VERIFICATION_STATUSES.map((status) => <option key={status} value={status}>{status}</option>)}
                          </Select>
                        </div>
                      </td>
                        <td className="text-xs text-slate-500">
                          {formatDateTime(seller.updatedAt)}
                        </td>
                        <td>
                          <div className="flex justify-end gap-1">
                            <Link
                              href={`/admin/sellers/${seller.id}`}
                              className="btn btn-ghost btn-sm px-2"
                              aria-label="Mở chi tiết nhà bán"
                            >
                              <Icon name="eye" size={15} />
                            </Link>
                            <button
                              type="button"
                              className="btn btn-ghost btn-sm px-2"
                              onClick={() => setEditing(seller)}
                              aria-label="Sửa nhà bán"
                            >
                              <Icon name="edit" size={15} />
                            </button>
                            <button
                              type="button"
                              className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50 disabled:opacity-40"
                              onClick={() => setClosing(seller)}
                              disabled={seller.accountStatus === "CLOSED"}
                              aria-label="Đóng nhà bán"
                            >
                              <Icon name="trash" size={15} />
                            </button>
                          </div>
                        </td>
                      </tr>
                  ))}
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
              icon="shield"
              title="Chưa có nhà bán"
              description="Tạo seller đầu tiên để có thể tạo listing cho sản phẩm đã duyệt."
              action={
                <Button size="sm" onClick={() => setCreateOpen(true)}>
                  <Icon name="plus" size={14} />
                  Thêm nhà bán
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
        title="Thêm nhà bán"
        description="Tạo hồ sơ nhà bán và gán một người dùng làm chủ sở hữu."
        fields={[
          { name: "displayName", label: "Tên hiển thị", required: true, fullWidth: true },
          {
            name: "slug",
            label: "Slug",
            required: true,
            help: "Duy nhất, dùng cho URL cửa hàng.",
          },
          { name: "legalName", label: "Tên pháp lý" },
          {
            name: "ownerUserId",
            label: "Owner",
            type: "select",
            required: true,
            fullWidth: true,
            options: (users.data?.content || []).map((user) => ({
              value: user.id,
              label: `${user.displayName || "Chưa đặt tên"} — ${
                user.email || user.phoneE164 || shortId(user.id, 8)
              }`,
            })),
            help: users.data?.content?.length
              ? "Chọn người dùng sẽ sở hữu seller này."
              : "Chưa tải được người dùng nào.",
          },
        ]}
        initialValues={{
          displayName: "",
          slug: "",
          legalName: "",
          ownerUserId: "",
        }}
        size="lg"
        submitLabel="Tạo nhà bán"
        onSubmit={async (values) => {
          await api.user.post("/sellers", {
            displayName: values.displayName.trim(),
            slug: values.slug.trim(),
            legalName: values.legalName.trim() || null,
            ownerUserId: values.ownerUserId,
          });
          setNotice(`Đã tạo nhà bán “${values.displayName.trim()}”.`);
          await list.reload();
        }}
      />

      <EntityFormModal
        open={Boolean(editing)}
        onClose={() => setEditing(null)}
        title="Cập nhật nhà bán"
        description="Cập nhật tên hiển thị, tên pháp lý và trạng thái nhà bán."
        fields={[
          { name: "displayName", label: "Tên hiển thị", required: true, fullWidth: true },
          { name: "legalName", label: "Tên pháp lý", fullWidth: true },
          {
            name: "accountStatus",
            label: "Trạng thái tài khoản",
            type: "select",
            options: SELLER_ACCOUNT_STATUSES.map((status) => ({
              value: status,
              label: status,
            })),
          },
          {
            name: "verificationStatus",
            label: "Trạng thái xác minh",
            type: "select",
            options: SELLER_VERIFICATION_STATUSES.map((status) => ({
              value: status,
              label: status,
            })),
          },
        ]}
        initialValues={{
          displayName: editing?.displayName || "",
          legalName: editing?.legalName || "",
          accountStatus: editing?.accountStatus || "ACTIVE",
          verificationStatus: editing?.verificationStatus || "VERIFIED",
        }}
        size="lg"
        onSubmit={async (values) => {
          await api.user.put(`/sellers/${editing.id}`, {
            displayName: values.displayName.trim(),
            legalName: values.legalName.trim() || null,
            accountStatus: values.accountStatus,
            verificationStatus: values.verificationStatus,
          });
          setNotice("Đã cập nhật nhà bán.");
          await list.reload();
        }}
      />

      <ConfirmModal
        open={Boolean(closing)}
        onClose={() => setClosing(null)}
        onConfirm={async () => {
          await api.user.delete(`/sellers/${closing.id}`);
          setNotice("Đã đóng nhà bán (soft-close).");
          await list.reload();
        }}
        title="Đóng nhà bán"
        description={
          closing
            ? `Đóng nhà bán “${closing.displayName}”? Trạng thái chuyển sang CLOSED nhưng dữ liệu vẫn được giữ lại.`
            : ""
        }
        confirmLabel="Đóng nhà bán"
      />
    </div>
  );
}
