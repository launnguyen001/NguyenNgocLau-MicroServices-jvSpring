"use client";

import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import AddressMapFormFields from "@/components/address-map-form-fields";
import { AdminDetailSkeleton, NanoReveal } from "@/components/nano-loading";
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
  SectionHeading,
  StatusBadge,
  buttonClass,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatDateTime, shortId, valueOrDash } from "@/lib/format";

const ACCOUNT_STATUSES = ["ACTIVE", "LOCKED", "SUSPENDED", "CLOSED"];

const ADDRESS_FIELDS = [
  { name: "label", label: "Nhãn", placeholder: "Nhà riêng, Văn phòng…" },
  { name: "recipientName", label: "Người nhận", required: true },
  {
    name: "recipientPhoneE164",
    label: "Số điện thoại (E.164)",
    required: true,
    placeholder: "+84901234567",
    help: "Bắt buộc bắt đầu bằng + và mã quốc gia.",
  },
  {
    name: "countryCode",
    label: "Mã quốc gia",
    required: true,
    defaultValue: "VN",
    help: "Hai chữ cái in hoa, ví dụ VN.",
  },
  { name: "postalCode", label: "Mã bưu chính" },
  { name: "region", label: "Tỉnh / bang", required: true },
  { name: "city", label: "Thành phố", required: true },
  { name: "district", label: "Quận / huyện", required: true },
  { name: "ward", label: "Phường / xã", required: true },
  { name: "addressLine1", label: "Địa chỉ dòng 1", required: true, fullWidth: true },
  { name: "addressLine2", label: "Địa chỉ dòng 2", fullWidth: true },
  {
    name: "defaultShipping",
    label: "Địa chỉ giao hàng mặc định",
    type: "checkbox",
  },
  {
    name: "defaultBilling",
    label: "Địa chỉ thanh toán mặc định",
    type: "checkbox",
  },
];

function addressPayload(values) {
  return {
    label: values.label?.trim() || null,
    recipientName: values.recipientName?.trim(),
    recipientPhoneE164: values.recipientPhoneE164?.trim(),
    countryCode: values.countryCode?.trim().toUpperCase(),
    postalCode: values.postalCode?.trim() || null,
    region: values.region?.trim() || null,
    city: values.city?.trim(),
    district: values.district?.trim() || null,
    ward: values.ward?.trim() || null,
    addressLine1: values.addressLine1?.trim(),
    addressLine2: values.addressLine2?.trim() || null,
    defaultShipping: Boolean(values.defaultShipping),
    defaultBilling: Boolean(values.defaultBilling),
  };
}

function AddressLines({ address }) {
  return (
    <div className="mt-0.5 text-sm leading-6 text-slate-500">
      {[
        address.addressLine1,
        address.addressLine2,
        address.ward,
        address.district,
        address.city,
        address.region,
        address.countryCode,
      ]
        .filter(Boolean)
        .join(", ")}
    </div>
  );
}

