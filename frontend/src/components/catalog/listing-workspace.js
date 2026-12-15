"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import Icon from "@/components/icons";
import { ListingWorkspaceSkeleton, NanoReveal } from "@/components/nano-loading";
import {
  Alert,
  Badge,
  Button,
  Card,
  ConfirmModal,
  EmptyState,
  EntityFormModal,
  Field,
  Input,
  LoadingPanel,
  Modal,
  PageHeader,
  SectionHeading,
  Select,
  StatusBadge,
  buttonClass,
} from "@/components/ui";
import ApprovalModal, {
  approvalActionLabel,
} from "@/components/admin/approval-modal";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import {
  formatDateTime,
  formatMoney,
  formatNumber,
  shortId,
  uuid,
  valueOrDash,
} from "@/lib/format";

const MEDIA_FIELDS = [
  {
    name: "mediaType",
    label: "Loại media",
    type: "select",
    required: true,
    options: [
      { value: "IMAGE", label: "IMAGE" },
      { value: "VIDEO", label: "VIDEO" },
    ],
    defaultValue: "IMAGE",
  },
  {
    name: "mediaUrl",
    label: "URL media",
    required: true,
    fullWidth: true,
    placeholder: "https://…",
    help: "Video hỗ trợ link YouTube (watch, youtu.be, Shorts) hoặc URL video trực tiếp như MP4.",
  },
  { name: "thumbnailUrl", label: "URL thumbnail", fullWidth: true },
  { name: "altText", label: "Alt text", fullWidth: true },
  { name: "displayOrder", label: "Thứ tự", type: "number", min: 0, defaultValue: 0 },
  { name: "primary", label: "Đặt làm media chính", type: "checkbox" },
];

const HIGHLIGHT_FIELDS = [
  {
    name: "content",
    label: "Nội dung highlight",
    type: "textarea",
    required: true,
    rows: 3,
    fullWidth: true,
  },
  { name: "displayOrder", label: "Thứ tự", type: "number", min: 0, defaultValue: 0 },
];

const SKU_FIELDS = [
  { name: "sellerSku", label: "Mã SKU của seller", required: true },
  {
    name: "price",
    label: "Giá",
    type: "number",
    min: 0,
    step: "0.0001",
    required: true,
  },
  {
    name: "currency",
    label: "Tiền tệ",
    required: true,
    defaultValue: "VND",
    help: "Ba chữ in hoa, ví dụ VND hoặc USD.",
  },
  {
    name: "skuStatus",
    label: "Trạng thái SKU",
    type: "select",
    options: [
      { value: "ACTIVE", label: "ACTIVE" },
      { value: "INACTIVE", label: "INACTIVE" },
    ],
    defaultValue: "ACTIVE",
  },
];

function specificationRows(attributes = {}) {
  return Object.entries(attributes).map(([key, value], index) => {
    const type = value === null || typeof value === "object"
      ? "json"
      : typeof value === "number" ? "number" : typeof value === "boolean" ? "boolean" : "string";
    return { id: `${key}-${index}`, key, type, value: type === "json" ? JSON.stringify(value) : String(value) };
  });
}

function mediaPayload(values) {
  return {
    mediaType: values.mediaType,
    mediaUrl: values.mediaUrl.trim(),
    thumbnailUrl: values.thumbnailUrl.trim() || null,
    altText: values.altText.trim() || null,
    displayOrder: Math.max(0, Number(values.displayOrder) || 0),
    primary: Boolean(values.primary),
  };
}

async function createInventoryForSku(skuId, initialOnHand = 0, reason = "Khởi tạo tồn kho SKU") {
  const quantity = Number(initialOnHand);
  if (!Number.isSafeInteger(quantity) || quantity < 0) {
    throw new Error("Số lượng tồn kho ban đầu phải là số nguyên không âm.");
  }

  const inventory = await api.product.post("/inventories", { skuId });
  if (quantity > 0) {
    await api.product.post(`/inventories/${inventory.id}/adjustments`, {
      onHandDelta: quantity,
      reason: reason.trim() || "Khởi tạo tồn kho SKU",
      idempotencyKey: uuid(),
    });
  }
  return inventory;
}

function highlightPayload(values) {
  return {
    content: values.content.trim(),
    displayOrder: Math.max(0, Number(values.displayOrder) || 0),
  };
}

