"use client";

import Link from "next/link";
import { useState } from "react";
import Icon from "@/components/icons";
import {
  Alert,
  Avatar,
  Badge,
  Button,
  Card,
  ConfirmModal,
  EmptyState,
  EntityFormModal,
  LoadingPanel,
  PageHeader,
  Pagination,
  StatusBadge,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatNumber, shortId, valueOrDash } from "@/lib/format";

const SIZE = 12;

const ACCOUNT_STATUSES = ["ACTIVE", "LOCKED", "SUSPENDED", "CLOSED"];

export default function AdminUsersPage() {
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [createOpen, setCreateOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [closing, setClosing] = useState(null);
  const [notice, setNotice] = useState("");

  const list = useAsync(
    () =>
      api.user.get(
        qs("/users", { page, size: SIZE, sort: "createdAt,desc" }),
      ),
    [page],
  );

  const needle = search.trim().toLowerCase();
  const rows = (list.data?.content || []).filter((user) => {
    if (!needle) return true;
    return `${user.displayName || ""} ${user.email || ""} ${user.phoneE164 || ""} ${
      user.id
    }`
      .toLowerCase()
      .includes(needle);
  });

  return (
    <div>
      <PageHeader
        eyebrow="Tổ chức"
        title="Người dùng"
        description="CRUD /api/v1/users. DELETE là soft-close: trạng thái chuyển sang CLOSED, không xoá dữ liệu."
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

      <Card className="mt-6 overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4">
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

        {list.loading ? (
          <div className="p-5">
            <LoadingPanel label="Đang tải người dùng…" rows={4} />
          </div>
        ) : rows.length ? (
          <>
            <div className="overflow-x-auto">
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
                        <StatusBadge status={user.accountStatus} />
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
            <div className="border-t border-slate-100 px-5 py-4">
              <Pagination
                page={list.data.number}
                totalPages={list.data.totalPages}
                onPageChange={setPage}
              />
            </div>
          </>
        ) : (
          <div className="p-5">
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
      </Card>

      <EntityFormModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Thêm người dùng"
        description="POST /users tạo user và profile ban đầu. API này không đặt mật khẩu đăng nhập."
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
        description="PUT /users/{id} chỉ cho phép email, số điện thoại và trạng thái tài khoản."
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
        DELETE /users/&#123;id&#125; chuyển trạng thái sang CLOSED.
      </div>
    </div>
  );
}