export default function AdminUserDetailPage() {
  const params = useParams();
  const router = useRouter();
  const id = params?.id;
  const [notice, setNotice] = useState("");
  const [accountOpen, setAccountOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);
  const [closingOpen, setClosingOpen] = useState(false);
  const [addressForm, setAddressForm] = useState({ open: false, editing: null });
  const [deletingAddress, setDeletingAddress] = useState(null);

  const data = useAsync(async () => {
    const [user, addresses] = await Promise.all([
      api.user.get(`/users/${id}`),
      api.user.get(`/users/${id}/addresses`).catch(() => []),
    ]);
    return { user, addresses };
  }, [id]);

  const addressInitial = useMemo(() => {
    if (!addressForm.editing) return {};
    return { ...addressForm.editing };
  }, [addressForm.editing]);

  return (
    <NanoReveal
      loading={data.loading}
      label="Đang tải hồ sơ người dùng…"
      skeleton={<AdminDetailSkeleton label="Đang tải hồ sơ người dùng…" />}
    >
      {(() => {
        if (data.loading) return null;
        if (data.error || !data.data?.user) {
          return (
            <div>
              <Alert tone="danger" title="Không tải được người dùng">
                {data.error?.message || "Người dùng không tồn tại."}
              </Alert>
              <Link href="/admin/users" className={buttonClass("secondary", "md", "mt-4")}>
                <Icon name="arrowLeft" size={16} />
                Danh sách người dùng
              </Link>
            </div>
          );
        }

        const { user, addresses } = data.data;

        return (
          <div>
      <Link
        href="/admin/users"
        className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-slate-500 hover:text-slate-800"
      >
        <Icon name="arrowLeft" size={15} />
        Tất cả người dùng
      </Link>

      <PageHeader
        eyebrow="Hồ sơ người dùng"
        title={user.displayName || "Chưa đặt tên"}
        description={`${user.email || user.phoneE164 || "Không có liên hệ"} · ${user.id}`}
        actions={
          <>
            <Button variant="secondary" onClick={() => setProfileOpen(true)}>
              <Icon name="user" size={16} />
              Sửa hồ sơ
            </Button>
            <Button variant="secondary" onClick={() => setAccountOpen(true)}>
              <Icon name="settings" size={16} />
              Sửa tài khoản
            </Button>
            <Button
              variant="danger"
              onClick={() => setClosingOpen(true)}
              disabled={user.accountStatus === "CLOSED"}
            >
              <Icon name="trash" size={16} />
              Đóng tài khoản
            </Button>
          </>
        }
      />

      {notice && (
        <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>
          {notice}
        </Alert>
      )}

      <div className="mt-6 grid gap-5 lg:grid-cols-[0.8fr_1.2fr]">
        <Card className="overflow-hidden">
          <div className="gradient-mesh h-24" />
          <div className="px-6 pb-6">
            <div className="-mt-9 flex items-end justify-between">
              <Avatar
                name={user.displayName || user.email || user.id}
                src={user.avatarUrl}
                size={72}
                className="ring-4 ring-white"
              />
              <StatusBadge status={user.accountStatus} />
            </div>
            <h2 className="mt-3 text-xl font-bold text-slate-900">
              {user.displayName || "Chưa đặt tên"}
            </h2>
            <div className="mt-4 space-y-3 border-t border-slate-100 pt-4 text-sm">
              <div className="flex justify-between gap-4">
                <span className="text-slate-500">Email</span>
                <span className="truncate font-medium text-slate-800">
                  {valueOrDash(user.email)}
                </span>
              </div>
              <div className="flex justify-between gap-4">
                <span className="text-slate-500">Điện thoại</span>
                <span className="font-medium text-slate-800">
                  {valueOrDash(user.phoneE164)}
                </span>
              </div>
              <div className="flex justify-between gap-4">
                <span className="text-slate-500">User ID</span>
                <span className="truncate font-mono text-xs text-slate-700">
                  {user.id}
                </span>
              </div>
              <div className="flex justify-between gap-4">
                <span className="text-slate-500">Tạo lúc</span>
                <span className="font-medium text-slate-800">
                  {formatDateTime(user.createdAt)}
                </span>
              </div>
              <div className="flex justify-between gap-4">
                <span className="text-slate-500">Cập nhật</span>
                <span className="font-medium text-slate-800">
                  {formatDateTime(user.updatedAt)}
                </span>
              </div>
            </div>
            {user.avatarUrl && (
              <div className="mt-4 rounded-xl bg-slate-50 p-3 text-xs text-slate-500">
                <div className="font-semibold text-slate-600">Avatar URL</div>
                <div className="mt-1 break-all">{user.avatarUrl}</div>
              </div>
            )}
          </div>
        </Card>

        <Card className="p-5">
          <SectionHeading
            icon="mapPin"
            title="Địa chỉ"
            description="Địa chỉ giao hàng và thanh toán của người dùng."
            actions={
              <Button
                size="sm"
                onClick={() => setAddressForm({ open: true, editing: null })}
              >
                <Icon name="plus" size={14} />
                Thêm địa chỉ
              </Button>
            }
          />

          <div className="mt-4 space-y-3">
            {addresses.length ? (
              addresses.map((address) => (
                <div
                  key={address.id}
                  className="rounded-xl border border-slate-200 p-4 transition hover:border-slate-300"
                >
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div>
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span className="text-sm font-bold text-slate-900">
                          {address.label || address.recipientName}
                        </span>
                        {address.defaultShipping && (
                          <Badge tone="green">Giao hàng mặc định</Badge>
                        )}
                        {address.defaultBilling && (
                          <Badge tone="blue">Thanh toán mặc định</Badge>
                        )}
                      </div>
                      <div className="mt-1 text-sm text-slate-600">
                        {address.recipientName} · {address.recipientPhoneE164}
                      </div>
                      <AddressLines address={address} />
                    </div>
                    <div className="flex gap-1">
                      <button
                        type="button"
                        className="btn btn-ghost btn-sm px-2"
                        onClick={() =>
                          setAddressForm({ open: true, editing: address })
                        }
                        aria-label="Sửa địa chỉ"
                      >
                        <Icon name="edit" size={15} />
                      </button>
                      <button
                        type="button"
                        className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                        onClick={() => setDeletingAddress(address)}
                        aria-label="Xoá địa chỉ"
                      >
                        <Icon name="trash" size={15} />
                      </button>
                    </div>
                  </div>
                </div>
              ))
            ) : (
              <EmptyState
                icon="mapPin"
                title="Chưa có địa chỉ"
                description="Thêm địa chỉ để người dùng có thể đặt hàng khi Order Service hoạt động."
              />
            )}
          </div>
        </Card>
      </div>

      <EntityFormModal
        open={accountOpen}
        onClose={() => setAccountOpen(false)}
        title="Cập nhật tài khoản"
        description="Cập nhật thông tin liên hệ và trạng thái tài khoản."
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
          email: user.email || "",
          phoneE164: user.phoneE164 || "",
          accountStatus: user.accountStatus || "ACTIVE",
        }}
        onSubmit={async (values) => {
          await api.user.put(`/users/${id}`, {
            email: values.email.trim() || null,
            phoneE164: values.phoneE164.trim() || null,
            accountStatus: values.accountStatus,
          });
          setNotice("Đã cập nhật tài khoản.");
          await data.reload();
        }}
      />

      <EntityFormModal
        open={profileOpen}
        onClose={() => setProfileOpen(false)}
        title="Cập nhật hồ sơ"
        description="Cập nhật tên hiển thị và ảnh đại diện."
        fields={[
          { name: "displayName", label: "Tên hiển thị", required: true, fullWidth: true },
          { name: "avatarUrl", label: "URL ảnh đại diện", placeholder: "https://…", fullWidth: true },
        ]}
        initialValues={{
          displayName: user.displayName || "",
          avatarUrl: user.avatarUrl || "",
        }}
        onSubmit={async (values) => {
          await api.user.put(`/users/${id}/profile`, {
            displayName: values.displayName.trim(),
            avatarUrl: values.avatarUrl.trim() || null,
          });
          setNotice("Đã cập nhật hồ sơ.");
          await data.reload();
        }}
      />

      <EntityFormModal
        open={addressForm.open}
        onClose={() => setAddressForm({ open: false, editing: null })}
        title={addressForm.editing ? "Sửa địa chỉ" : "Thêm địa chỉ"}
        description="Tìm địa chỉ hoặc ghim vị trí trên bản đồ để tự điền đủ thông tin giao hàng. Kiểm tra lại địa chỉ cụ thể trước khi lưu."
        fields={ADDRESS_FIELDS}
        initialValues={addressInitial}
        size="lg"
        submitLabel={addressForm.editing ? "Lưu thay đổi" : "Thêm địa chỉ"}
        onSubmit={async (values) => {
          const payload = addressPayload(values);
          if (addressForm.editing) {
            await api.user.put(
              `/users/${id}/addresses/${addressForm.editing.id}`,
              payload,
            );
            setNotice("Đã cập nhật địa chỉ.");
          } else {
            await api.user.post(`/users/${id}/addresses`, payload);
            setNotice("Đã thêm địa chỉ.");
          }
          await data.reload();
        }}
      >
        {({ values, update }) => (
          <AddressMapFormFields enabled={addressForm.open} values={values} update={update} />
        )}
      </EntityFormModal>

      <ConfirmModal
        open={Boolean(deletingAddress)}
        onClose={() => setDeletingAddress(null)}
        onConfirm={async () => {
          await api.user.delete(
            `/users/${id}/addresses/${deletingAddress.id}`,
          );
          setNotice("Đã xoá địa chỉ.");
          await data.reload();
        }}
        title="Xoá địa chỉ"
        description={`Bạn chắc chắn muốn xoá địa chỉ “${
          deletingAddress?.label || deletingAddress?.recipientName || ""
        }”?`}
        confirmLabel="Xoá địa chỉ"
      />

      <ConfirmModal
        open={closingOpen}
        onClose={() => setClosingOpen(false)}
        onConfirm={async () => {
          await api.user.delete(`/users/${id}`);
          router.push("/admin/users");
        }}
        title="Đóng tài khoản"
        description={`Đóng tài khoản “${
          user.displayName || user.email || shortId(user.id)
        }”? Đây là soft-close, trạng thái chuyển sang CLOSED.`}
        confirmLabel="Đóng tài khoản"
      />
    </div>
        );
      })()}
    </NanoReveal>
  );
}
