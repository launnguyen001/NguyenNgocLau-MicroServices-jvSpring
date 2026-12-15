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
  PageHeader,
  Pagination,
  StatusBadge,
} from "@/components/ui";
import ApprovalModal, {
  approvalActionLabel,
} from "@/components/admin/approval-modal";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatNumber, shortId } from "@/lib/format";

const SIZE = 10;

export default function AdminListingsPage() {
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState(null);
  const [formOpen, setFormOpen] = useState(false);
  const [deleting, setDeleting] = useState(null);
  const [approval, setApproval] = useState(null);
  const [notice, setNotice] = useState("");

  const list = useAsync(
    () =>
      api.product.get(
        qs("/listings", { page, size: SIZE, sort: "createdAt,desc" }),
      ),
    [page],
  );

  const options = useAsync(async () => {
    const [products, sellers] = await Promise.all([
      api.product.get("/products?size=200&sort=createdAt,desc"),
      api.user.get("/sellers?size=200&sort=displayName,asc"),
    ]);
    return {
      products: products?.content || [],
      sellers: sellers?.content || [],
    };
  }, []);

  const productMap = useMemo(() => {
    const map = new Map();
    (options.data?.products || []).forEach((item) => map.set(item.id, item));
    return map;
  }, [options.data]);

  const sellerMap = useMemo(() => {
    const map = new Map();
    (options.data?.sellers || []).forEach((item) => map.set(item.id, item));
    return map;
  }, [options.data]);

  const approvedProducts = (options.data?.products || []).filter(
    (product) => product.approvalStatus === "APPROVED",
  );

  const fields = editing
    ? [
        { name: "title", label: "Tiêu đề listing", required: false },
        {
          name: "description",
          label: "Mô tả",
          type: "textarea",
          rows: 5,
          fullWidth: true,
        },
      ]
    : [
        {
          name: "productId",
          label: "Sản phẩm",
          type: "select",
          required: true,
          options: approvedProducts.map((product) => ({
            value: product.id,
            label: `${product.name} — ${product.slug}`,
          })),
          help:
            "Chỉ sản phẩm APPROVED mới tạo được listing. Duyệt sản phẩm ở trang Sản phẩm trước khi tạo listing.",
          fullWidth: true,
        },
        {
          name: "sellerId",
          label: "Nhà bán",
          type: "select",
          required: true,
          options: (options.data?.sellers || []).map((seller) => ({
            value: seller.id,
            label: `${seller.displayName} — ${seller.accountStatus}/${seller.verificationStatus}`,
          })),
          help: "Seller phải ACTIVE và VERIFIED. Admin bỏ qua kiểm tra membership.",
          fullWidth: true,
        },
        { name: "title", label: "Tiêu đề listing" },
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
        title="Listing"
        description="Listing thuộc một seller cho một sản phẩm. Admin có thể duyệt/từ chối listing; chỉ listing DRAFT/REJECTED mới sửa được nội dung."
        actions={
          <Button
            onClick={() => {
              setEditing(null);
              setFormOpen(true);
            }}
          >
            <Icon name="plus" size={16} />
            Tạo listing
          </Button>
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
          Không tải được product/seller options: {options.error.message}
        </Alert>
      )}
      {approvedProducts.length === 0 && !options.loading && (
        <Alert tone="warning" className="mt-5" title="Chưa có sản phẩm APPROVED">
          Listing chỉ tạo được cho sản phẩm đã duyệt. Hãy sang{" "}
          <Link href="/admin/products" className="font-semibold underline">
            trang Sản phẩm
          </Link>{" "}
          để duyệt sản phẩm trước, sau đó quay lại tạo listing.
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
            listing
          </div>
          <Button variant="secondary" size="sm" loading={list.loading} onClick={() => list.reload()}>
            {!list.loading && <Icon name="refresh" size={14} />}
            Làm mới
          </Button>
        </div>

        <NanoReveal
          loading={list.loading}
          className="p-5"
          label="Đang tải listing…"
          skeleton={<AdminTableSkeleton rows={6} cols={6} compactBanner label="Đang tải listing…" />}
        >
        {list.data?.content?.length ? (
          <>
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Listing</th>
                    <th>Sản phẩm</th>
                    <th>Nhà bán</th>
                    <th>Trạng thái</th>
                    <th>Cập nhật</th>
                    <th className="text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {list.data.content.map((listing) => (
                    <tr key={listing.id}>
                      <td>
                        <Link
                          href={`/admin/listings/${listing.id}`}
                          className="font-semibold text-slate-900 hover:text-brand-700"
                        >
                          {listing.title || `Listing ${shortId(listing.id)}`}
                        </Link>
                        <div className="mt-0.5 max-w-xs truncate text-xs text-slate-400">
                          {listing.description || listing.id}
                        </div>
                      </td>
                      <td className="text-sm">
                        {productMap.get(listing.productId)?.name || (
                          <span className="font-mono text-xs text-slate-400">
                            {shortId(listing.productId)}
                          </span>
                        )}
                      </td>
                      <td className="text-sm">
                        {sellerMap.get(listing.sellerId)?.displayName || (
                          <span className="font-mono text-xs text-slate-400">
                            {shortId(listing.sellerId)}
                          </span>
                        )}
                      </td>
                      <td>
                        <StatusBadge status={listing.listingStatus} />
                        {listing.listingStatus === "APPROVED" && (
                          <div className="mt-1"><ModerationRowActions resource="listings" item={{ id: listing.id, title: listing.title, status: listing.listingStatus }} onUpdated={list.reload} /></div>
                        )}
                      </td>
                      <td className="text-xs text-slate-500">
                        {formatDateTime(listing.updatedAt)}
                      </td>
                      <td>
                        <div className="flex justify-end gap-1">
                          <Link
                            href={`/admin/listings/${listing.id}`}
                            className="btn btn-ghost btn-sm px-2"
                            aria-label="Mở chi tiết listing"
                          >
                            <Icon name="eye" size={15} />
                          </Link>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2"
                            onClick={() => {
                              setEditing(listing);
                              setFormOpen(true);
                            }}
                            aria-label="Sửa listing"
                          >
                            <Icon name="edit" size={15} />
                          </button>

                          {["PENDING_REVIEW", "REJECTED", "SUSPENDED", "PAUSED"].includes(listing.listingStatus) && (
                            <Button
                              size="sm"
                              onClick={() =>
                                setApproval({
                                  item: listing,
                                  initialStatus: "APPROVED",
                                })
                              }
                            >
                              <Icon name="check" size={14} />
                              {listing.listingStatus === "REJECTED"
                                ? "Duyệt lại"
                                : "Duyệt"}
                            </Button>
                          )}

                          {["PENDING_REVIEW", "REJECTED", "SUSPENDED"].includes(listing.listingStatus) && (
                            <button
                              type="button"
                              className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                              onClick={() =>
                                setApproval({
                                  item: listing,
                                  initialStatus: "REJECTED",
                                })
                              }
                              aria-label={`Từ chối listing ${
                                listing.title || shortId(listing.id)
                              }`}
                              title="Từ chối listing"
                            >
                              <Icon name="close" size={15} />
                            </button>
                          )}

                          <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                            onClick={() => setDeleting(listing)}
                            aria-label="Xoá listing"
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
              icon="store"
              title="Chưa có listing"
              description="Bạn cần một sản phẩm APPROVED và một seller ACTIVE/VERIFIED để tạo listing."
              action={
                <Button
                  size="sm"
                  onClick={() => {
                    setEditing(null);
                    setFormOpen(true);
                  }}
                >
                  <Icon name="plus" size={14} />
                  Tạo listing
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
        title={editing ? "Sửa listing" : "Tạo listing"}
        description={
          editing
            ? "Cập nhật tiêu đề và mô tả hiển thị của listing."
            : "Listing cần sản phẩm đã duyệt và nhà bán đủ điều kiện hoạt động."
        }
        fields={fields}
        initialValues={{
          productId: editing?.productId || "",
          sellerId: editing?.sellerId || "",
          title: editing?.title || "",
          description: editing?.description || "",
        }}
        size="lg"
        onSubmit={async (values) => {
          if (editing) {
            await api.product.put(`/listings/${editing.id}`, {
              title: values.title.trim() || null,
              description: values.description.trim() || null,
            });
            setNotice("Đã cập nhật listing.");
          } else {
            await api.product.post("/listings", {
              productId: values.productId,
              sellerId: values.sellerId,
              title: values.title.trim() || null,
              description: values.description.trim() || null,
            });
            setNotice("Đã tạo listing ở trạng thái DRAFT.");
          }
          await list.reload();
        }}
      />

      <ApprovalModal
        open={Boolean(approval)}
        onClose={() => setApproval(null)}
        subject={
          approval
            ? `${approval.item.title || `Listing ${shortId(approval.item.id)}`} · ${
                productMap.get(approval.item.productId)?.name ||
                shortId(approval.item.productId)
              }`
            : ""
        }
        entityLabel="listing"
        currentStatus={approval?.item?.listingStatus}
        initialStatus={approval?.initialStatus || "APPROVED"}
        options={approval?.item?.listingStatus === "PAUSED"
          ? [{ value: "APPROVED", label: "Mở lại listing" }]
          : [
              { value: "APPROVED", label: "Duyệt — hiển thị công khai" },
              { value: "REJECTED", label: "Từ chối — yêu cầu chỉnh sửa" },
            ]}
        help="Listing chỉ hiển thị trên cửa hàng khi được duyệt và sản phẩm liên kết đang hoạt động."
        onSubmit={async ({ status, reason }) => {
          await api.product.patch(`/listings/${approval.item.id}/status`, {
            listingStatus: status,
            ...(status === "REJECTED" ? { rejectionReason: reason } : {}),
          });
          setNotice(
            `${approvalActionLabel(status)} listing “${
              approval.item.title || shortId(approval.item.id)
            }”.`,
          );
          await list.reload();
        }}
      />

      <ConfirmModal
        open={Boolean(deleting)}
        onClose={() => setDeleting(null)}
        onConfirm={async () => {
          await api.product.delete(`/listings/${deleting.id}`);
          setNotice("Đã xoá listing.");
          await list.reload();
        }}
        title="Xoá listing"
        description={
          deleting
            ? `Bạn chắc chắn muốn xoá listing “${
                deleting.title || shortId(deleting.id)
              }”? Chỉ listing DRAFT/REJECTED mới xoá được.`
            : ""
        }
        confirmLabel="Xoá listing"
      />
    </div>
  );
}