function SkuSpecsModal({ sku, open, onClose, onSaved }) {
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [existing, setExisting] = useState(false);
  const [schemaVersion, setSchemaVersion] = useState("1");
  const [rows, setRows] = useState([{ id: "new-color", key: "color", type: "string", value: "Black" }]);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!open || !sku) return;
    let active = true;
    setLoading(true);
    setError("");
    api.product
      .get(`/skus/${sku.id}/specifications`)
      .then((data) => {
        if (!active) return;
        setExisting(true);
        setSchemaVersion(data.schemaVersion || "1");
        setRows(specificationRows(data.attributes || {}));
      })
      .catch((err) => {
        if (!active) return;
        if (err?.status === 404) {
          setExisting(false);
          setSchemaVersion("1");
          setRows([{ id: "new-color", key: "color", type: "string", value: "Black" }]);
        } else {
          setError(err?.message || "Không tải được specifications.");
        }
      })
      .finally(() => active && setLoading(false));
    return () => {
      active = false;
    };
  }, [open, sku]);

  const submit = async (event) => {
    event.preventDefault();
    setSaving(true);
    setError("");
    try {
      const attributes = {};
      for (const row of rows) {
        const key = row.key.trim();
        if (!key) throw new Error("Mỗi thông số cần có tên.");
        if (Object.hasOwn(attributes, key)) throw new Error(`Tên thông số “${key}” bị trùng.`);
        if (row.type === "number") {
          const value = Number(row.value);
          if (!row.value.trim() || !Number.isFinite(value)) throw new Error(`Giá trị của “${key}” phải là số.`);
          attributes[key] = value;
        } else if (row.type === "boolean") {
          attributes[key] = row.value === "true";
        } else if (row.type === "json") {
          try { attributes[key] = JSON.parse(row.value); }
          catch { throw new Error(`Giá trị của “${key}” cần là JSON hợp lệ.`); }
        } else {
          attributes[key] = row.value;
        }
      }
      if (!Object.keys(attributes).length) {
        throw new Error("Attributes phải có ít nhất một thuộc tính.");
      }
      const payload = {
        attributes,
        schemaVersion: schemaVersion.trim() || null,
      };
      if (existing) {
        await api.product.put(`/skus/${sku.id}/specifications`, payload);
      } else {
        await api.product.post(`/skus/${sku.id}/specifications`, payload);
      }
      onSaved?.();
      onClose?.();
    } catch (err) {
      setError(err?.message || "Không lưu được specifications.");
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={saving ? undefined : onClose}
      title={`Thông số kỹ thuật · ${sku?.sellerSku || ""}`}
      description="Lưu trong MongoDB theo SKU ID. Attributes là JSON object tùy ý."
      size="lg"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={saving}>
            Đóng
          </Button>
          <Button type="submit" form="sku-spec-form" loading={saving} disabled={loading}>
            {existing ? "Cập nhật thông số" : "Tạo thông số"}
          </Button>
        </>
      }
    >
      {loading ? (
        <LoadingPanel label="Đang tải specifications…" rows={3} />
      ) : (
        <form id="sku-spec-form" onSubmit={submit} className="space-y-4">
          {error && <Alert tone="danger">{error}</Alert>}
          <Alert tone="info">
            {existing
              ? "Chỉnh từng thông số. Khi lưu, các giá trị hiện tại sẽ được thay bằng danh sách này."
              : "Thêm tên và giá trị cho từng thông số kỹ thuật."}
          </Alert>
          <Field label="Schema version" help="Tối đa 32 ký tự.">
            <Input
              value={schemaVersion}
              onChange={(event) => setSchemaVersion(event.target.value)}
              maxLength={32}
            />
          </Field>
          <Field label="Thông số kỹ thuật" help="Chọn kiểu giá trị để lưu số và đúng/sai đúng định dạng.">
            <div className="space-y-2">
              {rows.map((row, index) => (
                <div key={row.id} className="grid gap-2 sm:grid-cols-[1fr_130px_1fr_auto]">
                  <Input aria-label={`Tên thông số ${index + 1}`} value={row.key} placeholder="Ví dụ: Màu sắc" onChange={(event) => setRows((current) => current.map((item) => item.id === row.id ? { ...item, key: event.target.value } : item))} />
                  <Select aria-label={`Kiểu thông số ${index + 1}`} value={row.type} onChange={(event) => setRows((current) => current.map((item) => item.id === row.id ? { ...item, type: event.target.value, value: event.target.value === "boolean" ? "true" : item.value } : item))}>
                    <option value="string">Văn bản</option><option value="number">Số</option><option value="boolean">Đúng / sai</option><option value="json">JSON nâng cao</option>
                  </Select>
                  {row.type === "boolean" ? (
                    <Select aria-label={`Giá trị thông số ${index + 1}`} value={row.value} onChange={(event) => setRows((current) => current.map((item) => item.id === row.id ? { ...item, value: event.target.value } : item))}><option value="true">Có / đúng</option><option value="false">Không / sai</option></Select>
                  ) : (
                    <Input aria-label={`Giá trị thông số ${index + 1}`} value={row.value} placeholder={row.type === "number" ? "Nhập số" : "Nhập giá trị"} onChange={(event) => setRows((current) => current.map((item) => item.id === row.id ? { ...item, value: event.target.value } : item))} />
                  )}
                  <Button type="button" variant="ghost" size="sm" aria-label={`Xóa thông số ${row.key || index + 1}`} onClick={() => setRows((current) => current.filter((item) => item.id !== row.id))}><Icon name="trash" size={15} /></Button>
                </div>
              ))}
              <Button type="button" variant="secondary" size="sm" onClick={() => setRows((current) => [...current, { id: `spec-${Date.now()}`, key: "", type: "string", value: "" }])}><Icon name="plus" size={14} /> Thêm thông số</Button>
            </div>
          </Field>
        </form>
      )}
    </Modal>
  );
}

