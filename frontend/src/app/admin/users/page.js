"use client";

import Link from "next/link";
import { useState } from "react";
import Icon from "@/components/icons";
import { AdminTableSkeleton, NanoReveal } from "@/components/nano-loading";
import {
  Alert,
  Avatar,
  Badge,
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
import { formatDateTime, formatNumber, shortId, valueOrDash } from "@/lib/format";

const SIZE = 12;

const ACCOUNT_STATUSES = ["ACTIVE", "LOCKED", "SUSPENDED", "CLOSED"];
const INLINE_ACCOUNT_STATUSES = ["ACTIVE", "LOCKED", "SUSPENDED"];

export default function AdminUsersPage() {
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [createOpen, setCreateOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [closing, setClosing] = useState(null);
  const [notice, setNotice] = useState("");
  const [statusBusy, setStatusBusy] = useState("");
  const [statusError, setStatusError] = useState("");

  const list = useAsync(
    () =>
      api.user.get(
        qs("/users", { page, size: SIZE, sort: "createdAt,desc" }),
      ),
    [page],
  );

  const needle = search.trim().toLowerCase();
  const rows = (list.data?.content || []).filter((user) => {
    if (statusFilter && user.accountStatus !== statusFilter) return false;
    if (!needle) return true;
    return `${user.displayName || ""} ${user.email || ""} ${user.phoneE164 || ""} ${
      user.id
    }`
      .toLowerCase()
      .includes(needle);
  });

  async function updateAccountStatus(user, accountStatus) {
    setStatusBusy(user.id);
    setStatusError("");
    try {
      await api.user.put(`/users/${user.id}`, {
        email: user.email || null,
        phoneE164: user.phoneE164 || null,
        accountStatus,
      });
      setNotice(`Đã chuyển trạng thái tài khoản sang ${accountStatus}.`);
      await list.reload();
    } catch (error) {
      setStatusError(error.message || "Không cập nhật được trạng thái tài khoản.");
    } finally {
      setStatusBusy("");
    }
  }

  return (
    <div>
      <PageHeader
        eyebrow="Tổ chức"
        title="Người dùng"
        description="Quản lý tài khoản, cập nhật trạng thái trực tiếp trên danh sách và xem hồ sơ chi tiết khi cần."
        actions={
          <>
            <Button variant="secondary" onClick={() => list.reload()}>
              <Icon name="refresh" size={16} />
              Làm mới
            </Button>
            <Button onClick={() => setCreateOpen(true)}>
              <Icon name="plus" size={16} />
              Thêm người dùng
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

      <Card className="mt-6 overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4">
          <div className="flex w-full flex-col gap-2 sm:flex-row sm:items-center">
          <div className="relative w-full max-w-sm">
            <Icon
              name="search"
              size={16}
              className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400"
            />
            <input
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              className="input pl-9"
              placeholder="Lọc theo tên, email, điện thoại, ID…"
            />
          </div>
          <Select className="w-full sm:w-44" aria-label="Lọc trạng thái tài khoản" value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}>
            <option value="">Mọi trạng thái</option>
            {ACCOUNT_STATUSES.map((status) => <option key={status} value={status}>{status}</option>)}
          </Select>
          </div>
          <div className="text-sm text-slate-500">
            Tổng cộng{" "}
            <span className="font-semibold text-slate-800">
              {list.data?.totalElements === undefined
                ? "—"
                : formatNumber(list.data.totalElements)}
            </span>{" "}
            người dùng
          </div>
        </div>

        <NanoReveal
          loading={list.loading}
          className="p-5"
          label="Đang tải người dùng…"
          skeleton={<AdminTableSkeleton rows={6} cols={5} avatar compactBanner label="Đang tải người dùng…" />}
        >
        {rows.length ? (
          <>
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Người dùng</th>
                    <th>Liên hệ</th>
                    <th>Trạng thái</th>
                    <th>Tạo lúc</th>
                    <th className="text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {rows.map((user) => (
                    <tr key={user.id}>
                      <td>
                        <div className="flex items-center gap-3">
                          <Avatar
                            name={user.displayName || user.email || user.id}
                            src={user.avatarUrl}
                            size={38}
                          />
                          <div className="min-w-0">
                            <Link
                              href={`/admin/users/${user.id}`}
                              className="block truncate font-semibold text-slate-900 hover:text-brand-700"
                            >
                              {user.displayName || "Chưa đặt tên"}
                            </Link>
                            <div className="mt-0.5 font-mono text-[10px] text-slate-400">
                              {shortId(user.id, 12)}
                            </div>
                          </div>
                        </div>
                      </td>
                      <td className="text-sm">
                        <div className="text-slate-700">{valueOrDash(user.email)}</div>
                        <div className="text-xs text-slate-500">
                          {valueOrDash(user.phoneE164)}
                        </div>
                      </td>
                      <td>
                        <div className="space-y-1.5">
                          <StatusBadge status={user.accountStatus} />
                          {user.accountStatus !== "CLOSED" && (
                            <Select className="h-8 w-36 text-xs" aria-label={`Đổi trạng thái ${user.displayName || user.email}`} value={user.accountStatus} disabled={statusBusy === user.id} onChange={(event) => updateAccountStatus(user, event.target.value)}>
                              {INLINE_ACCOUNT_STATUSES.map((status) => <option key={status} value={status}>{status}</option>)}
                            </Select>
                          )}
                        </div>
                      </td>
                      <td className="text-xs text-slate-500">
                        {formatDateTime(user.createdAt)}
                      </td>
                      <td>
                        <div className="flex justify-end gap-1">
                          <Link
                            href={`/admin/users/${user.id}`}
                            className="btn btn-ghost btn-sm px-2"
                            aria-label="Mở hồ sơ người dùng"
                          >
                            <Icon name="eye" size={15} />
                          </Link>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2"
                            onClick={() => setEditing(user)}
                            aria-label="Sửa tài khoản"
                          >
                            <Icon name="edit" size={15} />
                          </button>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50 disabled:opacity-40"
                            onClick={() => setClosing(user)}
                            disabled={user.accountStatus === "CLOSED"}
                            aria-label="Đóng tài khoản"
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
              icon="users"
              title={needle ? "Không tìm thấy người dùng" : "Chưa có người dùng"}
              description={
                needle
                  ? "Từ khoá chỉ lọc trong trang hiện tại vì API chưa hỗ trợ tìm kiếm."
                  : "Tạo người dùng đầu tiên hoặc đăng nhập bằng tài khoản demo."
              }
              action={
                <Button size="sm" onClick={() => setCreateOpen(true)}>
                  <Icon name="plus" size={14} />
                  Thêm người dùng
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
        title="Thêm người dùng"
        description="Tạo hồ sơ người dùng. Thông tin đăng nhập được thiết lập riêng theo quy trình tài khoản."
        fields={[
          { name: "displayName", label: "Tên hiển thị", required: true, fullWidth: true },
          { name: "email", label: "Email", type: "email" },
          {
            name: "phoneE164",
            label: "Điện thoại (E.164)",
            placeholder: "+84901234567",
            help: "Bắt đầu bằng + và mã quốc gia, 8–15 chữ số.",
          },
        ]}
        initialValues={{ displayName: "", email: "", phoneE164: "" }}
        size="lg"
        submitLabel="Tạo người dùng"
        onSubmit={async (values) => {
          await api.user.post("/users", {
            displayName: values.displayName.trim(),
            email: values.email.trim() || null,
            phoneE164: values.phoneE164.trim() || null,
          });
          setNotice(`Đã tạo người dùng “${values.displayName.trim()}”.`);
          await list.reload();
        }}
      />

      <EntityFormModal
        open={Boolean(editing)}
        onClose={() => setEditing(null)}
        title="Cập nhật tài khoản"
        description="Cập nhật thông tin liên hệ hoặc trạng thái tài khoản."
        fields={[
          { name: "email", label: "Email", type: "email" },
          {
            name: "phoneE164",
            label: "Điện thoại (E.164)",
            placeholder: "+84901234567",
          },
          {
            name: "accountStatus",
            label: "Trạng thái",
            type: "select",
            options: ACCOUNT_STATUSES.map((status) => ({
              value: status,
              label: status,
            })),
          },
        ]}
        initialValues={{
          email: editing?.email || "",
          phoneE164: editing?.phoneE164 || "",
          accountStatus: editing?.accountStatus || "ACTIVE",
        }}
        size="lg"
        onSubmit={async (values) => {
          await api.user.put(`/users/${editing.id}`, {
            email: values.email.trim() || null,
            phoneE164: values.phoneE164.trim() || null,
            accountStatus: values.accountStatus,
          });
          setNotice("Đã cập nhật tài khoản người dùng.");
          await list.reload();
        }}
      />

      <ConfirmModal
        open={Boolean(closing)}
        onClose={() => setClosing(null)}
        onConfirm={async () => {
          await api.user.delete(`/users/${closing.id}`);
          setNotice("Đã đóng tài khoản (soft-close).");
          await list.reload();
        }}
        title="Đóng tài khoản"
        description={
          closing
            ? `Đóng tài khoản “${
                closing.displayName || closing.email || shortId(closing.id)
              }”? Trạng thái sẽ chuyển sang CLOSED nhưng dữ liệu vẫn được giữ lại.`
            : ""
        }
        confirmLabel="Đóng tài khoản"
      />

      <div className="mt-4 flex items-center gap-2 text-xs text-slate-400">
        <Badge tone="slate">Soft-delete</Badge>
        Đóng tài khoản sẽ chuyển trạng thái sang CLOSED và giữ lại dữ liệu.
      </div>
    </div>
  );
}
