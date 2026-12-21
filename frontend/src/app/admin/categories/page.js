"use client";

import { useMemo, useState } from "react";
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

export default function AdminCategoriesPage() {
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState(null);
  const [formOpen, setFormOpen] = useState(false);
  const [deleting, setDeleting] = useState(null);
  const [notice, setNotice] = useState("");

  const list = useAsync(
    () =>
      api.product.get(
        qs("/categories", { page, size: SIZE, sort: "displayOrder,asc" }),
      ),
    [page],
  );

  const all = useAsync(() => api.product.get("/categories?size=200&sort=displayOrder,asc"), []);

  const categoryMap = useMemo(() => {
    const map = new Map();
    (all.data?.content || []).forEach((category) => map.set(category.id, category));
    return map;
  }, [all.data]);

  const parentOptions = (all.data?.content || [])
    .filter((category) => category.id !== editing?.id)
    .map((category) => ({ value: category.id, label: category.name }));

  const fields = [
    { name: "name", label: "Tên danh mục", required: true },
    {
      name: "slug",
      label: "Slug",
      required: true,
      help: "Duy nhất, dùng cho URL.",
    },
    {
      name: "parentCategoryId",
      label: "Danh mục cha",
      type: "select",
      options: parentOptions,
      placeholder: "— Không có danh mục cha —",
    },
    {
      name: "displayOrder",
      label: "Thứ tự hiển thị",
      type: "number",
      min: 0,
      defaultValue: 0,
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
        title="Danh mục"
        description="Quản lý cây danh mục, trạng thái hiển thị và các đề xuất cần kiểm duyệt."
        actions={
          <Button
            onClick={() => {
              setEditing(null);
              setFormOpen(true);
            }}
          >
            <Icon name="plus" size={16} />
            Thêm danh mục
          </Button>
        }
      />

      {notice && (
        <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>
          {notice}
        </Alert>
      )}
      {(list.error || all.error) && (
        <Alert tone="danger" className="mt-5">
          {(list.error || all.error).message}
        </Alert>
      )}

      <Alert tone="info" className="mt-5" title="Kiểm duyệt ngay tại danh sách">
        Danh mục mới được tạo ở trạng thái PENDING_REVIEW. Admin có thể phê duyệt hoặc từ chối tại mục Hàng chờ kiểm duyệt.
      </Alert>

      <Card className="mt-6 overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 px-5 py-4">
          <div className="text-sm text-slate-500">
            Tổng cộng{" "}
            <span className="font-semibold text-slate-800">
              {list.data?.totalElements === undefined
                ? "—"
                : formatNumber(list.data.totalElements)}
            </span>{" "}
            danh mục
          </div>
          <Button variant="secondary" size="sm" loading={list.loading} onClick={() => list.reload()}>
            {!list.loading && <Icon name="refresh" size={14} />}
            Làm mới
          </Button>
        </div>

        <NanoReveal
          loading={list.loading}
          className="p-5"
          label="Đang tải danh mục…"
          skeleton={<AdminTableSkeleton rows={6} cols={7} compactBanner label="Đang tải danh mục…" />}
        >
        {list.data?.content?.length ? (
          <>
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Danh mục</th>
                    <th>Slug</th>
                    <th>Danh mục cha</th>
                    <th>Thứ tự</th>
                    <th>Trạng thái</th>
                    <th>Hoạt động</th>
                    <th className="text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {list.data.content.map((category) => (
                    <tr key={category.id}>
                      <td>
                        <div className="font-semibold text-slate-900">{category.name}</div>
                        <div className="mt-0.5 max-w-xs truncate text-xs text-slate-400">
                          {category.description || "—"}
                        </div>
                      </td>
                      <td>
                        <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-600">
                          {category.slug}
                        </code>
                      </td>
                      <td>
                        {category.parentCategoryId ? (
                          <Badge tone="slate">
                            {categoryMap.get(category.parentCategoryId)?.name ||
                              category.parentCategoryId.slice(0, 8)}
                          </Badge>
                        ) : (
                          <span className="text-xs text-slate-400">Gốc</span>
                        )}
                      </td>
                      <td className="text-sm text-slate-600">{category.displayOrder}</td>
                      <td>
                        <div className="flex flex-wrap items-center gap-1.5">
                          <StatusBadge status={category.approvalStatus} />
                          <ModerationRowActions
                            resource="categories"
                            item={{ id: category.id, name: category.name, status: category.approvalStatus }}
                            onUpdated={list.reload}
                          />
                        </div>
                      </td>
                      <td>
                        <span
                          className={`inline-flex items-center gap-1.5 text-xs font-medium ${
                            category.active ? "text-emerald-700" : "text-slate-500"
                          }`}
                        >
                          <span
                            className={`h-1.5 w-1.5 rounded-full ${
                              category.active ? "bg-emerald-500" : "bg-slate-400"
                            }`}
                          />
                          {category.active ? "Có" : "Không"}
                        </span>
                      </td>
                      <td>
                        <div className="flex justify-end gap-1">
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2"
                            onClick={() => {
                              setEditing(category);
                              setFormOpen(true);
                            }}
                            aria-label={`Sửa ${category.name}`}
                          >
                            <Icon name="edit" size={15} />
                          </button>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                            onClick={() => setDeleting(category)}
                            aria-label={`Xoá ${category.name}`}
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
              icon="grid"
              title="Chưa có danh mục"
              description="Tạo danh mục gốc trước, sau đó có thể thêm danh mục con."
              action={
                <Button
                  size="sm"
                  onClick={() => {
                    setEditing(null);
                    setFormOpen(true);
                  }}
                >
                  <Icon name="plus" size={14} />
                  Thêm danh mục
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
        title={editing ? "Sửa danh mục" : "Thêm danh mục"}
        description="Chọn danh mục cha nếu đây là danh mục con. Thứ tự hiển thị dùng để sắp xếp trên cửa hàng."
        fields={fields}
        initialValues={{
          name: editing?.name || "",
          slug: editing?.slug || "",
          parentCategoryId: editing?.parentCategoryId || "",
          displayOrder: editing?.displayOrder ?? 0,
          description: editing?.description || "",
          active: editing?.active ?? true,
        }}
        onSubmit={async (values) => {
          const payload = {
            parentCategoryId: values.parentCategoryId || null,
            name: values.name.trim(),
            slug: values.slug.trim(),
            description: values.description.trim() || null,
            displayOrder: Math.max(0, Number(values.displayOrder) || 0),
            ...(editing ? { active: Boolean(values.active) } : {}),
          };
          if (editing) {
            await api.product.put(`/categories/${editing.id}`, payload);
            setNotice(`Đã cập nhật danh mục “${payload.name}”.`);
          } else {
            await api.product.post("/categories", payload);
            setNotice(`Đã tạo danh mục “${payload.name}”.`);
          }
          await Promise.all([list.reload(), all.reload()]);
        }}
      />

      <ConfirmModal
        open={Boolean(deleting)}
        onClose={() => setDeleting(null)}
        onConfirm={async () => {
          await api.product.delete(`/categories/${deleting.id}`);
          setNotice(`Đã xoá danh mục “${deleting.name}”.`);
          await Promise.all([list.reload(), all.reload()]);
        }}
        title="Xoá danh mục"
        description={
          deleting
            ? `Bạn chắc chắn muốn xoá “${deleting.name}”? Thao tác sẽ thất bại nếu còn danh mục con hoặc sản phẩm tham chiếu.`
            : ""
        }
        confirmLabel="Xoá danh mục"
      />
    </div>
  );
}
