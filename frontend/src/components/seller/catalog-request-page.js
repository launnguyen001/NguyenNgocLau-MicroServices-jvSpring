"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import Icon from "@/components/icons";
import { AdminTableSkeleton, NanoReveal } from "@/components/nano-loading";
import {
  Alert,
  Badge,
  Button,
  Card,
  EmptyState,
  Field,
  Input,
  PageHeader,
  Select,
  StatusBadge,
  Textarea,
} from "@/components/ui";
import { api } from "@/lib/api";
import { formatDateTime } from "@/lib/format";
import { useSeller } from "@/lib/seller-context";

function slugify(value) {
  return (value || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/đ/g, "d")
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");
}

const TYPE_CONFIG = {
  brand: {
    id: "brand",
    label: "Thương hiệu",
    icon: "tag",
    eyebrow: "Catalog seller",
    title: "Đề xuất thương hiệu",
    description:
      "Gửi đề xuất brand mới cho marketplace. Brand chỉ xuất hiện trong catalog chung sau khi admin phê duyệt.",
    submitLabel: "Gửi đề xuất Brand",
    emptyTitle: "Chưa có đề xuất thương hiệu",
    emptyDescription: "Khi cần brand mới, hãy điền form và gửi cho admin.",
    listTitle: "Lịch sử đề xuất thương hiệu",
    listDescription: "Theo dõi trạng thái các đề xuất brand của cửa hàng.",
    otherHref: "/seller/catalog-requests/category",
    otherLabel: "Đề xuất danh mục",
  },
  category: {
    id: "category",
    label: "Danh mục",
    icon: "layers",
    eyebrow: "Catalog seller",
    title: "Đề xuất danh mục",
    description:
      "Gửi đề xuất category mới cho marketplace. Category chỉ xuất hiện trong catalog chung sau khi admin phê duyệt.",
    submitLabel: "Gửi đề xuất Category",
    emptyTitle: "Chưa có đề xuất danh mục",
    emptyDescription: "Khi cần category mới, hãy điền form và gửi cho admin.",
    listTitle: "Lịch sử đề xuất danh mục",
    listDescription: "Theo dõi trạng thái các đề xuất category của cửa hàng.",
    otherHref: "/seller/catalog-requests/brand",
    otherLabel: "Đề xuất thương hiệu",
  },
};

function SubmissionStatusHint() {
  const items = [
    {
      status: "PENDING_REVIEW",
      text: "Đang chờ admin kiểm duyệt.",
      className: "border-amber-200 bg-amber-50 text-amber-800",
      labelClassName: "text-amber-700",
    },
    {
      status: "APPROVED",
      text: "Đã duyệt, có thể dùng trong catalog.",
      className: "border-emerald-200 bg-emerald-50 text-emerald-800",
      labelClassName: "text-emerald-700",
    },
    {
      status: "REJECTED",
      text: "Bị từ chối, xem lý do và gửi lại phù hợp.",
      className: "border-rose-200 bg-rose-50 text-rose-800",
      labelClassName: "text-rose-700",
    },
    {
      status: "SUSPENDED",
      text: "Đang tạm ngưng; chỉnh sửa theo phản hồi rồi gửi lại để admin duyệt.",
      className: "border-orange-200 bg-orange-50 text-orange-800",
      labelClassName: "text-orange-700",
    },
  ];
  return (
    <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
      {items.map((item) => (
        <div key={item.status} className={`rounded-xl border px-4 py-3 ${item.className}`}>
          <div className={`text-xs font-semibold uppercase tracking-wide ${item.labelClassName}`}>
            {item.status}
          </div>
          <p className="mt-1 text-xs">{item.text}</p>
        </div>
      ))}
    </div>
  );
}

function TypeSwitch({ active }) {
  return (
    <div className="inline-flex rounded-xl border border-slate-200 bg-white p-1 shadow-sm">
      {Object.values(TYPE_CONFIG).map((tab) => {
        const isActive = active === tab.id;
        const className = `inline-flex items-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold transition ${
          isActive
            ? "bg-brand-600 text-white shadow-sm"
            : "text-slate-600 hover:bg-slate-50 hover:text-slate-900"
        }`;
        return (
          <Link key={tab.id} href={tab.id === "brand" ? "/seller/catalog-requests/brand" : "/seller/catalog-requests/category"} className={className}>
            <Icon name={tab.icon} size={15} />
            {tab.label}
          </Link>
        );
      })}
    </div>
  );
}

