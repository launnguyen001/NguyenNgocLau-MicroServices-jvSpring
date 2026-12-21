"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import ModerationRowActions from "@/components/admin/moderation-row-actions";
import { AdminTableSkeleton, NanoReveal } from "@/components/nano-loading";
import {
  Alert,
  Button,
  Card,
  ConfirmModal,
  EmptyState,
  EntityFormModal,
  Input,
  PageHeader,
  Pagination,
  StatusBadge,
} from "@/components/ui";
import ApprovalModal, {
  approvalActionLabel,
} from "@/components/admin/approval-modal";
import { useAsync, useDebouncedValue } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatNumber, shortId } from "@/lib/format";

const SIZE = 10;

export default function AdminProductsPage() {
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [editing, setEditing] = useState(null);
  const [formOpen, setFormOpen] = useState(false);
  const [deleting, setDeleting] = useState(null);
  const [approval, setApproval] = useState(null);
  const [notice, setNotice] = useState("");
  const debouncedSearch = useDebouncedValue(search.trim(), 400);

  const options = useAsync(async () => {
    const [brands, categories, sellers] = await Promise.all([
      api.product.get("/brands?size=200&sort=name,asc"),
      api.product.get("/categories?size=200&sort=displayOrder,asc"),
      api.user.get("/sellers?size=200&sort=createdAt,desc").catch(() => null),
    ]);
    return {
      brands: brands?.content || [],
      categories: categories?.content || [],
      sellers: sellers?.content || [],
    };
  }, []);

  const list = useAsync(
    async () => {
      if (debouncedSearch) {
        try {
          return await api.product.get(
            qs("/products/search", {
              q: debouncedSearch,
              page,
              size: SIZE,
            }),
          );
        } catch (error) {
          if (error?.status !== 503 && error?.status !== 0) throw error;
          const fallback = await api.product.get("/products?size=100&sort=createdAt,desc");
          const needle = debouncedSearch.toLowerCase();
          const content = (fallback.content || []).filter((item) =>
            `${item.name} ${item.slug} ${item.description || ""}`
              .toLowerCase()
              .includes(needle),
          );
          return {
            ...fallback,
            content,
            totalElements: content.length,
            totalPages: 1,
            number: 0,
          };
        }
      }
      return api.product.get(
        qs("/products", { page, size: SIZE, sort: "createdAt,desc" }),
      );
    },
    [page, debouncedSearch],
  );

  const brandMap = useMemo(() => {
    const map = new Map();
    (options.data?.brands || []).forEach((item) => map.set(item.id, item));
    return map;
  }, [options.data]);

  const categoryMap = useMemo(() => {
    const map = new Map();
    (options.data?.categories || []).forEach((item) => map.set(item.id, item));
    return map;
  }, [options.data]);

  const sellerMap = useMemo(() => new Map(
    (options.data?.sellers || []).map((seller) => [seller.id, seller]),
  ), [options.data]);

  const fields = [
    {
      name: "brandId",
      label: "Thương hiệu",
      type: "select",
      required: true,
      options: (options.data?.brands || []).map((brand) => ({
        value: brand.id,
        label: brand.name,
      })),
    },
    {
      name: "categoryId",
      label: "Danh mục",
      type: "select",
      required: true,
      options: (options.data?.categories || []).map((category) => ({
        value: category.id,
        label: category.name,
      })),
    },
    { name: "name", label: "Tên sản phẩm", required: true, fullWidth: true },
    {
      name: "slug",
      label: "Slug",
      required: true,
      help: "Duy nhất trong toàn catalog.",
      fullWidth: true,
    },
    {
      name: "description",
      label: "Mô tả",
      type: "textarea",
      rows: 5,
      fullWidth: true,
    },
  ];

  return (
    <div>
      <PageHeader
        eyebrow="Catalog"
        title="Sản phẩm"
        description="Quản lý sản phẩm catalog và xử lý trạng thái duyệt trực tiếp trên danh sách."
        actions={
          <>
            <Link href="/admin/brands" className="btn btn-secondary">
              <Icon name="tag" size={16} />
              Thương hiệu
            </Link>
            <Button
              onClick={() => {
                setEditing(null);
                setFormOpen(true);
              }}
            >
              <Icon name="plus" size={16} />
              Thêm sản phẩm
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
      {options.error && (
        <Alert tone="warning" className="mt-5">
          Không tải được brand/category: {options.error.message}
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
            <Input
              value={search}
              onChange={(event) => {
                setSearch(event.target.value);
                setPage(0);
              }}
              className="pl-9"
              placeholder="Tìm theo tên, slug, mô tả…"
            />
          </div>
          <div className="flex items-center gap-2">
            <span className="text-xs text-slate-500">
              {list.data?.totalElements === undefined
                ? "—"
                : formatNumber(list.data.totalElements)}{" "}
              sản phẩm
            </span>
            <Button variant="secondary" size="sm" loading={list.loading} onClick={() => list.reload()}>
              {!list.loading && <Icon name="refresh" size={14} />}
              Làm mới
            </Button>
          </div>
        </div>

        <NanoReveal
          loading={list.loading}
          className="p-5"
          label="Đang tải danh sách sản phẩm…"
          skeleton={<AdminTableSkeleton rows={6} cols={6} compactBanner label="Đang tải sản phẩm…" />}
        >
        {list.data?.content?.length ? (
          <>
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Sản phẩm</th>
                    <th>Thương hiệu</th>
                    <th>Danh mục</th>
                    <th>Trạng thái</th>
                    <th>Cập nhật</th>
                    <th className="text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {list.data.content.map((product) => (
                    <tr key={product.id}>
                      <td>
                        <div className="font-semibold text-slate-900">{product.name}</div>
                        <div className="mt-0.5 max-w-md truncate text-xs text-slate-400">
                          {product.slug} · {product.id.slice(0, 8)}
                        </div>
                      </td>
                      <td className="text-sm">
                        {brandMap.get(product.brandId)?.name || (
                          <span className="text-slate-400">—</span>
                        )}
                      </td>
                      <td className="text-sm">
                        {categoryMap.get(product.categoryId)?.name || (
                          <span className="text-slate-400">—</span>
                        )}
                      </td>
                      <td>
                        <StatusBadge status={product.approvalStatus} />
                        {product.approvalStatus === "APPROVED" && (
                          <div className="mt-1"><ModerationRowActions resource="products" item={{ id: product.id, name: product.name, status: product.approvalStatus }} onUpdated={list.reload} /></div>
                        )}
                        {product.submittedBySellerId && (
                          <div className="mt-1 text-[10px] text-slate-400">
                            {sellerMap.get(product.submittedBySellerId)?.displayName || `Seller ${shortId(product.submittedBySellerId, 8)}`} đề xuất
                          </div>
                        )}
                      </td>
                      <td className="text-xs text-slate-500">
                        {formatDateTime(product.updatedAt)}
                      </td>
                      <td>
                        <div className="flex justify-end gap-1">
                          <Link
                            href={`/products/${product.id}`}
                            target="_blank"
                            className="btn btn-ghost btn-sm px-2"
                            aria-label="Xem trên cửa hàng"
                          >
                            <Icon name="external" size={15} />
                          </Link>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2"
                            onClick={() => {
                              setEditing(product);
                              setFormOpen(true);
                            }}
                            aria-label={`Sửa ${product.name}`}
                          >
                            <Icon name="edit" size={15} />
                          </button>

                          {["PENDING_REVIEW", "REJECTED", "SUSPENDED"].includes(product.approvalStatus) && (
                            <Button
                              size="sm"
                              onClick={() =>
                                setApproval({
                                  item: product,
                                  initialStatus: "APPROVED",
                                })
                              }
                            >
                              <Icon name="check" size={14} />
                              {product.approvalStatus === "REJECTED"
                                ? "Duyệt lại"
                                : "Duyệt"}
                            </Button>
                          )}

                          {["PENDING_REVIEW", "REJECTED", "SUSPENDED"].includes(product.approvalStatus) && (
                            <button
                              type="button"
                              className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                              onClick={() =>
                                setApproval({
                                  item: product,
                                  initialStatus: "REJECTED",
                                })
                              }
                              aria-label={`Từ chối ${product.name}`}
                              title="Từ chối sản phẩm"
                            >
                              <Icon name="close" size={15} />
                            </button>
                          )}

                          <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                            onClick={() => setDeleting(product)}
                            aria-label={`Xoá ${product.name}`}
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
              icon="box"
              title={debouncedSearch ? "Không tìm thấy sản phẩm" : "Chưa có sản phẩm"}
              description={
                debouncedSearch
                  ? "Thử từ khoá khác."
                  : "Tạo thương hiệu và danh mục trước, sau đó thêm sản phẩm."
              }
              action={
                <Button
                  size="sm"
                  onClick={() => {
                    setEditing(null);
                    setFormOpen(true);
                  }}
                >
                  <Icon name="plus" size={14} />
                  Thêm sản phẩm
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
        title={editing ? "Sửa sản phẩm" : "Thêm sản phẩm"}
        description="Product Service yêu cầu brandId và categoryId đã tồn tại."
        fields={fields}
        initialValues={{
          brandId: editing?.brandId || "",
          categoryId: editing?.categoryId || "",
          name: editing?.name || "",
          slug: editing?.slug || "",
          description: editing?.description || "",
        }}
        size="lg"
        onSubmit={async (values) => {
          const payload = {
            brandId: values.brandId,
            categoryId: values.categoryId,
            name: values.name.trim(),
            slug: values.slug.trim(),
            description: values.description.trim() || null,
          };
          if (editing) {
            await api.product.put(`/products/${editing.id}`, payload);
            setNotice(`Đã cập nhật sản phẩm “${payload.name}”.`);
          } else {
            await api.product.post("/products", payload);
            setNotice(`Đã tạo sản phẩm “${payload.name}” (PENDING_REVIEW).`);
          }
          await list.reload();
        }}
      />

      <ApprovalModal
        open={Boolean(approval)}
        onClose={() => setApproval(null)}
        subject={
          approval
            ? `${approval.item.name} · ${approval.item.slug}`
            : ""
        }
        entityLabel="sản phẩm"
        currentStatus={approval?.item?.approvalStatus}
        initialStatus={approval?.initialStatus || "APPROVED"}
        options={[
          { value: "APPROVED", label: "Duyệt — hiển thị công khai" },
          { value: "REJECTED", label: "Từ chối — yêu cầu chỉnh sửa" },
        ]}
        help="Chỉ sản phẩm đã duyệt và đang hoạt động mới có thể dùng để tạo listing."
        onSubmit={async ({ status, reason }) => {
          await api.product.patch(`/products/${approval.item.id}/approval`, {
            approvalStatus: status,
            ...(status === "REJECTED" ? { rejectionReason: reason } : {}),
          });
          setNotice(
            `${approvalActionLabel(status)} sản phẩm “${approval.item.name}”.`,
          );
          await list.reload();
        }}
      />

      <ConfirmModal
        open={Boolean(deleting)}
        onClose={() => setDeleting(null)}
        onConfirm={async () => {
          await api.product.delete(`/products/${deleting.id}`);
          setNotice(`Đã xoá sản phẩm “${deleting.name}”.`);
          await list.reload();
        }}
        title="Xoá sản phẩm"
        description={
          deleting
            ? `Bạn chắc chắn muốn xoá “${deleting.name}”? Dữ liệu search index cũng sẽ được xoá sau khi transaction commit.`
            : ""
        }
        confirmLabel="Xoá sản phẩm"
      />
    </div>
  );
}
