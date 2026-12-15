"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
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
import { api } from "@/lib/api";
import { useSeller } from "@/lib/seller-context";
import { formatDateTime, formatNumber, shortId } from "@/lib/format";

const PAGE_SIZE = 10;
const EDITABLE = new Set(["DRAFT", "REJECTED", "SUSPENDED"]);

export default function SellerListingsPage() {
  const { seller, role } = useSeller();
  const canManage = role === "OWNER" || role === "MANAGER";
  const sellerId = seller?.id;
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("");
  const [page, setPage] = useState(0);
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [deleting, setDeleting] = useState(null);
  const [archiving, setArchiving] = useState(null);
  const [notice, setNotice] = useState("");

  const data = useAsync(
    async () => {
      const [listingsPage, productsPage] = await Promise.all([
        api.product.get("/listings?size=200&sort=createdAt,desc"),
        api.product.get("/products?size=200&sort=name,asc"),
      ]);
      return {
        listings: (listingsPage?.content || []).filter(
          (item) => item.sellerId === sellerId,
        ),
        products: productsPage?.content || [],
      };
    },
    [sellerId],
    Boolean(sellerId),
  );

  const listings = useMemo(() => data.data?.listings || [], [data.data]);
  async function submitForReview(listing) {
    try {
      await api.product.patch(`/listings/${listing.id}/status`, { listingStatus: "PENDING_REVIEW" });
      setNotice(`Đã gửi listing "${listing.title || shortId(listing.id)}" cho admin duyệt.`);
      await data.reload();
    } catch (error) {
      setNotice(error.message || "Không thể gửi listing để duyệt.");
    }
  }
  async function changeListingStatus(listing, listingStatus) {
    try {
      await api.product.patch(`/listings/${listing.id}/status`, { listingStatus });
      const labels = { PAUSED: "tạm dừng", APPROVED: "mở bán lại", ARCHIVED: "lưu trữ" };
      setNotice(`Đã ${labels[listingStatus]} listing "${listing.title || shortId(listing.id)}".`);
      setArchiving(null);
      await data.reload();
    } catch (error) {
      setNotice(error.message || "Không thể cập nhật trạng thái listing.");
    }
  }

  const products = useMemo(() => data.data?.products || [], [data.data]);
  const productMap = useMemo(() => {
    const map = new Map();
    products.forEach((item) => map.set(item.id, item));
    return map;
  }, [products]);

  const approvedProducts = useMemo(
    () => products.filter((item) => item.approvalStatus === "APPROVED" && item.active !== false),
    [products],
  );

  const listedProductIds = useMemo(
    () => new Set(listings.map((item) => item.productId)),
    [listings],
  );

  const filtered = useMemo(() => {
    const needle = search.trim().toLowerCase();
    return listings.filter((listing) => {
      if (status && listing.listingStatus !== status) return false;
      if (!needle) return true;
      const product = productMap.get(listing.productId);
      return `${listing.title || ""} ${listing.description || ""} ${
        product?.name || ""
      } ${listing.id}`
        .toLowerCase()
        .includes(needle);
    });
  }, [listings, productMap, search, status]);

  const totalPages = Math.max(1, Math.ceil(filtered.length / PAGE_SIZE));
  const safePage = Math.min(page, totalPages - 1);
  const paged = filtered.slice(
    safePage * PAGE_SIZE,
    safePage * PAGE_SIZE + PAGE_SIZE,
  );

  const createOptions = approvedProducts
    .filter((item) => !listedProductIds.has(item.id))
    .map((item) => ({
      value: item.id,
      label: `${item.name} — ${item.slug}`,
    }));

  if (!seller) return null;

  return (
    <div>
      <PageHeader
        eyebrow="Kinh doanh"
        title="Listing của tôi"
        description={`Chỉ hiển thị listing thuộc seller ${seller.displayName}. Tạo listing mới ở trạng thái DRAFT, sau đó bổ sung media, highlight và SKU.`}
        actions={
          <>
            <Button variant="secondary" onClick={() => data.reload()}>
              <Icon name="refresh" size={16} />
              Làm mới
            </Button>
            {canManage && <Button
              onClick={() => {
                setEditing(null);
                setFormOpen(true);
              }}
            >
              <Icon name="plus" size={16} />
              Tạo listing
            </Button>}
          </>
        }
      />

      {notice && (
        <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>
          {notice}
        </Alert>
      )}
      {data.error && (
        <Alert tone="danger" className="mt-5">
          {data.error.message}
        </Alert>
      )}
      {!data.loading && createOptions.length === 0 && (
        <Alert tone="info" className="mt-5" title="Không còn sản phẩm để tạo listing">
          Tất cả sản phẩm APPROVED đã có listing cho seller này, hoặc chưa có
          sản phẩm nào được duyệt. Sản phẩm mới tạo ở PENDING_REVIEW và cần quản
          trị viên duyệt trước.
        </Alert>
      )}

      <Card className="mt-6 overflow-hidden">
        <div className="grid gap-3 border-b border-slate-100 px-5 py-4 sm:grid-cols-[1fr_200px_auto] sm:items-center">
          <div className="relative">
            <Icon
              name="search"
              size={16}
              className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400"
            />
            <input
              value={search}
              onChange={(event) => {
                setSearch(event.target.value);
                setPage(0);
              }}
              className="input pl-9"
              placeholder="Lọc theo tiêu đề, sản phẩm, ID…"
            />
          </div>
          <Select
            value={status}
            onChange={(event) => {
              setStatus(event.target.value);
              setPage(0);
            }}
          >
            <option value="">Tất cả trạng thái</option>
            <option value="DRAFT">DRAFT</option>
            <option value="PENDING_REVIEW">PENDING_REVIEW</option>
            <option value="APPROVED">APPROVED</option>
            <option value="PAUSED">PAUSED</option>
            <option value="REJECTED">REJECTED</option>
            <option value="SUSPENDED">SUSPENDED</option>
            <option value="ARCHIVED">ARCHIVED</option>
          </Select>
          <div className="text-sm text-slate-500 sm:text-right">
            <span className="font-semibold text-slate-800">
              {formatNumber(filtered.length)}
            </span>{" "}
            / {formatNumber(listings.length)} listing
          </div>
        </div>

        <NanoReveal
          loading={data.loading}
          className="p-5"
          label="Đang tải listing…"
          skeleton={<AdminTableSkeleton rows={6} cols={5} compactBanner label="Đang tải listing…" />}
        >
        {paged.length ? (
          <>
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Listing</th>
                    <th>Sản phẩm</th>
                    <th>Trạng thái</th>
                    <th>Cập nhật</th>
                    <th className="text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {paged.map((listing) => {
                    const editable = EDITABLE.has(listing.listingStatus);
                    const product = productMap.get(listing.productId);
                    return (
                      <tr key={listing.id}>
                        <td>
                          <Link
                            href={`/seller/listings/${listing.id}`}
                            className="font-semibold text-slate-900 hover:text-brand-700"
                          >
                            {listing.title || `Listing ${shortId(listing.id)}`}
                          </Link>
                          <div className="mt-0.5 max-w-xs truncate text-xs text-slate-400">
                            {listing.description || shortId(listing.id, 12)}
                          </div>
                        </td>
                        <td className="text-sm">
                          {product ? (
                            <>
                              <div className="font-medium text-slate-700">
                                {product.name}
                              </div>
                              <div className="text-[11px] text-slate-400">
                                {product.slug} · {product.approvalStatus}
                              </div>
                            </>
                          ) : (
                            <span className="font-mono text-xs text-slate-400">
                              {shortId(listing.productId, 8)}
                            </span>
                          )}
                        </td>
                        <td>
                          <StatusBadge status={listing.listingStatus} />
                          {listing.rejectionReason && <p className="mt-1 max-w-xs text-xs text-rose-600">{listing.rejectionReason}</p>}
                        </td>
                        <td className="text-xs text-slate-500">
                          {formatDateTime(listing.updatedAt)}
                        </td>
                        <td>
                          <div className="flex justify-end gap-1">
                            <Link
                              href={`/seller/listings/${listing.id}`}
                              className="btn btn-ghost btn-sm px-2"
                              aria-label="Mở chi tiết listing"
                            >
                              <Icon name="eye" size={15} />
                            </Link>
                            {canManage && <button
                              type="button"
                              className="btn btn-ghost btn-sm px-2 disabled:opacity-40"
                              onClick={() => {
                                setEditing(listing);
                                setFormOpen(true);
                              }}
                              disabled={!editable}
                              aria-label="Sửa listing"
                            >
                              <Icon name="edit" size={15} />
                            </button>}
                            {canManage && editable && (
                              <Button size="sm" variant="secondary" onClick={() => submitForReview(listing)}>
                                <Icon name="send" size={14} />
                                Gửi duyệt
                              </Button>
                            )}
                            {canManage && listing.listingStatus === "APPROVED" && (
                              <Button size="sm" variant="secondary" onClick={() => changeListingStatus(listing, "PAUSED")}>Tạm dừng</Button>
                            )}
                            {canManage && listing.listingStatus === "PAUSED" && (
                              <Button size="sm" variant="secondary" onClick={() => changeListingStatus(listing, "APPROVED")}>Mở lại</Button>
                            )}
                            {canManage && ["APPROVED", "PAUSED"].includes(listing.listingStatus) && (
                              <Button size="sm" variant="ghost" onClick={() => setArchiving(listing)}>Lưu trữ</Button>
                            )}
                            {canManage && <button
                              type="button"
                              className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50 disabled:opacity-40"
                              onClick={() => setDeleting(listing)}
                              disabled={!editable}
                              aria-label="Xoá listing"
                            >
                              <Icon name="trash" size={15} />
                            </button>}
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
                page={safePage}
                totalPages={totalPages}
                onPageChange={setPage}
              />
            </div>
          </>
        ) : (
          <div>
            <EmptyState
              icon="store"
              title={
                listings.length
                  ? "Không khớp bộ lọc"
                  : "Cửa hàng chưa có listing"
              }
              description={
                listings.length
                  ? "Thử xoá từ khoá hoặc chọn trạng thái khác."
                  : "Tạo listing từ một sản phẩm đã duyệt để bắt đầu bán hàng."
              }
              action={
                !canManage || listings.length ? undefined : (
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
                )
              }
            />
          </div>
        )}
        </NanoReveal>
      </Card>

      {canManage && <EntityFormModal
        open={formOpen}
        onClose={() => {
          setFormOpen(false);
          setEditing(null);
        }}
        title={editing ? "Sửa listing" : "Tạo listing"}
        description={
          editing
            ? "PUT /listings/{id} chỉ cho phép title và description, và chỉ với listing DRAFT/REJECTED."
            : "Listing được tạo cho seller hiện tại. Sản phẩm phải ở trạng thái APPROVED và chưa có listing của seller này."
        }
        fields={
          editing
            ? [
                { name: "title", label: "Tiêu đề listing" },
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
                  label: "Product trong catalog",
                  type: "search-select",
                  required: true,
                  fullWidth: true,
                  options: createOptions,
                  placeholder: "Gõ tên sản phẩm hoặc slug để tìm…",
                  help: createOptions.length
                    ? `Có ${createOptions.length} product đã duyệt, chưa có listing của cửa hàng.`
                    : "Bạn đã tạo listing cho mọi product đã duyệt trong catalog.",
                },
                { name: "title", label: "Tiêu đề listing" },
                {
                  name: "description",
                  label: "Mô tả",
                  type: "textarea",
                  rows: 5,
                  fullWidth: true,
                },
              ]
        }
        initialValues={{
          productId: "",
          title: editing?.title || "",
          description: editing?.description || "",
        }}
        size="lg"
        submitLabel={editing ? "Lưu thay đổi" : "Tạo listing"}
        onSubmit={async (values) => {
          if (editing) {
            await api.product.put(`/listings/${editing.id}`, {
              title: values.title?.trim() || null,
              description: values.description?.trim() || null,
            });
            setNotice("Đã cập nhật listing.");
          } else {
            if (!values.productId) {
              throw new Error("Hãy chọn một sản phẩm APPROVED.");
            }
            await api.product.post("/listings", {
              productId: values.productId,
              sellerId,
              title: values.title?.trim() || null,
              description: values.description?.trim() || null,
            });
            setNotice("Đã tạo listing ở trạng thái DRAFT.");
          }
          await data.reload();
        }}
      />}

      <ConfirmModal
        open={Boolean(archiving)}
        onClose={() => setArchiving(null)}
        onConfirm={async () => { await changeListingStatus(archiving, "ARCHIVED"); }}
        title="Lưu trữ listing"
        description={archiving ? `Listing "${archiving.title || shortId(archiving.id)}" sẽ không còn hiển thị trên storefront.` : ""}
        confirmLabel="Lưu trữ"
      />
      <ConfirmModal
        open={canManage && Boolean(deleting)}
        onClose={() => setDeleting(null)}
        onConfirm={async () => {
          await api.product.delete(`/listings/${deleting.id}`);
          setNotice("Đã xoá listing.");
          await data.reload();
        }}
        title="Xoá listing"
        description={
          deleting
            ? `Xoá listing “${
                deleting.title || shortId(deleting.id)
              }”? Chỉ listing DRAFT/REJECTED mới xoá được.`
            : ""
        }
        confirmLabel="Xoá listing"
      />
    </div>
  );
}
