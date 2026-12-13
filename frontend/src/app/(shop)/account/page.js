"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import AddressMapFormFields from "@/components/address-map-form-fields";
import {
  Alert,
  Avatar,
  Badge,
  Button,
  Card,
  ConfirmModal,
  EmptyState,
  EntityFormModal,
  Field,
  LoadingPanel,
  PageHeader,
  StatusBadge,
  buttonClass,
} from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatDateTime, valueOrDash } from "@/lib/format";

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
    label: "Đặt làm địa chỉ giao hàng mặc định",
    type: "checkbox",
  },
  {
    name: "defaultBilling",
    label: "Đặt làm địa chỉ thanh toán mặc định",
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

export default function AccountPage() {
  const { session, ready, logout, isAdmin, hasRole, refreshSession } = useAuth();
  const [profileOpen, setProfileOpen] = useState(false);
  const [accountOpen, setAccountOpen] = useState(false);
  const [passwordOpen, setPasswordOpen] = useState(false);
  const [addressOpen, setAddressOpen] = useState(false);
  const [editingAddress, setEditingAddress] = useState(null);
  const [deletingAddress, setDeletingAddress] = useState(null);

  const enabled = ready && Boolean(session?.userId);
  const user = useAsync(
    () => api.user.get("/me"),
    [session?.userId],
    enabled,
  );
  const addresses = useAsync(
    () => api.user.get("/me/addresses"),
    [session?.userId],
    enabled,
  );

  const profileInitial = useMemo(
    () => ({
      displayName: user.data?.displayName || "",
      avatarUrl: user.data?.avatarUrl || "",
    }),
    [user.data],
  );

  const accountInitial = useMemo(
    () => ({
      email: user.data?.email || "",
      phoneE164: user.data?.phoneE164 || "",
    }),
    [user.data],
  );

  const invitations = useAsync(() => api.user.get("/me/seller-invitations"), [session?.userId], enabled);

  const addressInitial = useMemo(() => {
    if (!editingAddress) return {};
    return {
      ...editingAddress,
      defaultShipping: editingAddress.defaultShipping,
      defaultBilling: editingAddress.defaultBilling,
    };
  }, [editingAddress]);

  if (!ready) {
    return (
      <div className="shop-container py-12">
        <LoadingPanel label="Đang tải tài khoản…" rows={4} />
      </div>
    );
  }

  if (!session) {
    return (
      <div className="shop-container py-16">
        <Card className="mx-auto max-w-xl p-8 text-center">
          <span className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-brand-50 text-brand-700">
            <Icon name="user" size={26} />
          </span>
          <h1 className="mt-4 text-2xl font-bold text-slate-900">
            Bạn chưa đăng nhập
          </h1>
          <p className="mt-2 text-sm leading-6 text-slate-500">
            Đăng nhập để xem hồ sơ và quản lý địa chỉ giao hàng của bạn.
          </p>
          <Link
            href="/login?next=%2Faccount"
            className={buttonClass("dark", "lg", "mt-6")}
          >
            Đăng nhập ngay
          </Link>
        </Card>
      </div>
    );
  }

  return (
    <div className="shop-container py-10">
      <PageHeader
        eyebrow="Tài khoản"
        title="Hồ sơ của tôi"
        description="Thông tin tài khoản, vai trò JWT và danh sách địa chỉ được lưu tại User Service."
        actions={
          <>
            <Link href="/account/orders" className={buttonClass("secondary", "md")}>
              <Icon name="box" size={16} />
              Đơn mua
            </Link>
            {isAdmin && (
              <Link href="/admin" className={buttonClass("secondary", "md")}>
                <Icon name="shield" size={16} />
                Trang quản trị
              </Link>
            )}
            {!hasRole("SELLER") && (
              <Link href="/become-seller" className={buttonClass("primary", "md")}>
                <Icon name="store" size={16} /> Mở cửa hàng
              </Link>
            )}

            <Button variant="secondary" onClick={logout}>
              <Icon name="logout" size={16} />
              Đăng xuất
            </Button>
          </>
        }
      />

      {user.error && (
        <Alert tone="danger" className="mt-6">
          {user.error.message}
        </Alert>
      )}

      <div className="mt-6 grid gap-5 lg:grid-cols-[0.9fr_1.1fr]">
        <Card className="overflow-hidden">
          <div className="gradient-mesh h-28" />
          <div className="px-6 pb-6">
            <div className="-mt-10 flex items-end justify-between">
              <Avatar
                name={user.data?.displayName || session.email}
                src={user.data?.avatarUrl}
                size={76}
                className="ring-4 ring-white"
              />
              {user.data?.accountStatus && (
                <StatusBadge status={user.data.accountStatus} />
              )}
            </div>
            <h2 className="mt-3 text-xl font-bold text-slate-900">
              {user.data?.displayName || session.email}
            </h2>
            <p className="text-sm text-slate-500">{session.email}</p>
            <div className="mt-3 flex flex-wrap gap-1.5">
              {(session.roles || []).map((role) => (
                <Badge key={role} tone={role === "ADMIN" ? "violet" : "slate"}>
                  {role}
                </Badge>
              ))}
            </div>
            <div className="mt-5 space-y-3 border-t border-slate-100 pt-4 text-sm">
              <div className="flex justify-between gap-4">
                <span className="text-slate-500">User ID</span>
                <span className="truncate font-mono text-xs text-slate-700">
                  {session.userId}
                </span>
              </div>
              <div className="flex justify-between gap-4">
                <span className="text-slate-500">Điện thoại</span>
                <span className="font-medium text-slate-800">
                  {valueOrDash(user.data?.phoneE164)}
                </span>
              </div>
              <div className="flex justify-between gap-4">
                <span className="text-slate-500">Tạo lúc</span>
                <span className="font-medium text-slate-800">
                  {formatDateTime(user.data?.createdAt)}
                </span>
              </div>
            </div>
            <div className="mt-5 grid grid-cols-2 gap-2">
              <Button variant="secondary" size="sm" onClick={() => setProfileOpen(true)}>
                <Icon name="edit" size={15} />
                Sửa hồ sơ
              </Button>
              <Button variant="secondary" size="sm" onClick={() => setAccountOpen(true)}>
                <Icon name="settings" size={15} />
                Sửa tài khoản
              </Button>
              <Button variant="secondary" size="sm" onClick={() => setPasswordOpen(true)}>
                <Icon name="shield" size={15} /> Đổi mật khẩu
              </Button>
            </div>
          </div>
        </Card>

        <Card className="p-6">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h2 className="text-lg font-bold text-slate-900">Địa chỉ</h2>
              <p className="mt-0.5 text-sm text-slate-500">
                Quản lý địa chỉ giao hàng và thanh toán.
              </p>
            </div>
            <Button
              size="sm"
              onClick={() => {
                setEditingAddress(null);
                setAddressOpen(true);
              }}
            >
              <Icon name="plus" size={15} />
              Thêm địa chỉ
            </Button>
          </div>

          <div className="mt-5 space-y-3">
            {addresses.loading ? (
              <LoadingPanel rows={2} />
            ) : addresses.data?.length ? (
              addresses.data.map((address) => (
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
                    </div>
                    <div className="flex gap-1">
                      <button
                        type="button"
                        className="btn btn-ghost btn-sm px-2"
                        onClick={() => {
                          setEditingAddress(address);
                          setAddressOpen(true);
                        }}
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
                description="Thêm địa chỉ để sẵn sàng cho bước đặt hàng khi Order Service được triển khai."
              />
            )}
          </div>
        </Card>
      </div>

      {invitations.data?.length > 0 && (
        <Card className="mt-6 p-5">
          <h2 className="text-lg font-bold text-slate-900">Lời mời tham gia cửa hàng</h2>
          <p className="mt-1 text-sm text-slate-500">Chấp nhận lời mời để trở thành thành viên của cửa hàng tương ứng.</p>
          <div className="mt-4 space-y-3">
            {invitations.data.map(invitation => (
              <div key={invitation.sellerId} className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 p-4">
                <div><div className="font-semibold text-slate-900">{invitation.displayName}</div>
                  <div className="mt-1 text-xs text-slate-500">{invitation.slug} · Vai trò {invitation.role}</div></div>
                <Button size="sm" onClick={async () => {
                  await api.user.post("/me/seller-invitations/" + invitation.sellerId + "/accept", {});
                  await refreshSession(); await invitations.reload();
                }}>Chấp nhận lời mời</Button>
              </div>
            ))}
          </div>
        </Card>
      )}

      <EntityFormModal
        open={profileOpen}
        onClose={() => setProfileOpen(false)}
        title="Cập nhật hồ sơ"
        description="Thay đổi tên hiển thị và ảnh đại diện."
        fields={[
          { name: "displayName", label: "Tên hiển thị", required: true },
          { name: "avatarUrl", label: "URL ảnh đại diện", placeholder: "https://…" },
        ]}
        initialValues={profileInitial}
        onSubmit={async (values) => {
          await api.user.put("/me/profile", {
            displayName: values.displayName.trim(),
            avatarUrl: values.avatarUrl.trim() || null,
          });
          await user.reload();
        }}
        submitLabel="Lưu hồ sơ"
      />

      <EntityFormModal
        open={accountOpen}
        onClose={() => setAccountOpen(false)}
        title="Cập nhật tài khoản"
        description="Email/điện thoại dùng để đăng nhập và liên hệ."
        fields={[
          { name: "email", label: "Email", type: "email" },
          {
            name: "phoneE164",
            label: "Điện thoại (E.164)",
            placeholder: "+84901234567",
          },
        ]}
        initialValues={accountInitial}
        onSubmit={async (values) => {
          await api.user.put("/me/contact", { email: values.email.trim() || null, phoneE164: values.phoneE164.trim() || null });
          await refreshSession();
          await user.reload();
        }}
        submitLabel="Lưu tài khoản"
      />

      <EntityFormModal
        open={addressOpen}
        onClose={() => {
          setAddressOpen(false);
          setEditingAddress(null);
        }}
        title={editingAddress ? "Sửa địa chỉ" : "Thêm địa chỉ"}
        description="Tìm địa chỉ hoặc ghim vị trí trên bản đồ để tự điền đủ thông tin giao hàng. Kiểm tra lại địa chỉ cụ thể trước khi lưu."
        fields={ADDRESS_FIELDS}
        initialValues={addressInitial}
        onSubmit={async (values) => {
          const payload = addressPayload(values);
          if (editingAddress) {
            await api.user.put("/me/addresses/" + editingAddress.id, payload);
          } else {
            await api.user.post("/me/addresses", payload);
          }
          await addresses.reload();
        }}
        size="lg"
        submitLabel={editingAddress ? "Lưu thay đổi" : "Thêm địa chỉ"}
      >
        {({ values, update }) => (
          <AddressMapFormFields enabled={addressOpen} values={values} update={update} />
        )}
      </EntityFormModal>

      <EntityFormModal
        open={passwordOpen}
        onClose={() => setPasswordOpen(false)}
        title="Đổi mật khẩu"
        description="Xác minh mật khẩu hiện tại trước khi đặt mật khẩu mới."
        fields={[
          { name: "currentPassword", label: "Mật khẩu hiện tại", type: "password", required: true },
          { name: "newPassword", label: "Mật khẩu mới", type: "password", required: true, help: "Từ 10 đến 72 ký tự." },
          { name: "confirmPassword", label: "Xác nhận mật khẩu mới", type: "password", required: true },
        ]}
        onSubmit={async values => {
          if (values.newPassword !== values.confirmPassword) throw new Error("Mật khẩu xác nhận không khớp.");
          await api.user.post("/auth/change-password", { currentPassword: values.currentPassword, newPassword: values.newPassword });
          setPasswordOpen(false);
        }}
        submitLabel="Đổi mật khẩu"
      />

      <ConfirmModal
        open={Boolean(deletingAddress)}
        onClose={() => setDeletingAddress(null)}
        onConfirm={async () => {
          await api.user.delete("/me/addresses/" + deletingAddress.id);
          await addresses.reload();
        }}
        title="Xoá địa chỉ"
        description={`Bạn chắc chắn muốn xoá địa chỉ “${
          deletingAddress?.label || deletingAddress?.recipientName || ""
        }”?`}
        confirmLabel="Xoá địa chỉ"
      />
    </div>
  );
}
