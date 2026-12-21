"use client";

import Link from "next/link";
import { useEffect, useMemo, useRef, useState } from "react";
import Icon from "@/components/icons";
import { NanoReveal, ProductGridSkeleton } from "@/components/nano-loading";
import {
  Alert,
  Badge,
  Button,
  Card,
  EmptyState,
  EntityFormModal,
  PageHeader,
  Pagination,
  Select,
  StatusBadge,
  buttonClass,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { useSeller } from "@/lib/seller-context";
import { formatNumber, shortId } from "@/lib/format";

const PAGE_SIZE = 12;

function slugify(value) {
  return (value || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/đ/g, "d")
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");
}

function ProductSlugSync({ values, update, resetKey }) {
  const touchedRef = useRef(false);
  const prevNameRef = useRef("");

  useEffect(() => {
    const name = values?.name || "";
    const slug = values?.slug || "";
    touchedRef.current = Boolean(slug) && slug !== slugify(name);
    prevNameRef.current = name;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [resetKey]);

  useEffect(() => {
    const name = values?.name || "";
    const slug = values?.slug || "";
    const expected = slugify(name);

    // If slug changed while name stayed the same, treat as manual edit.
    if (name === prevNameRef.current && slug !== expected) {
      touchedRef.current = slug !== "";
      // If user cleared slug manually, allow auto-fill again.
      if (slug === "") touchedRef.current = false;
    }

    if (!touchedRef.current && slug !== expected) {
      update("slug", expected);
    }
    prevNameRef.current = name;
  }, [values?.name, values?.slug, update]);

  return null;
}

export default function SellerProductsPage() {
  const { seller, role } = useSeller();
  const canManage = role === "OWNER" || role === "MANAGER";
  const sellerId = seller?.id;
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [categoryId, setCategoryId] = useState("");
  const [creatingProduct, setCreatingProduct] = useState(null);
  const [editingSubmission, setEditingSubmission] = useState(null);
  const [submissionOpen, setSubmissionOpen] = useState(false);
  const [notice, setNotice] = useState("");

  const data = useAsync(
    async () => {
      const [productsPage, listingsPage, brandsPage, categoriesPage, submissionsPage] =
        await Promise.all([
          api.product.get("/products?size=200&sort=name,asc"),
          api.product.get("/listings?size=200&sort=createdAt,desc"),
          api.product.get("/brands?size=200&sort=name,asc").catch(() => null),
          api.product.get("/categories?size=200&sort=name,asc").catch(() => null),
          canManage ? api.product.get("/products/submissions/mine?size=100&sort=createdAt,desc") : Promise.resolve({ content: [] }),
        ]);
      const byId = new Map();
      [...(productsPage?.content || []), ...(submissionsPage?.content || [])].forEach((item) => byId.set(item.id, item));
      return {
        products: [...byId.values()],
        listings: (listingsPage?.content || []).filter(
          (item) => item.sellerId === sellerId,
        ),
        brands: brandsPage?.content || [],
        categories: categoriesPage?.content || [],
      };
    },
    [sellerId, canManage],
    Boolean(sellerId),
  );

  const products = useMemo(() => data.data?.products || [], [data.data]);
  const categories = data.data?.categories || [];
  const approvedBrands = (data.data?.brands || []).filter((brand) => brand.approvalStatus === "APPROVED" && (brand.active ?? brand.isActive) !== false);
  const approvedCategories = categories.filter((category) => category.approvalStatus === "APPROVED" && (category.active ?? category.isActive) !== false);
  const brandMap = useMemo(() => {
    const map = new Map();
    (data.data?.brands || []).forEach((item) => map.set(item.id, item));
    return map;
  }, [data.data?.brands]);

  const listingByProduct = useMemo(() => {
    const map = new Map();
    (data.data?.listings || []).forEach((item) =>
      map.set(item.productId, item),
    );
    return map;
  }, [data.data?.listings]);

  const filtered = useMemo(() => {
    const needle = search.trim().toLowerCase();
    return products.filter((product) => {
      if (categoryId && product.categoryId !== categoryId) return false;
      if (!needle) return true;
      return `${product.name} ${product.slug} ${product.description || ""}`
        .toLowerCase()
        .includes(needle);
    });
  }, [products, search, categoryId]);

  const totalPages = Math.max(1, Math.ceil(filtered.length / PAGE_SIZE));
  const safePage = Math.min(page, totalPages - 1);
  const paged = filtered.slice(
    safePage * PAGE_SIZE,
    safePage * PAGE_SIZE + PAGE_SIZE,
  );

  if (!seller) return null;

  return (
    <div>
      <PageHeader
        eyebrow="Catalog"
        title="Catalog sản phẩm"
        description="Product là mẫu dùng chung trong catalog. Listing mới là mặt hàng và giá bán riêng của cửa hàng bạn. Chọn template đã duyệt để bắt đầu bán, hoặc gửi đề xuất product mới cho admin."
        actions={
          <>
            <Button variant="secondary" onClick={() => data.reload()}>
              <Icon name="refresh" size={16} />
              Làm mới
            </Button>
            {canManage && <Button onClick={() => setSubmissionOpen(true)}>
              <Icon name="plus" size={16} />
              Đề xuất product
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

      <Card className="mt-6 overflow-hidden">
        <div className="grid gap-3 border-b border-slate-100 px-5 py-4 sm:grid-cols-[1fr_220px_auto] sm:items-center">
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
              placeholder="Tìm theo tên, slug, mô tả…"
            />
          </div>
          <Select
            value={categoryId}
            onChange={(event) => {
              setCategoryId(event.target.value);
              setPage(0);
            }}
          >
            <option value="">Tất cả danh mục</option>
            {categories.map((category) => (
              <option key={category.id} value={category.id}>
                {category.name}
              </option>
            ))}
          </Select>
          <div className="text-sm text-slate-500 sm:text-right">
            <span className="font-semibold text-slate-800">
              {formatNumber(filtered.length)}
            </span>{" "}
            sản phẩm
          </div>
        </div>

        <NanoReveal
          loading={data.loading}
          className="p-5"
          label="Đang tải catalog sản phẩm…"
          skeleton={<ProductGridSkeleton count={6} cols={3} label="Đang tải catalog…" />}
        >
        {paged.length ? (
          <>
            <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
              {paged.map((product) => {
                const listing = listingByProduct.get(product.id);
                const approved = product.approvalStatus === "APPROVED" && product.active !== false;
                return (
                  <div
                    key={product.id}
                    className="flex flex-col rounded-xl border border-slate-200 p-4 transition hover:border-brand-200"
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
                        <Icon name="box" size={20} />
                      </div>
                      <StatusBadge status={product.approvalStatus} />
                    </div>
                    <div className="mt-3 text-sm font-bold text-slate-900">
                      {product.name}
                    </div>
                    <div className="mt-1 text-[11px] font-semibold text-slate-500">
                      Template catalog
                      {product.submittedBySellerId && (
                        <span className="ml-1 font-normal text-slate-400">
                          · đề xuất bởi seller {product.submittedBySellerId === sellerId ? "(bạn)" : shortId(product.submittedBySellerId, 8)}
                        </span>
                      )}
                    </div>
                    <div className="text-[11px] text-slate-400">
                      <code>{product.slug}</code>
                    </div>
                    <div className="mt-2 flex-1 text-xs leading-5 text-slate-500">
                      {product.description || "Chưa có mô tả."}
                    </div>
                    <div className="mt-3 flex flex-wrap items-center gap-1.5 text-[11px] text-slate-500">
                      {brandMap.get(product.brandId) && (
                        <Badge tone="slate">
                          {brandMap.get(product.brandId).name}
                        </Badge>
                      )}
                      <span className="font-mono">
                        {shortId(product.id, 8)}
                      </span>
                    </div>
                    {product.rejectionReason && (
                      <div className="mt-3 rounded-lg bg-rose-50 p-2 text-xs text-rose-700">
                        Phản hồi kiểm duyệt: {product.rejectionReason}
                      </div>
                    )}
                    <div className="mt-4 flex flex-wrap items-center gap-2">
                      {canManage && product.submittedBySellerId === sellerId && ["REJECTED", "SUSPENDED"].includes(product.approvalStatus) && (
                        <Button size="sm" variant="secondary" onClick={() => { setEditingSubmission(product); setSubmissionOpen(true); }}>
                          <Icon name="edit" size={14} /> Sửa & gửi lại
                        </Button>
                      )}
                      {listing ? (
                        <>
                          <Link
                            href={`/seller/listings/${listing.id}`}
                            className={buttonClass("secondary", "sm")}
                          >
                            <Icon name="eye" size={14} />
                            Listing của bạn
                          </Link>
                          <StatusBadge status={listing.listingStatus} />
                        </>
                      ) : approved && canManage ? (
                        <Button
                          size="sm"
                          onClick={() => setCreatingProduct(product)}
                        >
                          <Icon name="plus" size={14} />
                          Tạo listing
                        </Button>
                      ) : (
                        <span className="text-xs text-slate-400">
                          Chờ duyệt trước khi tạo listing
                        </span>
                      )}
                      <Link
                        href={`/products/${product.id}`}
                        target="_blank"
                        className="btn btn-ghost btn-sm ml-auto px-2"
                        aria-label="Xem trên cửa hàng"
                      >
                        <Icon name="external" size={14} />
                      </Link>
                    </div>
                  </div>
                );
              })}
            </div>
            <div className="-mx-5 -mb-5 mt-5 border-t border-slate-100 px-5 py-4">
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
              icon="box"
              title="Không tìm thấy sản phẩm"
              description="Thử từ khoá khác hoặc bỏ lọc danh mục."
            />
          </div>
        )}
        </NanoReveal>
      </Card>

      {canManage && <EntityFormModal
        open={submissionOpen}
        onClose={() => { setSubmissionOpen(false); setEditingSubmission(null); }}
        title={editingSubmission ? "Sửa product cần cập nhật" : "Đề xuất product vào catalog"}
        description={editingSubmission ? "Cập nhật nội dung và gửi lại để admin duyệt." : "Admin sẽ kiểm tra thông tin trước khi duyệt. Product đã duyệt trở thành template catalog dùng chung; listing và SKU của cửa hàng được tạo riêng sau đó."}
        fields={[
          { name: "brandId", label: "Thương hiệu", type: "select", required: true, options: approvedBrands.map((brand) => ({ value: brand.id, label: brand.name })) },
          { name: "categoryId", label: "Danh mục", type: "select", required: true, options: approvedCategories.map((category) => ({ value: category.id, label: category.name })) },
          { name: "name", label: "Tên product", required: true, fullWidth: true },
          { name: "slug", label: "Slug", required: true, fullWidth: true, help: "Dùng chữ thường, số và dấu gạch ngang; slug sẽ tự điền từ tên (có thể chỉnh)." },
          { name: "description", label: "Mô tả tham khảo", type: "textarea", rows: 4, fullWidth: true },
        ]}
        initialValues={{ brandId: editingSubmission?.brandId || "", categoryId: editingSubmission?.categoryId || "", name: editingSubmission?.name || "", slug: editingSubmission?.slug || "", description: editingSubmission?.description || "", __slugTouched: Boolean(editingSubmission?.slug) }}
        size="lg"
        submitLabel="Gửi admin duyệt"
        onSubmit={async (values) => {
          const payload = {
            sellerId,
            brandId: values.brandId,
            categoryId: values.categoryId,
            name: (values.name || "").trim(),
            slug: (values.slug || "").trim() || slugify(values.name || ""),
            description: (values.description || "").trim() || null,
          };
          if (editingSubmission) {
            await api.product.put(`/products/${editingSubmission.id}/submission`, payload);
            setNotice("Đã cập nhật và gửi lại product để admin duyệt.");
            setEditingSubmission(null);
          } else {
            await api.product.post("/products/submissions", payload);
            setNotice("Đã gửi product ở trạng thái chờ duyệt. Bạn có thể theo dõi trạng thái trong catalog.");
          }
          await data.reload();
        }}
      >
        {({ values, update }) => (
          <ProductSlugSync
            values={values}
            update={update}
            resetKey={`${submissionOpen ? "open" : "closed"}-${editingSubmission?.id || "new"}`}
          />
        )}
      </EntityFormModal>}

      {canManage && <EntityFormModal
        open={Boolean(creatingProduct)}
        onClose={() => setCreatingProduct(null)}
        title="Tạo listing từ sản phẩm"
        description={
          creatingProduct
            ? `${creatingProduct.name} · ${creatingProduct.slug}`
            : ""
        }
        fields={[
          { name: "title", label: "Tiêu đề listing" },
          {
            name: "description",
            label: "Mô tả",
            type: "textarea",
            rows: 5,
            fullWidth: true,
          },
        ]}
        initialValues={{
          title: creatingProduct?.name || "",
          description: creatingProduct?.description || "",
        }}
        size="lg"
        submitLabel="Tạo listing"
        onSubmit={async (values) => {
          if (!creatingProduct) return;
          await api.product.post("/listings", {
            productId: creatingProduct.id,
            sellerId,
            title: values.title?.trim() || null,
            description: values.description?.trim() || null,
          });
          setNotice(`Đã tạo listing DRAFT cho “${creatingProduct.name}”.`);
          await data.reload();
        }}
      />}
    </div>
  );
}
