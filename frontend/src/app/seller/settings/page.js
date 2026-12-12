"use client";

import { useState } from "react";
import Icon from "@/components/icons";
import {
  Alert,
  Badge,
  Button,
  Card,
  ConfirmModal,
  EmptyState,
  EntityFormModal,
  LoadingPanel,
  PageHeader,
  SectionHeading,
  StatusBadge,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { useSeller } from "@/lib/seller-context";
import { formatDateTime, valueOrDash } from "@/lib/format";
import {
  SELLER_ADDRESS_FIELDS as ADDRESS_FIELDS,
  SELLER_PAYOUT_FIELDS as PAYOUT_FIELDS,
  sellerAddressPayload as addressPayload,
  sellerPayoutPayload as payoutPayload,
} from "@/lib/seller-fields";

export default function SellerSettingsPage() {
  const { seller, refresh: refreshSeller } = useSeller();
  const sellerId = seller?.id;
  const [notice, setNotice] = useState("");
  const [profileOpen, setProfileOpen] = useState(false);
  const [addressForm, setAddressForm] = useState({ open: false, editing: null });
  const [payoutForm, setPayoutForm] = useState({ open: false, editing: null });
  const [deletingAddress, setDeletingAddress] = useState(null);
  const [deletingPayout, setDeletingPayout] = useState(null);

  const data = useAsync(
    async () => {
      const [addresses, payouts] = await Promise.all([
        api.user.get(`/sellers/${sellerId}/addresses`).catch(() => []),
        api.user.get(`/sellers/${sellerId}/payout-accounts`).catch(() => []),
      ]);
      return { addresses, payouts };
    },
    [sellerId],
    Boolean(sellerId),
  );

  if (!seller) return null;

  const addresses = data.data?.addresses || [];
  const payouts = data.data?.payouts || [];

  const reloadAll = async () => {
    await Promise.all([data.reload(), refreshSeller()]);
  };

  return (
    <div>
      <PageHeader
        eyebrow="Cửa hàng"
        title="Hồ sơ & thanh toán"
        description={`Thông tin công khai, địa chỉ vận hành và tài khoản nhận tiền của ${seller.displayName}.`}
        actions={
          <Button variant="secondary" onClick={() => data.reload()}>
            <Icon name="refresh" size={16} />
            Làm mới
          </Button>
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

      <div className="mt-5 flex flex-wrap items-center gap-2">
        <StatusBadge status={seller.accountStatus} />
        <StatusBadge status={seller.verificationStatus} />
        <Badge tone="slate">{seller.slug}</Badge>
        <span className="text-xs text-slate-500">
          Cập nhật {formatDateTime(seller.updatedAt)}
        </span>
      </div>

      <div className="mt-6 grid gap-5 lg:grid-cols-3">
        <Card className="p-5">
          <SectionHeading
            icon="store"
            title="Thông tin cửa hàng"
            actions={
              <Button
                size="sm"
                variant="secondary"
                onClick={() => setProfileOpen(true)}
              >
                <Icon name="edit" size={14} />
                Sửa
              </Button>
            }
          />
          <div className="mt-4 space-y-3 text-sm">
            <div className="flex justify-between gap-4">
              <span className="text-slate-500">Slug</span>
              <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-700">
                {seller.slug}
              </code>
            </div>
            <div className="flex justify-between gap-4">
              <span className="text-slate-500">Tên hiển thị</span>
              <span className="text-right font-medium text-slate-800">
                {valueOrDash(seller.displayName)}
              </span>
            </div>
            <div className="flex justify-between gap-4">
              <span className="text-slate-500">Tên pháp lý</span>
              <span className="text-right font-medium text-slate-800">
                {valueOrDash(seller.legalName)}
              </span>
            </div>
            <div className="flex justify-between gap-4">
              <span className="text-slate-500">Seller ID</span>
              <span className="truncate font-mono text-xs text-slate-700">
                {seller.id}
              </span>
            </div>
            <div className="flex justify-between gap-4">
              <span className="text-slate-500">Tạo lúc</span>
              <span className="font-medium text-slate-800">
                {formatDateTime(seller.createdAt)}
              </span>
            </div>
          </div>
          <div className="mt-4 rounded-xl bg-amber-50 p-3 text-xs leading-5 text-amber-800">
            Trạng thái tài khoản và xác minh do quản trị viên kiểm soát. Seller
            chỉ cập nhật được tên hiển thị và tên pháp lý.
          </div>
        </Card>

        <Card className="p-5 lg:col-span-2">
          <SectionHeading
            icon="mapPin"
            title="Địa chỉ seller"
            description="BUSINESS, WAREHOUSE hoặc RETURN. Mỗi loại nên có tối đa một địa chỉ mặc định."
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
            {data.loading ? (
              <LoadingPanel label="Đang tải địa chỉ…" rows={2} />
            ) : addresses.length ? (
              addresses.map((address) => (
                <div
                  key={address.id}
                  className="rounded-xl border border-slate-200 p-4"
                >
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div>
                      <div className="flex flex-wrap items-center gap-1.5">
                        <StatusBadge status={address.addressType} />
                        {address.defaultAddress && (
                          <Badge tone="green">Mặc định</Badge>
                        )}
                      </div>
                      <div className="mt-1.5 text-sm font-semibold text-slate-900">
                        {address.contactName} · {address.contactPhoneE164}
                      </div>
                      <div className="text-sm leading-6 text-slate-500">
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
                        onClick={() =>
                          setAddressForm({ open: true, editing: address })
                        }
                        aria-label="Sửa địa chỉ seller"
                      >
                        <Icon name="edit" size={15} />
                      </button>
                      <button
                        type="button"
                        className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                        onClick={() => setDeletingAddress(address)}
                        aria-label="Xoá địa chỉ seller"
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
                title="Chưa có địa chỉ seller"
                description="Thêm địa chỉ kho và nhận trả hàng để phục vụ vận chuyển."
              />
            )}
          </div>
        </Card>
      </div>

      <Card className="mt-6 p-5">
        <SectionHeading
          icon="wallet"
          title="Tài khoản nhận tiền"
          description="accountReference được mã hoá; API chỉ trả về 4 ký tự cuối. Cập nhật sẽ reset verification về PENDING."
          actions={
            <Button
              size="sm"
              onClick={() => setPayoutForm({ open: true, editing: null })}
            >
              <Icon name="plus" size={14} />
              Thêm tài khoản
            </Button>
          }
        />

        {data.loading ? (
          <div className="mt-4">
            <LoadingPanel label="Đang tải tài khoản nhận tiền…" rows={2} />
          </div>
        ) : payouts.length ? (
          <div className="mt-4 grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {payouts.map((payout) => (
              <div
                key={payout.id}
                className="rounded-xl border border-slate-200 p-4"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="flex items-center gap-1.5">
                      <Badge tone="blue">{payout.providerCode}</Badge>
                      <StatusBadge status={payout.verificationStatus} />
                    </div>
                    <div className="mt-2 text-sm font-semibold text-slate-900">
                      {payout.accountHolderName}
                    </div>
                    <div className="font-mono text-xs text-slate-500">
                      •••• {payout.accountReferenceLast4}
                    </div>
                    {payout.defaultAccount && (
                      <div className="mt-1.5">
                        <Badge tone="green">Mặc định</Badge>
                      </div>
                    )}
                  </div>
                  <div className="flex gap-1">
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm px-2"
                      onClick={() =>
                        setPayoutForm({ open: true, editing: payout })
                      }
                      aria-label="Sửa tài khoản nhận tiền"
                    >
                      <Icon name="edit" size={15} />
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                      onClick={() => setDeletingPayout(payout)}
                      aria-label="Xoá tài khoản nhận tiền"
                    >
                      <Icon name="trash" size={15} />
                    </button>
                  </div>
                </div>
              </div>
            ))}
          </div>
        ) : (
          <div className="mt-4">
            <EmptyState
              icon="wallet"
              title="Chưa có tài khoản nhận tiền"
              description="Thêm tài khoản payout để cửa hàng có thể nhận thanh toán."
            />
          </div>
        )}
      </Card>

      <EntityFormModal
        open={profileOpen}
        onClose={() => setProfileOpen(false)}
        title="Cập nhật thông tin cửa hàng"
        description="PUT /sellers/{id} — seller chỉ nên thay đổi tên hiển thị và tên pháp lý."
        fields={[
          {
            name: "displayName",
            label: "Tên hiển thị",
            required: true,
            fullWidth: true,
          },
          { name: "legalName", label: "Tên pháp lý", fullWidth: true },
        ]}
        initialValues={{
          displayName: seller.displayName || "",
          legalName: seller.legalName || "",
        }}
        size="lg"
        onSubmit={async (values) => {
          await api.user.put(`/sellers/${sellerId}`, {
            displayName: values.displayName.trim(),
            legalName: values.legalName.trim() || null,
            accountStatus: seller.accountStatus,
            verificationStatus: seller.verificationStatus,
          });
          setNotice("Đã cập nhật thông tin cửa hàng.");
          await reloadAll();
        }}
      />

      <EntityFormModal
        open={addressForm.open}
        onClose={() => setAddressForm({ open: false, editing: null })}
        title={
          addressForm.editing ? "Sửa địa chỉ seller" : "Thêm địa chỉ seller"
        }
        fields={ADDRESS_FIELDS}
        initialValues={addressForm.editing || {}}
        size="lg"
        submitLabel={addressForm.editing ? "Lưu thay đổi" : "Thêm địa chỉ"}
        onSubmit={async (values) => {
          const payload = addressPayload(values);
          if (addressForm.editing) {
            await api.user.put(
              `/sellers/${sellerId}/addresses/${addressForm.editing.id}`,
              payload,
            );
            setNotice("Đã cập nhật địa chỉ seller.");
          } else {
            await api.user.post(`/sellers/${sellerId}/addresses`, payload);
            setNotice("Đã thêm địa chỉ seller.");
          }
          await data.reload();
        }}
      />

      <EntityFormModal
        open={payoutForm.open}
        onClose={() => setPayoutForm({ open: false, editing: null })}
        title={
          payoutForm.editing
            ? "Thay thế tài khoản nhận tiền"
            : "Thêm tài khoản nhận tiền"
        }
        description={
          payoutForm.editing
            ? `Đang sửa ${payoutForm.editing.providerCode} · •••• ${payoutForm.editing.accountReferenceLast4}. Nhập lại toàn bộ tham chiếu mới; verification sẽ về PENDING.`
            : "Provider code, tên chủ tài khoản và tham chiếu tài khoản."
        }
        fields={PAYOUT_FIELDS}
        initialValues={
          payoutForm.editing
            ? {
                providerCode: payoutForm.editing.providerCode || "",
                accountHolderName: payoutForm.editing.accountHolderName || "",
                accountReference: "",
              }
            : { providerCode: "", accountHolderName: "", accountReference: "" }
        }
        size="lg"
        submitLabel={payoutForm.editing ? "Cập nhật" : "Thêm tài khoản"}
        onSubmit={async (values) => {
          const payload = payoutPayload(values);
          if (payoutForm.editing) {
            await api.user.put(
              `/sellers/${sellerId}/payout-accounts/${payoutForm.editing.id}`,
              payload,
            );
            setNotice(
              "Đã cập nhật tài khoản nhận tiền (verification → PENDING).",
            );
          } else {
            await api.user.post(
              `/sellers/${sellerId}/payout-accounts`,
              payload,
            );
            setNotice("Đã thêm tài khoản nhận tiền.");
          }
          await data.reload();
        }}
      />

      <ConfirmModal
        open={Boolean(deletingAddress)}
        onClose={() => setDeletingAddress(null)}
        onConfirm={async () => {
          await api.user.delete(
            `/sellers/${sellerId}/addresses/${deletingAddress.id}`,
          );
          setNotice("Đã xoá địa chỉ seller.");
          await data.reload();
        }}
        title="Xoá địa chỉ seller"
        description={`Xoá địa chỉ ${deletingAddress?.addressType || ""} của “${
          deletingAddress?.contactName || ""
        }”?`}
        confirmLabel="Xoá địa chỉ"
      />

      <ConfirmModal
        open={Boolean(deletingPayout)}
        onClose={() => setDeletingPayout(null)}
        onConfirm={async () => {
          await api.user.delete(
            `/sellers/${sellerId}/payout-accounts/${deletingPayout.id}`,
          );
          setNotice("Đã xoá tài khoản nhận tiền.");
          await data.reload();
        }}
        title="Xoá tài khoản nhận tiền"
        description={`Xoá tài khoản ${deletingPayout?.providerCode || ""} •••• ${
          deletingPayout?.accountReferenceLast4 || ""
        }?`}
        confirmLabel="Xoá tài khoản"
      />
    </div>
  );
}
