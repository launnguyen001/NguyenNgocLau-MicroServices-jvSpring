"use client";

import { useState } from "react";
import Icon from "@/components/icons";
import ModerationRowActions from "@/components/admin/moderation-row-actions";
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
  StatusBadge,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatNumber } from "@/lib/format";

const SIZE = 10;

export default function AdminBrandsPage() {
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState(null);
  const [formOpen, setFormOpen] = useState(false);
  const [deleting, setDeleting] = useState(null);
  const [notice, setNotice] = useState("");

  const { data, loading, error, reload } = useAsync(
    () =>
      api.product.get(
        qs("/brands", { page, size: SIZE, sort: "createdAt,desc" }),
      ),
    [page],
  );

  const fields = [
    { name: "name", label: "Tên thương hiệu", required: true },
    {
      name: "slug",
      label: "Slug",
      required: true,
      help: "Duy nhất, dùng cho URL (ví dụ: apple, samsung).",
    },
    {
      name: "description",
      label: "Mô tả",
      type: "textarea",
      fullWidth: true,
    },
    ...(editing
      ? [{ name: "active", label: "Đang hoạt động", type: "checkbox" }]
      : []),
  ];

  return (
    <div>
      <PageHeader
        eyebrow="Catalog"
        title="Thương hiệu"
        description="Theo dõi thương hiệu trong catalog và duyệt đề xuất ngay trên danh sách."
        actions={
          <Button
            onClick={() => {
              setEditing(null);
              setFormOpen(true);
            }}
          >
            <Icon name="plus" size={16} />
            Thêm thương hiệu
          </Button>
        }
      />

      {notice && (
        <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>
          {notice}
        </Alert>
      )}
      {error && (
        <Alert tone="danger" className="mt-5">
          {error.message}
        </Alert>
      )}

      <Alert tone="info" className="mt-5" title="Kiểm duyệt ngay tại danh sách">
        Duyệt trực tiếp mục đang chờ; từ chối hoặc tạm ngưng sẽ yêu cầu nhập phản hồi cho người gửi.
      </Alert>

      <Card className="mt-6 overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 px-5 py-4">
          <div className="text-sm text-slate-500">
            Tổng cộng{" "}
            <span className="font-semibold text-slate-800">
              {data?.totalElements === undefined
                ? "—"
                : formatNumber(data.totalElements)}
            </span>{" "}
            thương hiệu
          </div>
          <Button variant="secondary" size="sm" loading={loading} onClick={() => reload()}>
            {!loading && <Icon name="refresh" size={14} />}
            Làm mới
          </Button>
        </div>

        <NanoReveal
          loading={loading}
          className="p-5"
          label="Đang tải thương hiệu…"
          skeleton={<AdminTableSkeleton rows={6} cols={6} compactBanner label="Đang tải thương hiệu…" />}
        >
        {data?.content?.length ? (
          <>
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Tên</th>
                    <th>Slug</th>
                    <th>Trạng thái</th>
                    <th>Hoạt động</th>
                    <th>Cập nhật</th>
                    <th className="text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {data.content.map((brand) => (
                    <tr key={brand.id}>
                      <td>
                        <div className="font-semibold text-slate-900">{brand.name}</div>
                        <div className="mt-0.5 max-w-xs truncate text-xs text-slate-400">
                          {brand.description || brand.id}
                        </div>
                      </td>
                      <td>
                        <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-600">
                          {brand.slug}
                        </code>
                      </td>
                      <td>
                        <div className="flex flex-wrap items-center gap-1.5">
                          <StatusBadge status={brand.approvalStatus} />
                          <ModerationRowActions
                            resource="brands"
                            item={{ id: brand.id, name: brand.name, status: brand.approvalStatus }}
                            onUpdated={reload}
                          />
                        </div>
                      </td>
                      <td>
                        <span
                          className={`inline-flex items-center gap-1.5 text-xs font-medium ${
                            brand.active ? "text-emerald-700" : "text-slate-500"
                          }`}
                        >
                          <span
                            className={`h-1.5 w-1.5 rounded-full ${
                              brand.active ? "bg-emerald-500" : "bg-slate-400"
                            }`}
                          />
                          {brand.active ? "Có" : "Không"}
                        </span>
                      </td>
                      <td className="text-xs text-slate-500">
                        {formatDateTime(brand.updatedAt)}
                      </td>
                      <td>
                        <div className="flex justify-end gap-1">
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2"
                            onClick={() => {
                              setEditing(brand);
                              setFormOpen(true);
                            }}
                            aria-label={`Sửa ${brand.name}`}
                          >
                            <Icon name="edit" size={15} />
                          </button>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                            onClick={() => setDeleting(brand)}
                            aria-label={`Xoá ${brand.name}`}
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
                page={data.number}
                totalPages={data.totalPages}
                onPageChange={setPage}
              />
            </div>
          </>
        ) : (
          <div>
            <EmptyState
              icon="tag"
              title="Chưa có thương hiệu"
              description="Thêm thương hiệu đầu tiên để sử dụng khi tạo sản phẩm."
              action={
                <Button
                  size="sm"
                  onClick={() => {
                    setEditing(null);
                    setFormOpen(true);
                  }}
                >
                  <Icon name="plus" size={14} />
                  Thêm thương hiệu
                </Button>
              }
            />
          </div>
        )}
        </NanoReveal>
      </Card>

      <EntityFormModal
        open={formOpen}
        onClose={() => {
          setFormOpen(false);
          setEditing(null);
        }}
        title={editing ? "Sửa thương hiệu" : "Thêm thương hiệu"}
        description={
          editing
          ? "Cập nhật thông tin hiển thị và trạng thái hoạt động của thương hiệu."
            : "Tạo thương hiệu mới trong catalog."
        }
        fields={fields}
        initialValues={{
          name: editing?.name || "",
          slug: editing?.slug || "",
          description: editing?.description || "",
          active: editing?.active ?? true,
        }}
        onSubmit={async (values) => {
          const payload = {
            name: values.name.trim(),
            slug: values.slug.trim(),
            description: values.description.trim() || null,
            ...(editing ? { active: Boolean(values.active) } : {}),
          };
          if (editing) {
            await api.product.put(`/brands/${editing.id}`, payload);
            setNotice(`Đã cập nhật thương hiệu “${payload.name}”.`);
          } else {
            await api.product.post("/brands", payload);
            setNotice(`Đã tạo thương hiệu “${payload.name}”.`);
          }
          await reload();
        }}
      />

      <ConfirmModal
        open={Boolean(deleting)}
        onClose={() => setDeleting(null)}
        onConfirm={async () => {
          await api.product.delete(`/brands/${deleting.id}`);
          setNotice(`Đã xoá thương hiệu “${deleting.name}”.`);
          await reload();
        }}
        title="Xoá thương hiệu"
        description={
          deleting
            ? `Bạn chắc chắn muốn xoá “${deleting.name}”? Thao tác sẽ thất bại nếu còn sản phẩm tham chiếu thương hiệu này.`
            : ""
        }
        confirmLabel="Xoá thương hiệu"
      />
    </div>
  );
}