export default function CatalogRequestPage({ type }) {
  const config = TYPE_CONFIG[type] || TYPE_CONFIG.brand;
  const { seller, role } = useSeller();
  const canSubmit = role === "OWNER" || role === "MANAGER";

  const [brand, setBrand] = useState({ name: "", slug: "", description: "", slugTouched: false });
  const [category, setCategory] = useState({
    name: "",
    slug: "",
    description: "",
    parentCategoryId: "",
    slugTouched: false,
  });
  const [categories, setCategories] = useState([]);
  const [submissions, setSubmissions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [editing, setEditing] = useState(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const load = useCallback(async () => {
    if (!seller?.id || !canSubmit) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError("");
    try {
      const requests = [api.product.get("/catalog-submissions/mine")];
      if (type === "category") {
        requests.push(api.product.get("/categories?size=200&sort=name,asc"));
      }
      const [mine, allCategories] = await Promise.all(requests);
      setSubmissions(Array.isArray(mine) ? mine : []);
      if (type === "category") {
        const approvedCategories = ((allCategories?.content) || []).filter(
          (item) => item.approvalStatus === "APPROVED" && (item.active ?? item.isActive) !== false,
        );
        setCategories(approvedCategories);
      }
    } catch (e) {
      setError(e.message || "Không tải được dữ liệu đề xuất catalog.");
    } finally {
      setLoading(false);
    }
  }, [seller?.id, canSubmit, type]);

  useEffect(() => {
    load();
  }, [load]);

  const filteredSubmissions = useMemo(
    () => submissions.filter((item) => item.resourceType === (type === "brand" ? "BRAND" : "CATEGORY")),
    [submissions, type],
  );

  function beginEdit(item) {
    setEditing(item);
    if (item.resourceType === "BRAND") {
      setBrand({ name: item.name || "", slug: item.slug || "", description: item.description || "", slugTouched: true });
    } else {
      setCategory({ name: item.name || "", slug: item.slug || "", description: item.description || "", parentCategoryId: item.parentCategoryId || "", slugTouched: true });
    }
    setError("");
    setNotice("");
  }

  function cancelEdit() {
    setEditing(null);
    setBrand({ name: "", slug: "", description: "", slugTouched: false });
    setCategory({ name: "", slug: "", description: "", parentCategoryId: "", slugTouched: false });
  }

  async function submitBrand(event) {
    event.preventDefault();
    setSaving(true);
    setError("");
    setNotice("");
    try {
      const payload = {
        sellerId: seller.id,
        name: brand.name.trim(),
        slug: brand.slug.trim(),
        description: brand.description.trim() || null,
      };
      if (editing?.resourceType === "BRAND") await api.product.put(`/catalog-submissions/brands/${editing.id}`, payload);
      else await api.product.post("/catalog-submissions/brands", payload);
      setBrand({ name: "", slug: "", description: "", slugTouched: false });
      setEditing(null);
      setNotice(`${editing ? "Đã gửi lại" : "Đã gửi"} đề xuất thương hiệu. Admin sẽ kiểm duyệt trước khi brand xuất hiện trong catalog.`);
      await load();
    } catch (e) {
      setError(e.message || "Không gửi được đề xuất thương hiệu.");
    } finally {
      setSaving(false);
    }
  }

  async function submitCategory(event) {
    event.preventDefault();
    setSaving(true);
    setError("");
    setNotice("");
    try {
      const payload = {
        sellerId: seller.id,
        name: category.name.trim(),
        slug: category.slug.trim(),
        description: category.description.trim() || null,
        parentCategoryId: category.parentCategoryId || null,
        displayOrder: 0,
      };
      if (editing?.resourceType === "CATEGORY") await api.product.put(`/catalog-submissions/categories/${editing.id}`, payload);
      else await api.product.post("/catalog-submissions/categories", payload);
      setCategory({ name: "", slug: "", description: "", parentCategoryId: "", slugTouched: false });
      setEditing(null);
      setNotice(`${editing ? "Đã gửi lại" : "Đã gửi"} đề xuất danh mục. Admin sẽ kiểm duyệt trước khi category xuất hiện trong catalog.`);
      await load();
    } catch (e) {
      setError(e.message || "Không gửi được đề xuất danh mục.");
    } finally {
      setSaving(false);
    }
  }

  if (!canSubmit) {
    return (
      <div className="mx-auto max-w-4xl p-6 sm:p-8">
        <Alert tone="warning" title="Không có quyền gửi đề xuất">
          Chỉ thành viên có vai trò <strong>OWNER</strong> hoặc <strong>MANAGER</strong> mới có thể đề xuất Brand/Category.
        </Alert>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6">
      <PageHeader
        eyebrow={config.eyebrow}
        title={config.title}
        description={config.description}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <Link href={config.otherHref} className="btn btn-secondary">
              <Icon name={type === "brand" ? "layers" : "tag"} size={15} />
              {config.otherLabel}
            </Link>
            <Button variant="secondary" onClick={load} loading={loading}>
              <Icon name="refresh" size={15} />
              Làm mới
            </Button>
          </div>
        }
      />

      {error && (
        <Alert tone="danger" className="mt-5" onClose={() => setError("")}>
          {error}
        </Alert>
      )}
      {notice && (
        <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>
          {notice}
        </Alert>
      )}

      <div className="mt-6">
        <SubmissionStatusHint />
      </div>

      <div className="mt-6">
        <TypeSwitch active={type} />
      </div>

      <div className="mt-6 grid gap-6 xl:grid-cols-[minmax(0,1.05fr)_minmax(0,0.95fr)]">
        <Card className="p-0 overflow-hidden">
          <div className="border-b border-slate-200 bg-slate-50/70 px-5 py-4">
            <div className="flex items-start justify-between gap-3">
              <div>
                <h2 className="text-base font-bold text-slate-900">{editing ? "Chỉnh sửa đề xuất" : "Tạo đề xuất mới"}</h2>
                <p className="mt-1 text-sm text-slate-500">
                  Điền thông tin rõ ràng để admin duyệt nhanh hơn.
                </p>
              </div>
              <Badge tone="blue">Seller request</Badge>
            </div>
          </div>

          <div className="p-5 sm:p-6">
            {type === "brand" ? (
              <form onSubmit={submitBrand} className="space-y-5">
                <div className="rounded-xl border border-slate-200 bg-slate-50 px-4 py-3">
                  <div className="flex items-start gap-3">
                    <span className="mt-0.5 flex h-9 w-9 items-center justify-center rounded-lg bg-brand-100 text-brand-700">
                      <Icon name="tag" size={18} />
                    </span>
                    <div>
                      <div className="text-sm font-semibold text-slate-900">Thông tin thương hiệu</div>
                      <p className="mt-1 text-sm text-slate-600">
                        Dùng khi cửa hàng cần một brand chưa có trong catalog chung.
                      </p>
                    </div>
                  </div>
                </div>

                <Field label="Tên thương hiệu" required hint="Tên hiển thị công khai.">
                  <Input
                    required
                    maxLength={160}
                    value={brand.name}
                    onChange={(e) => {
                      const name = e.target.value;
                      setBrand((prev) => ({
                        ...prev,
                        name,
                        slug: prev.slugTouched ? prev.slug : slugify(name),
                      }));
                    }}
                    placeholder="VD: Acme Electronics"
                  />
                </Field>

                <Field label="Slug" required hint="Dùng cho URL/định danh. Có thể chỉnh lại.">
                  <Input
                    required
                    maxLength={180}
                    value={brand.slug}
                    onChange={(e) =>
                      setBrand((prev) => ({ ...prev, slug: e.target.value, slugTouched: true }))
                    }
                    placeholder="acme-electronics"
                  />
                </Field>

                <Field label="Mô tả" hint="Mô tả ngắn giúp admin duyệt nhanh hơn (không bắt buộc).">
                  <Textarea
                    rows={4}
                    maxLength={4000}
                    value={brand.description}
                    onChange={(e) => setBrand((prev) => ({ ...prev, description: e.target.value }))}
                    placeholder="Brand chuyên về..."
                  />
                </Field>

                <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 pt-4">
                  <p className="text-xs text-slate-500">Đề xuất sẽ được gắn với seller hiện tại.</p>
                  {editing && <Button type="button" variant="secondary" onClick={cancelEdit}>Hủy sửa</Button>}
                  <Button type="submit" loading={saving} disabled={!brand.name.trim() || !brand.slug.trim()}>
                    <Icon name="send" size={15} />
                    {editing ? "Gửi lại để duyệt" : config.submitLabel}
                  </Button>
                </div>
              </form>
            ) : (
              <form onSubmit={submitCategory} className="space-y-5">
                <div className="rounded-xl border border-slate-200 bg-slate-50 px-4 py-3">
                  <div className="flex items-start gap-3">
                    <span className="mt-0.5 flex h-9 w-9 items-center justify-center rounded-lg bg-emerald-100 text-emerald-700">
                      <Icon name="layers" size={18} />
                    </span>
                    <div>
                      <div className="text-sm font-semibold text-slate-900">Thông tin danh mục</div>
                      <p className="mt-1 text-sm text-slate-600">
                        Tạo category gốc hoặc category con thuộc một danh mục đã được duyệt.
                      </p>
                    </div>
                  </div>
                </div>

                <Field label="Tên danh mục" required hint="Tên rõ ràng, dễ hiểu cho người mua.">
                  <Input
                    required
                    maxLength={160}
                    value={category.name}
                    onChange={(e) => {
                      const name = e.target.value;
                      setCategory((prev) => ({
                        ...prev,
                        name,
                        slug: prev.slugTouched ? prev.slug : slugify(name),
                      }));
                    }}
                    placeholder="VD: Tai nghe không dây"
                  />
                </Field>

                <Field label="Slug" required hint="Dùng cho URL/định danh. Có thể chỉnh lại.">
                  <Input
                    required
                    maxLength={180}
                    value={category.slug}
                    onChange={(e) =>
                      setCategory((prev) => ({ ...prev, slug: e.target.value, slugTouched: true }))
                    }
                    placeholder="tai-nghe-khong-day"
                  />
                </Field>

                <Field label="Danh mục cha" hint="Để trống nếu đây là danh mục gốc.">
                  <Select
                    value={category.parentCategoryId}
                    onChange={(e) => setCategory((prev) => ({ ...prev, parentCategoryId: e.target.value }))}
                  >
                    <option value="">— Danh mục gốc —</option>
                    {categories.map((item) => (
                      <option key={item.id} value={item.id}>
                        {item.name}
                      </option>
                    ))}
                  </Select>
                </Field>

                <Field label="Mô tả" hint="Mô tả ngắn giúp admin duyệt nhanh hơn (không bắt buộc).">
                  <Textarea
                    rows={4}
                    maxLength={4000}
                    value={category.description}
                    onChange={(e) => setCategory((prev) => ({ ...prev, description: e.target.value }))}
                    placeholder="Danh mục dành cho..."
                  />
                </Field>

                <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 pt-4">
                  <p className="text-xs text-slate-500">Chỉ category đã duyệt mới chọn làm danh mục cha.</p>
                  {editing && <Button type="button" variant="secondary" onClick={cancelEdit}>Hủy sửa</Button>}
                  <Button type="submit" loading={saving} disabled={!category.name.trim() || !category.slug.trim()}>
                    <Icon name="send" size={15} />
                    {editing ? "Gửi lại để duyệt" : config.submitLabel}
                  </Button>
                </div>
              </form>
            )}
          </div>
        </Card>

        <Card className="p-0 overflow-hidden">
          <div className="border-b border-slate-200 px-5 py-4">
            <div className="flex items-start justify-between gap-3">
              <div>
                <h2 className="text-base font-bold text-slate-900">{config.listTitle}</h2>
                <p className="mt-1 text-sm text-slate-500">{config.listDescription}</p>
              </div>
              <Badge tone="slate">{filteredSubmissions.length} mục</Badge>
            </div>
          </div>

          <NanoReveal
            loading={loading}
            className="p-5"
            label="Đang tải danh sách đề xuất…"
            skeleton={<AdminTableSkeleton rows={4} cols={6} compactBanner label="Đang tải đề xuất…" />}
          >
          {filteredSubmissions.length === 0 ? (
            <div>
              <EmptyState
                icon={config.icon}
                title={config.emptyTitle}
                description={config.emptyDescription}
              />
            </div>
          ) : (
            <div className="-m-5 overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Tên</th>
                    <th>Slug</th>
                    <th>Trạng thái</th>
                    <th>Ngày gửi</th>
                    <th>Phản hồi</th>
                    <th></th>
                  </tr>
                </thead>
                <tbody>
                  {filteredSubmissions.map((item) => (
                    <tr key={item.id}>
                      <td>
                        <div className="font-semibold text-slate-800">{item.name}</div>
                        <div className="mt-0.5 text-xs text-slate-400">{item.resourceType}</div>
                      </td>
                      <td>
                        <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-600">
                          {item.slug}
                        </code>
                      </td>
                      <td>
                        <StatusBadge status={item.status} />
                      </td>
                      <td className="whitespace-nowrap text-xs text-slate-500">{formatDateTime(item.submittedAt)}</td>
                      <td className="max-w-xs text-xs">
                        {item.rejectionReason || item.reason ? (
                          <span className="text-rose-600">{item.rejectionReason || item.reason}</span>
                        ) : item.status === "APPROVED" ? (
                          <span className="text-emerald-600">Đã được duyệt.</span>
                        ) : (
                          <span className="text-slate-400">Đang chờ admin xử lý.</span>
                        )}
                      </td>
                      <td>
                        {["REJECTED", "SUSPENDED"].includes(item.status) && (
                          <Button size="sm" variant="secondary" onClick={() => beginEdit(item)}>Sửa và gửi lại</Button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          </NanoReveal>
        </Card>
      </div>
    </div>
  );
}
