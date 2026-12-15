"use client";

import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useState } from "react";
import Icon from "@/components/icons";
import AddressMapFormFields from "@/components/address-map-form-fields";
import { AdminDetailSkeleton, NanoReveal } from "@/components/nano-loading";
import {
  Alert,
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
import {
  SELLER_ACCOUNT_STATUSES,
  SELLER_ADDRESS_FIELDS as ADDRESS_FIELDS,
  SELLER_PAYOUT_FIELDS as PAYOUT_FIELDS,
  SELLER_VERIFICATION_STATUSES,
  sellerAddressPayload as addressPayload,
  sellerPayoutPayload as payoutPayload,
} from "@/lib/seller-fields";

export default function AdminSellerDetailPage() {
  const params = useParams();
  const router = useRouter();
  const id = params?.id;
  const [notice, setNotice] = useState("");
  const [sellerOpen, setSellerOpen] = useState(false);
  const [closingOpen, setClosingOpen] = useState(false);
  const [addressForm, setAddressForm] = useState({ open: false, editing: null });
  const [payoutForm, setPayoutForm] = useState({ open: false, editing: null });
  const [deletingAddress, setDeletingAddress] = useState(null);
  const [deletingPayout, setDeletingPayout] = useState(null);

  const data = useAsync(async () => {
    const [seller, addresses, payouts] = await Promise.all([
      api.user.get(`/sellers/${id}`),
      api.user.get(`/sellers/${id}/addresses`).catch(() => []),
      api.user.get(`/sellers/${id}/payout-accounts`).catch(() => []),
    ]);
    return { seller, addresses, payouts };
  }, [id]);

  return (
    <NanoReveal
      loading={data.loading}
      label="Đang tải hồ sơ nhà bán…"
      skeleton={<AdminDetailSkeleton label="Đang tải hồ sơ nhà bán…" />}
    >
      {(() => {
        if (data.loading) return null;
        if (data.error || !data.data?.seller) {
          return (
            <div>
              <Alert tone="danger" title="Không tải được nhà bán">
                {data.error?.message || "Nhà bán không tồn tại."}
              </Alert>
              <Link href="/admin/sellers" className={buttonClass("secondary", "md", "mt-4")}>
                <Icon name="arrowLeft" size={16} />
                Danh sách nhà bán
              </Link>
            </div>
          );
        }

        const { seller, addresses, payouts } = data.data;

        return (
          <div>
      <Link
        href="/admin/sellers"
        className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-slate-500 hover:text-slate-800"
      >
        <Icon name="arrowLeft" size={15} />
        Tất cả nhà bán
      </Link>

      <PageHeader
        eyebrow="Hồ sơ nhà bán"
        title={seller.displayName}
        description={`${seller.slug} · ${seller.id}`}
        actions={
          <>
            <Link
              href={`/sellers/${seller.id}`}
              className={buttonClass("secondary", "md")}
            >
              <Icon name="external" size={16} />
              Xem gian hàng
            </Link>
            <Link href="/admin/listings" className={buttonClass("secondary", "md")}>
              <Icon name="store" size={16} />
              Listing
            </Link>
            <Button variant="secondary" onClick={() => setSellerOpen(true)}>
              <Icon name="edit" size={16} />
              Sửa nhà bán
            </Button>
            <Button
              variant="danger"
              onClick={() => setClosingOpen(true)}
              disabled={seller.accountStatus === "CLOSED"}
            >
              <Icon name="trash" size={16} />
              Đóng nhà bán
            </Button>
          </>
        }
      />

      {notice && (
        <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>
          {notice}
        </Alert>
      )}

      <div className="mt-5 flex flex-wrap items-center gap-2">
        <StatusBadge status={seller.accountStatus} />
        <StatusBadge status={seller.verificationStatus} />
        <span className="text-xs text-slate-500">
          Cập nhật {formatDateTime(seller.updatedAt)}
        </span>
      </div>

      <div className="mt-6 grid gap-5 lg:grid-cols-3">
        <Card className="p-5">
          <SectionHeading icon="shield" title="Thông tin seller" />
          <div className="mt-4 space-y-3 text-sm">
            <div className="flex justify-between gap-4">
              <span className="text-slate-500">Slug</span>
              <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-700">
                {seller.slug}
              </code>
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
            {addresses.length ? (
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

        {payouts.length ? (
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
              description="Thêm tài khoản payout để seller có thể nhận thanh toán."
            />
          </div>
        )}
      </Card>

      <EntityFormModal
        open={sellerOpen}
        onClose={() => setSellerOpen(false)}
        title="Cập nhật nhà bán"
        description="Cập nhật tên hiển thị, thông tin pháp lý và trạng thái nhà bán."
        fields={[
          { name: "displayName", label: "Tên hiển thị", required: true, fullWidth: true },
          { name: "legalName", label: "Tên pháp lý", fullWidth: true },
          {
            name: "accountStatus",
            label: "Trạng thái tài khoản",
            type: "select",
            options: SELLER_ACCOUNT_STATUSES.map((status) => ({
              value: status,
              label: status,
            })),
          },
          {
            name: "verificationStatus",
            label: "Trạng thái xác minh",
            type: "select",
            options: SELLER_VERIFICATION_STATUSES.map((status) => ({
              value: status,
              label: status,
            })),
          },
        ]}
        initialValues={{
          displayName: seller.displayName || "",
          legalName: seller.legalName || "",
          accountStatus: seller.accountStatus || "ACTIVE",
          verificationStatus: seller.verificationStatus || "VERIFIED",
        }}
        size="lg"
        onSubmit={async (values) => {
          await api.user.put(`/sellers/${id}`, {
            displayName: values.displayName.trim(),
            legalName: values.legalName.trim() || null,
            accountStatus: values.accountStatus,
            verificationStatus: values.verificationStatus,
          });
          setNotice("Đã cập nhật nhà bán.");
          await data.reload();
        }}
      />

      <EntityFormModal
        open={addressForm.open}
        onClose={() => setAddressForm({ open: false, editing: null })}
        title={addressForm.editing ? "Sửa địa chỉ seller" : "Thêm địa chỉ seller"}
        fields={ADDRESS_FIELDS}
        initialValues={addressForm.editing || {}}
        size="lg"
        submitLabel={addressForm.editing ? "Lưu thay đổi" : "Thêm địa chỉ"}
        onSubmit={async (values) => {
          const payload = addressPayload(values);
          if (addressForm.editing) {
            await api.user.put(
              `/sellers/${id}/addresses/${addressForm.editing.id}`,
              payload,
            );
            setNotice("Đã cập nhật địa chỉ seller.");
          } else {
            await api.user.post(`/sellers/${id}/addresses`, payload);
            setNotice("Đã thêm địa chỉ seller.");
          }
          await data.reload();
        }}
      >
        {({ values, update }) => (
          <AddressMapFormFields enabled={addressForm.open} values={values} update={update} />
        )}
      </EntityFormModal>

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
              `/sellers/${id}/payout-accounts/${payoutForm.editing.id}`,
              payload,
            );
            setNotice("Đã cập nhật tài khoản nhận tiền (verification → PENDING).");
          } else {
            await api.user.post(`/sellers/${id}/payout-accounts`, payload);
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
            `/sellers/${id}/addresses/${deletingAddress.id}`,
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
            `/sellers/${id}/payout-accounts/${deletingPayout.id}`,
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

      <ConfirmModal
        open={closingOpen}
        onClose={() => setClosingOpen(false)}
        onConfirm={async () => {
          await api.user.delete(`/sellers/${id}`);
          router.push("/admin/sellers");
        }}
        title="Đóng nhà bán"
        description={`Đóng nhà bán “${seller.displayName}”? Đây là soft-close, trạng thái chuyển sang CLOSED.`}
        confirmLabel="Đóng nhà bán"
      />
    </div>
        );
      })()}
    </NanoReveal>
  );
}