export default function ListingWorkspace({
  listingId,
  basePath = "/admin",
  scope = "admin",
  expectedSellerId = null,
  membershipRole = null,
}) {
  const id = listingId;
  const router = useRouter();
  const [notice, setNotice] = useState("");
  const [listingFormOpen, setListingFormOpen] = useState(false);
  const [deleteListingOpen, setDeleteListingOpen] = useState(false);
  const [mediaForm, setMediaForm] = useState({ open: false, editing: null });
  const [highlightForm, setHighlightForm] = useState({ open: false, editing: null });
  const [skuForm, setSkuForm] = useState({ open: false, editing: null });
  const [warehouseForm, setWarehouseForm] = useState({ open: false, sku: null });
  const [stockForm, setStockForm] = useState({ sku: null, inventory: null });
  const [specSku, setSpecSku] = useState(null);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [approvalInitialStatus, setApprovalInitialStatus] = useState(null);

  const data = useAsync(async () => {
    const listing = await api.product.get(`/listings/${id}`);
    const [product, seller, media, highlights, skus, sellerAddresses, inventories] = await Promise.allSettled([
      api.product.get(`/products/${listing.productId}`),
      api.user.get(`/sellers/${listing.sellerId}`),
      api.product.get(`/listings/${id}/media`),
      api.product.get(`/listings/${id}/highlights`),
      api.product.get(`/listings/${id}/skus`),
      api.user.get(`/sellers/${listing.sellerId}/addresses`),
      api.product.get(scope === "seller" ? "/inventories/mine" : "/inventories"),
    ]);
    return {
      listing,
      product: product.status === "fulfilled" ? product.value : null,
      seller: seller.status === "fulfilled" ? seller.value : null,
      media: media.status === "fulfilled" ? media.value : [],
      highlights: highlights.status === "fulfilled" ? highlights.value : [],
      skus: skus.status === "fulfilled" ? skus.value : [],
      sellerAddresses:
        sellerAddresses.status === "fulfilled" ? sellerAddresses.value : [],
      sellerAddressesError:
        sellerAddresses.status === "rejected" ? sellerAddresses.reason : null,
      inventories: inventories.status === "fulfilled" ? inventories.value : [],
    };
  }, [id]);

  const reload = data.reload;
  const inventoryBySku = new Map((data.data?.inventories || []).map((inventory) => [inventory.skuId, inventory]));

  const deleteConfig = {
    media: {
      title: "Xoá media",
      description: (item) => `Xoá media “${item.altText || item.mediaUrl}”?`,
      confirm: "Xoá media",
      run: (item) => api.product.delete(`/listing-media/${item.id}`),
      message: "Đã xoá media.",
    },
    highlight: {
      title: "Xoá highlight",
      description: (item) => `Xoá highlight “${item.content}”?`,
      confirm: "Xoá highlight",
      run: (item) => api.product.delete(`/listing-highlights/${item.id}`),
      message: "Đã xoá highlight.",
    },
    sku: {
      title: "Xoá SKU",
      description: (item) => `Xoá SKU “${item.sellerSku}”?`,
      confirm: "Xoá SKU",
      run: (item) => api.product.delete(`/skus/${item.id}`),
      message: "Đã xoá SKU.",
    },
  };

  return (
    <NanoReveal
      loading={data.loading}
      label="Đang tải workspace listing…"
      skeleton={<ListingWorkspaceSkeleton />}
    >
      {(() => {
        if (data.loading) return null;
        if (data.error || !data.data?.listing) {
          return (
            <div>
              <Alert tone="danger" title="Không tải được listing">
                {data.error?.message || "Listing không tồn tại."}
              </Alert>
              <Link
                href={`${basePath}/listings`}
                className={buttonClass("secondary", "md", "mt-4")}
              >
                <Icon name="arrowLeft" size={16} />
                Danh sách listing
              </Link>
            </div>
          );
        }

        if (expectedSellerId && data.data.listing.sellerId !== expectedSellerId) {
          return (
            <div>
              <Alert tone="danger" title="Listing không thuộc cửa hàng của bạn">
                Listing này thuộc seller{" "}
                <span className="font-mono text-xs">
                  {shortId(data.data.listing.sellerId, 12)}
                </span>
                . Tài khoản hiện tại chỉ quản lý seller{" "}
                <span className="font-mono text-xs">{shortId(expectedSellerId, 12)}</span>.
        </Alert>
        <Link
          href={`${basePath}/listings`}
          className={buttonClass("secondary", "md", "mt-4")}
        >
          <Icon name="arrowLeft" size={16} />
          Danh sách listing
        </Link>
      </div>
    );
  }

  const {
    listing,
    product,
    seller,
    media,
    highlights,
    skus,
    sellerAddresses,
    sellerAddressesError,
  } = data.data;
  const warehouseOptions = (sellerAddresses || [])
    .filter(
      (address) =>
        address.addressType === "WAREHOUSE" || address.addressType === "BUSINESS",
    )
    .map((address) => ({
      value: address.id,
      label: `${address.addressType} · ${[
        address.addressLine1,
        address.ward,
        address.district,
        address.city,
      ]
        .filter(Boolean)
        .join(", ")}`,
    }));
  const canManage = scope === "admin" || membershipRole === "OWNER" || membershipRole === "MANAGER";
  const editable = canManage && (scope === "admin" || listing.listingStatus !== "APPROVED");
  const currentDelete = deleteTarget ? deleteConfig[deleteTarget.type] : null;

  return (
    <div>
      <Link
        href={`${basePath}/listings`}
        className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-slate-500 hover:text-slate-800"
      >
        <Icon name="arrowLeft" size={15} />
        Tất cả listing
      </Link>

      <PageHeader
        eyebrow={scope === "seller" ? "Listing của tôi" : "Listing detail"}
        title={listing.title || `Listing ${shortId(listing.id)}`}
        description={`${product?.name || `Product ${shortId(listing.productId)}`} · ${seller?.displayName || `Seller ${shortId(listing.sellerId)}`} · Listing ${shortId(listing.id)}`}
        actions={
          <>
            <Link
              href={`/products/${listing.productId}`}
              target="_blank"
              className={buttonClass("secondary", "md")}
            >
              <Icon name="external" size={16} />
              Storefront
            </Link>
            {editable && <Button variant="secondary" onClick={() => setListingFormOpen(true)}>
              <Icon name="edit" size={16} />
              Sửa listing
            </Button>}
            {editable && <Button variant="danger" onClick={() => setDeleteListingOpen(true)}>
              <Icon name="trash" size={16} />
              Xoá
            </Button>}
          </>
        }
      />

      {notice && (
        <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>
          {notice}
        </Alert>
      )}
      {listing.rejectionReason && (
        <Alert tone="warning" className="mt-5">
          Phản hồi kiểm duyệt: {listing.rejectionReason}
        </Alert>
      )}

      <div className="mt-5 flex flex-wrap items-center gap-2">
        <StatusBadge status={listing.listingStatus} />
        {!editable && (
          <Badge tone="amber">
            Chỉ listing DRAFT/REJECTED mới sửa được media, highlight, SKU
          </Badge>
        )}
        <span className="text-xs text-slate-500">
          Cập nhật {formatDateTime(listing.updatedAt)}
        </span>
        {scope === "admin" && (
          <div className="ml-auto flex flex-wrap items-center gap-1.5">
            {listing.listingStatus !== "APPROVED" && (
              <Button
                size="sm"
                onClick={() => setApprovalInitialStatus("APPROVED")}
              >
                <Icon name="check" size={14} />
                {listing.listingStatus === "REJECTED" ? "Duyệt lại" : "Duyệt"}
              </Button>
            )}
            {listing.listingStatus !== "REJECTED" && (
              <Button
                size="sm"
                variant="secondary"
                onClick={() => setApprovalInitialStatus("REJECTED")}
              >
                <Icon name="close" size={14} />
                Từ chối
              </Button>
            )}
            {listing.listingStatus === "APPROVED" && (
              <Button size="sm" variant="secondary" onClick={async () => {
                await api.product.patch(`/listings/${id}/status`, { listingStatus: "PAUSED" });
                setNotice("Đã tạm dừng listing."); await reload();
              }}>Tạm dừng</Button>
            )}
            {["APPROVED", "PAUSED"].includes(listing.listingStatus) && (
              <Button size="sm" variant="ghost" onClick={async () => {
                await api.product.patch(`/listings/${id}/status`, { listingStatus: "ARCHIVED" });
                setNotice("Đã lưu trữ listing."); await reload();
              }}>Lưu trữ</Button>
            )}
          </div>
        )}
      </div>

      <div className="mt-6 grid gap-5 lg:grid-cols-3">
        <Card className="p-5 lg:col-span-2">
          <SectionHeading
            icon="tag"
            title="Thông tin listing"
            description="Nội dung hiển thị trên storefront cho nhà bán này."
          />
          <p className="mt-4 whitespace-pre-line text-sm leading-7 text-slate-600">
            {listing.description || "Listing chưa có mô tả."}
          </p>
          <div className="mt-5 grid gap-3 sm:grid-cols-2">
            <div className="rounded-xl bg-slate-50 p-3">
              <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                Listing ID
              </div>
              <div className="mt-1 break-all font-mono text-xs text-slate-700">
                {listing.id}
              </div>
            </div>
            <div className="rounded-xl bg-slate-50 p-3">
              <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                Tạo lúc
              </div>
              <div className="mt-1 text-sm text-slate-700">
                {formatDateTime(listing.createdAt)}
              </div>
            </div>
          </div>
        </Card>

        <div className="space-y-5">
          <Card className="p-5">
            <SectionHeading icon="box" title="Sản phẩm" />
            {product ? (
              <div className="mt-3">
                <Link
                  href={`${basePath}/products`}
                  className="text-sm font-bold text-slate-900 hover:text-brand-700"
                >
                  {product.name}
                </Link>
                <div className="mt-1 text-xs text-slate-500">{product.slug}</div>
                <div className="mt-2">
                  <StatusBadge status={product.approvalStatus} />
                </div>
              </div>
            ) : (
              <p className="mt-2 text-sm text-slate-500">Không tải được sản phẩm.</p>
            )}
          </Card>
          <Card className="p-5">
            <SectionHeading icon="store" title="Nhà bán" />
            {seller ? (
              <div className="mt-3">
                <Link
                  href={
                    scope === "seller"
                      ? "/seller/settings"
                      : `/admin/sellers/${seller.id}`
                  }
                  className="text-sm font-bold text-slate-900 hover:text-brand-700"
                >
                  {seller.displayName}
                </Link>
                <div className="mt-1 text-xs text-slate-500">{seller.slug}</div>
                <div className="mt-2 flex flex-wrap gap-1.5">
                  <StatusBadge status={seller.accountStatus} />
                  <StatusBadge status={seller.verificationStatus} />
                </div>
              </div>
            ) : (
              <div className="mt-3">
                <div className="font-mono text-xs text-slate-500">
                  {listing.sellerId}
                </div>
                <p className="mt-2 text-xs text-slate-500">
                  Không tải được thông tin seller từ User Service.
                </p>
              </div>
            )}
          </Card>
        </div>
      </div>

      <div className="mt-6 space-y-6">
        <Card className="p-5">
          <SectionHeading
            icon="image"
            title="Media"
            description="Ảnh/video của listing. Chỉ một media được đặt primary."
            actions={
              editable ? (
                <Button
                  size="sm"
                  onClick={() => setMediaForm({ open: true, editing: null })}
                >
                  <Icon name="plus" size={14} />
                  Thêm media
                </Button>
              ) : null
            }
          />
          {media.length ? (
            <div className="mt-4 grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
              {media.map((item) => (
                <div
                  key={item.id}
                  className="overflow-hidden rounded-xl border border-slate-200"
                >
                  <div className="flex aspect-video items-center justify-center bg-slate-100">
                    {item.mediaType === "IMAGE" ? (
                      // eslint-disable-next-line @next/next/no-img-element
                      <img
                        src={item.thumbnailUrl || item.mediaUrl}
                        alt={item.altText || "Listing media"}
                        className="h-full w-full object-cover"
                      />
                    ) : (
                      <Icon name="video" size={32} className="text-slate-400" />
                    )}
                  </div>
                  <div className="p-3">
                    <div className="flex items-center gap-1.5">
                      <StatusBadge status={item.mediaType} />
                      {item.primary && <Badge tone="green">Primary</Badge>}
                      <span className="ml-auto text-[11px] text-slate-400">
                        #{item.displayOrder}
                      </span>
                    </div>
                    <div className="mt-1.5 truncate text-xs text-slate-500">
                      {item.altText || item.mediaUrl}
                    </div>
                    {editable && <div className="mt-2 flex justify-end gap-1">
                      <button
                        type="button"
                        className="btn btn-ghost btn-sm px-2"
                        onClick={() => setMediaForm({ open: true, editing: item })}
                        aria-label="Sửa media"
                      >
                        <Icon name="edit" size={14} />
                      </button>
                      <button
                        type="button"
                        className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                        onClick={() => setDeleteTarget({ type: "media", item })}
                        aria-label="Xoá media"
                      >
                        <Icon name="trash" size={14} />
                      </button>
                    </div>}
                  </div>
                </div>
              ))}
            </div>
          ) : (
            <div className="mt-4">
              <EmptyState
                icon="image"
                title="Chưa có media"
                description="Thêm ảnh/video để hiển thị gallery trên storefront."
              />
            </div>
          )}
        </Card>

        <Card className="p-5">
          <SectionHeading
            icon="sparkles"
            title="Highlight"
            description="Các điểm nổi bật ngắn gọn của listing."
            actions={
              editable ? (
                <Button
                  size="sm"
                  onClick={() => setHighlightForm({ open: true, editing: null })}
                >
                  <Icon name="plus" size={14} />
                  Thêm highlight
                </Button>
              ) : null
            }
          />
          {highlights.length ? (
            <div className="mt-4 space-y-2">
              {highlights.map((item) => (
                <div
                  key={item.id}
                  className="flex items-center gap-3 rounded-xl border border-slate-200 px-4 py-3"
                >
                  <span className="flex h-7 w-7 items-center justify-center rounded-full bg-brand-50 text-brand-700">
                    <Icon name="check" size={14} />
                  </span>
                  <span className="min-w-0 flex-1 text-sm text-slate-700">
                    {item.content}
                  </span>
                  <span className="text-[11px] text-slate-400">#{item.displayOrder}</span>
                  {editable && <button
                    type="button"
                    className="btn btn-ghost btn-sm px-2"
                    onClick={() => setHighlightForm({ open: true, editing: item })}
                    aria-label="Sửa highlight"
                  >
                    <Icon name="edit" size={14} />
                  </button>}
                  {editable && <button
                    type="button"
                    className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                    onClick={() => setDeleteTarget({ type: "highlight", item })}
                    aria-label="Xoá highlight"
                  >
                    <Icon name="trash" size={14} />
                  </button>}
                </div>
              ))}
            </div>
          ) : (
            <div className="mt-4">
              <EmptyState
                icon="sparkles"
                title="Chưa có highlight"
                description="Thêm các điểm nổi bật để khách hàng dễ so sánh."
              />
            </div>
          )}
        </Card>

        <Card className="p-5">
          <SectionHeading
            icon="layers"
            title="SKU & thông số"
            description="Giá và trạng thái SKU lưu ở PostgreSQL; specifications lưu ở MongoDB. Mỗi SKU gắn một kho xuất hàng của seller."
            actions={
              editable ? (
                <Button
                  size="sm"
                  onClick={() => setSkuForm({ open: true, editing: null })}
                >
                  <Icon name="plus" size={14} />
                  Thêm SKU
                </Button>
              ) : null
            }
          />

          {sellerAddressesError && (
            <Alert tone="danger" className="mt-4" title="Không tải được địa chỉ kho">
              {sellerAddressesError.message || "Kiểm tra user-service và quyền địa chỉ của thành viên."}
            </Alert>
          )}

          {skus.length ? (
            <div className="mt-4 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Seller SKU</th>
                    <th>Giá</th>
                    <th>Tồn kho</th>
                    <th>Kho xuất hàng</th>
                    <th>Trạng thái</th>
                    <th>Cập nhật</th>
                    <th className="text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {skus.map((sku) => {
                    const warehouse = (sellerAddresses || []).find(
                      (address) => address.id === sku.warehouseAddressId,
                    );
                    const inventory = inventoryBySku.get(sku.id);
                    return (
                    <tr key={sku.id}>
                      <td>
                        <div className="font-semibold text-slate-900">{sku.sellerSku}</div>
                        <div className="mt-0.5 font-mono text-[10px] text-slate-400">
                          {sku.id}
                        </div>
                      </td>
                      <td className="font-semibold text-slate-800">
                        {formatMoney(sku.price, sku.currency)}
                      </td>
                      <td>
                        {inventory ? <div className="text-sm font-semibold text-slate-800">{formatNumber(inventory.availableQuantity)} <span className="text-xs font-normal text-slate-500">khả dụng</span><div className="text-[11px] font-normal text-slate-500">{formatNumber(inventory.reservedQuantity)} đang giữ</div></div> : <span className="text-xs text-amber-700">Chưa khởi tạo</span>}
                        {canManage && <button type="button" className="mt-1 text-xs font-semibold text-brand-700 hover:underline" onClick={() => setStockForm({ sku, inventory: inventory || null })}>{inventory ? "Nhập / xuất" : "Khởi tạo kho"}</button>}
                      </td>
                      <td className="max-w-xs text-xs">
                        {warehouse ? (
                          <>
                            <div className="font-semibold text-slate-700">
                              {warehouse.addressType}
                            </div>
                            <div className="mt-0.5 text-slate-500">
                              {[
                                warehouse.addressLine1,
                                warehouse.ward,
                                warehouse.district,
                                warehouse.city,
                              ]
                                .filter(Boolean)
                                .join(", ")}
                            </div>
                          </>
                        ) : (
                          <span className="font-semibold text-amber-600">
                            Chưa gán kho
                          </span>
                        )}
                      </td>
                      <td>
                        <StatusBadge status={sku.skuStatus} />
                      </td>
                      <td className="text-xs text-slate-500">
                        {formatDateTime(sku.updatedAt)}
                      </td>
                      <td>
                        <div className="flex justify-end gap-1">
                          {canManage && <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2"
                            onClick={() =>
                              setWarehouseForm({ open: true, sku })
                            }
                            title="Gán kho xuất hàng"
                            aria-label="Gán kho xuất hàng"
                          >
                            <Icon name="mapPin" size={15} />
                          </button>}
                          {editable && <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2"
                            onClick={() => setSpecSku(sku)}
                            title="Thông số kỹ thuật"
                          >
                            <Icon name="code" size={15} />
                          </button>}
                          {editable && <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2"
                            onClick={() => setSkuForm({ open: true, editing: sku })}
                            aria-label="Sửa SKU"
                          >
                            <Icon name="edit" size={15} />
                          </button>}
                          {editable && <button
                            type="button"
                            className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                            onClick={() => setDeleteTarget({ type: "sku", item: sku })}
                            aria-label="Xoá SKU"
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
          ) : (
            <div className="mt-4">
              <EmptyState
                icon="layers"
                title="Chưa có SKU"
                description="Tạo SKU để đặt giá và quản lý tồn kho."
              />
            </div>
          )}
        </Card>
      </div>

      <EntityFormModal
        open={listingFormOpen}
        onClose={() => setListingFormOpen(false)}
        title="Sửa listing"
        description={`Trạng thái: ${listing.listingStatus}. Chỉ DRAFT/REJECTED mới cập nhật được.`}
        fields={[
          { name: "title", label: "Tiêu đề" },
          {
            name: "description",
            label: "Mô tả",
            type: "textarea",
            rows: 6,
            fullWidth: true,
          },
        ]}
        initialValues={{
          title: listing.title || "",
          description: listing.description || "",
        }}
        onSubmit={async (values) => {
          await api.product.put(`/listings/${id}`, {
            title: values.title.trim() || null,
            description: values.description.trim() || null,
          });
          setNotice("Đã cập nhật listing.");
          await reload();
        }}
      />

      <EntityFormModal
        open={mediaForm.open}
        onClose={() => setMediaForm({ open: false, editing: null })}
        title={mediaForm.editing ? "Sửa media" : "Thêm media"}
        description="POST /listing-media hoặc PUT /listing-media/{id}."
        fields={MEDIA_FIELDS}
        initialValues={{
          mediaType: mediaForm.editing?.mediaType || "IMAGE",
          mediaUrl: mediaForm.editing?.mediaUrl || "",
          thumbnailUrl: mediaForm.editing?.thumbnailUrl || "",
          altText: mediaForm.editing?.altText || "",
          displayOrder: mediaForm.editing?.displayOrder ?? 0,
          primary: mediaForm.editing?.primary ?? false,
        }}
        size="lg"
        onSubmit={async (values) => {
          if (mediaForm.editing) {
            await api.product.put(
              `/listing-media/${mediaForm.editing.id}`,
              mediaPayload(values),
            );
            setNotice("Đã cập nhật media.");
          } else {
            await api.product.post("/listing-media", {
              listingId: id,
              ...mediaPayload(values),
            });
            setNotice("Đã thêm media.");
          }
          await reload();
        }}
      />

      <EntityFormModal
        open={highlightForm.open}
        onClose={() => setHighlightForm({ open: false, editing: null })}
        title={highlightForm.editing ? "Sửa highlight" : "Thêm highlight"}
        fields={HIGHLIGHT_FIELDS}
        initialValues={{
          content: highlightForm.editing?.content || "",
          displayOrder: highlightForm.editing?.displayOrder ?? 0,
        }}
        onSubmit={async (values) => {
          if (highlightForm.editing) {
            await api.product.put(
              `/listing-highlights/${highlightForm.editing.id}`,
              highlightPayload(values),
            );
            setNotice("Đã cập nhật highlight.");
          } else {
            await api.product.post("/listing-highlights", {
              listingId: id,
              ...highlightPayload(values),
            });
            setNotice("Đã thêm highlight.");
          }
          await reload();
        }}
      />

      <EntityFormModal
        open={skuForm.open}
        onClose={() => setSkuForm({ open: false, editing: null })}
        title={skuForm.editing ? "Sửa SKU" : "Thêm SKU"}
        description="Chọn kho WAREHOUSE/BUSINESS để gắn vào SKU; đơn hàng lấy địa chỉ xuất hàng theo kho này."
        fields={
          skuForm.editing
            ? SKU_FIELDS
            : [
                ...SKU_FIELDS.filter((field) => field.name !== "skuStatus"),
                {
                  name: "warehouseAddressId",
                  label: "Kho xuất hàng",
                  type: "select",
                  required: true,
                  fullWidth: true,
                  options: warehouseOptions,
                  help: warehouseOptions.length
                    ? "Chọn địa chỉ WAREHOUSE/BUSINESS của seller. Có thể đổi sau bằng nút ghim trên bảng SKU."
                    : "Seller chưa có địa chỉ WAREHOUSE/BUSINESS. Thêm tại Cài đặt seller trước khi gán kho.",
                },
                { name: "initialOnHand", label: "Tồn kho ban đầu", type: "number", min: 0, step: 1, defaultValue: 0, help: "Có thể để 0 và khởi tạo sau ngay trong bảng SKU." },
              ]
        }
        initialValues={{
          sellerSku: skuForm.editing?.sellerSku || "",
          price: skuForm.editing?.price ?? "",
          currency: skuForm.editing?.currency || "VND",
          skuStatus: skuForm.editing?.skuStatus || "ACTIVE",
          warehouseAddressId: skuForm.editing?.warehouseAddressId || "",
          initialOnHand: 0,
        }}
        onSubmit={async (values) => {
          const payload = {
            sellerSku: values.sellerSku.trim(),
            price: Number(values.price),
            currency: values.currency.trim().toUpperCase(),
            ...(skuForm.editing ? { skuStatus: values.skuStatus } : {}),
          };
          if (skuForm.editing) {
            await api.product.put(`/skus/${skuForm.editing.id}`, payload);
            setNotice("Đã cập nhật SKU.");
          } else {
            const createdSku = await api.product.post("/skus", {
              listingId: id,
              ...payload,
              ...(values.warehouseAddressId
                ? { warehouseAddressId: values.warehouseAddressId }
                : {}),
            });
            const initialOnHand = Math.max(0, Number(values.initialOnHand || 0));
            if (initialOnHand > 0) {
              try {
                await createInventoryForSku(createdSku.id, initialOnHand, "Tồn kho ban đầu khi tạo SKU");
              } catch (error) {
                const recovery = error?.status === 409
                  ? "SKU đã tạo và inventory đã tồn tại. Hãy dùng thao tác Nhập / xuất trong bảng SKU."
                  : `SKU đã tạo, nhưng chưa khởi tạo được tồn kho: ${error.message || "hãy dùng thao tác Khởi tạo kho trong bảng SKU."}`;
                setNotice(recovery);
                await reload();
                return;
              }
            }
            setNotice(initialOnHand > 0 ? "Đã thêm SKU và khởi tạo tồn kho." : "Đã thêm SKU.");
          }
          await reload();
        }}
      />

      <EntityFormModal
        open={Boolean(stockForm.sku)}
        onClose={() => setStockForm({ sku: null, inventory: null })}
        title={`${stockForm.inventory ? "Điều chỉnh tồn kho" : "Khởi tạo tồn kho"} · ${stockForm.sku?.sellerSku || ""}`}
        description={stockForm.inventory ? `Khả dụng hiện tại: ${formatNumber(stockForm.inventory.availableQuantity)} · Số lượng nhập dương, xuất âm. Không thể xuất thấp hơn lượng đang giữ.` : "Tồn kho sẽ được khởi tạo cùng movement mở sổ để lưu lịch sử."}
        fields={stockForm.inventory ? [
          { name: "delta", label: "Số lượng thay đổi (+ nhập / − xuất)", type: "number", required: true, step: 1, help: "Ví dụ 20 để nhập thêm, -3 để xuất." },
          { name: "reason", label: "Lý do", required: true, fullWidth: true },
        ] : [
          { name: "initialOnHand", label: "Số lượng ban đầu", type: "number", min: 0, required: true, step: 1 },
          { name: "reason", label: "Lý do", required: true, fullWidth: true, defaultValue: "Khởi tạo tồn kho SKU" },
        ]}
        initialValues={stockForm.inventory ? {} : { initialOnHand: 0, reason: "Khởi tạo tồn kho SKU" }}
        submitLabel={stockForm.inventory ? "Lưu điều chỉnh" : "Tạo tồn kho"}
        onSubmit={async (values) => {
          if (!stockForm.inventory) {
            await createInventoryForSku(stockForm.sku.id, Number(values.initialOnHand), values.reason);
          } else {
            const delta = Number(values.delta);
            if (!Number.isSafeInteger(delta) || delta === 0) throw new Error("Số lượng thay đổi phải là số nguyên khác 0.");
            await api.product.post(`/inventories/${stockForm.inventory.id}/adjustments`, { onHandDelta: delta, reason: values.reason.trim(), idempotencyKey: uuid() });
          }
          setStockForm({ sku: null, inventory: null });
          setNotice("Đã cập nhật tồn kho và lịch sử biến động.");
          await reload();
        }}
      />

      <EntityFormModal
        open={warehouseForm.open}
        onClose={() => setWarehouseForm({ open: false, sku: null })}
        title={`Gán kho xuất hàng · ${warehouseForm.sku?.sellerSku || ""}`}
        description="Kho này được dùng làm điểm lấy hàng khi tính phí vận chuyển cho SKU."
        fields={[
          {
            name: "warehouseAddressId",
            label: "Kho xuất hàng",
            type: "select",
            required: true,
            fullWidth: true,
            options: warehouseOptions,
            help: warehouseOptions.length
              ? "Chỉ địa chỉ WAREHOUSE/BUSINESS của seller mới được chọn."
              : "Seller chưa có địa chỉ WAREHOUSE/BUSINESS. Thêm tại Cài đặt seller trước.",
          },
        ]}
        initialValues={{
          warehouseAddressId: warehouseForm.sku?.warehouseAddressId || "",
        }}
        submitLabel="Lưu kho"
        onSubmit={async (values) => {
          await api.product.patch(
            `/skus/${warehouseForm.sku.id}/warehouse`,
            { warehouseAddressId: values.warehouseAddressId },
          );
          setNotice("Đã gán kho xuất hàng cho SKU.");
          await reload();
        }}
      />

      <SkuSpecsModal
        sku={specSku}
        open={Boolean(specSku)}
        onClose={() => setSpecSku(null)}
        onSaved={() => setNotice("Đã lưu thông số SKU.")}
      />

      <ApprovalModal
        open={scope === "admin" && Boolean(approvalInitialStatus)}
        onClose={() => setApprovalInitialStatus(null)}
        subject={`${listing.title || `Listing ${shortId(listing.id)}`} · ${
          product?.name || shortId(listing.productId)
        }`}
        entityLabel="listing"
        currentStatus={listing.listingStatus}
        initialStatus={approvalInitialStatus || "APPROVED"}
        help="Product Service cập nhật qua PATCH /listings/{id}/status. Listing APPROVED mới được index ra storefront."
        onSubmit={async ({ status, reason }) => {
          await api.product.patch(`/listings/${id}/status`, {
            listingStatus: status,
            ...(status === "REJECTED" ? { rejectionReason: reason } : {}),
          });
          setNotice(
            `${approvalActionLabel(status)} listing “${
              listing.title || shortId(listing.id)
            }”.`,
          );
          await reload();
        }}
      />

      <ConfirmModal
        open={deleteListingOpen}
        onClose={() => setDeleteListingOpen(false)}
        onConfirm={async () => {
          await api.product.delete(`/listings/${id}`);
          router.push(`${basePath}/listings`);
        }}
        title="Xoá listing"
        description={`Bạn chắc chắn muốn xoá listing “${
          listing.title || shortId(listing.id)
        }”?`}
        confirmLabel="Xoá listing"
      />

      {currentDelete && deleteTarget && (
        <ConfirmModal
          open
          onClose={() => setDeleteTarget(null)}
          onConfirm={async () => {
            await currentDelete.run(deleteTarget.item);
            setNotice(currentDelete.message);
            await reload();
          }}
          title={currentDelete.title}
          description={currentDelete.description(deleteTarget.item)}
          confirmLabel={currentDelete.confirm}
        />
      )}
    </div>
        );
      })()}
    </NanoReveal>
  );
}
