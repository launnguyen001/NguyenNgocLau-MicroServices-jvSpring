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
import SellerAddressDialog from "@/components/seller/seller-address-dialog";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { useSeller } from "@/lib/seller-context";
import { useAuth } from "@/lib/auth-context";
import { formatDateTime, valueOrDash } from "@/lib/format";
import {
  SELLER_PAYOUT_FIELDS as PAYOUT_FIELDS,
  sellerAddressPayload as addressPayload,
  sellerPayoutPayload as payoutPayload,
} from "@/lib/seller-fields";

function MembershipManagement({ sellerId, role, currentUserId, refreshSession }) {
  const [identifier, setIdentifier] = useState("");
  const [inviteRole, setInviteRole] = useState("STAFF");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [removeTarget, setRemoveTarget] = useState(null);
  const [transferTarget, setTransferTarget] = useState(null);
  const members = useAsync(
    () => api.user.get("/sellers/" + sellerId + "/members"),
    [sellerId],
    Boolean(sellerId && (role === "OWNER" || role === "MANAGER")),
  );
  const isOwner = role === "OWNER";
  const isManager = role === "MANAGER";

  async function invite(event) {
    event.preventDefault(); setBusy(true); setError(""); setNotice("");
    try {
      await api.user.post("/sellers/" + sellerId + "/members", { email: identifier.includes("@") ? identifier.trim() : null,
        phoneE164: identifier.includes("@") ? null : identifier.trim(), role: inviteRole });
      setIdentifier(""); setNotice("Đã gửi lời mời. Người được mời cần đăng nhập và chấp nhận.");
      await members.reload();
    } catch (e) { setError(e.message || "Không thể gửi lời mời."); }
    finally { setBusy(false); }
  }
  async function updateRole(userId, nextRole) {
    setBusy(true); setError("");
    try {
      await api.user.patch("/sellers/" + sellerId + "/members/" + userId + "/role", { role: nextRole });
      setNotice("Đã cập nhật vai trò."); await members.reload();
    } catch (e) { setError(e.message || "Không thể cập nhật vai trò."); }
    finally { setBusy(false); }
  }
  async function updateStatus(member) {
    setBusy(true); setError("");
    try {
      const status = member.status === "ACTIVE" ? "SUSPENDED" : "ACTIVE";
      await api.user.patch("/sellers/" + sellerId + "/members/" + member.userId + "/status", { status });
      setNotice(status === "ACTIVE" ? "Đã kích hoạt thành viên." : "Đã tạm ngưng thành viên.");
      await members.reload();
    } catch (e) { setError(e.message || "Không thể cập nhật trạng thái."); }
    finally { setBusy(false); }
  }
  async function removeMember() {
    if (!removeTarget) return;
    setBusy(true); setError("");
    try {
      await api.user.delete("/sellers/" + sellerId + "/members/" + removeTarget.userId);
      setNotice("Đã thu hồi membership."); setRemoveTarget(null); await members.reload();
    } catch (e) { setError(e.message || "Không thể thu hồi membership."); }
    finally { setBusy(false); }
  }
  async function transferOwnership() {
    if (!transferTarget) return;
    setBusy(true); setError("");
    try {
      await api.user.post("/sellers/" + sellerId + "/members/" + transferTarget.userId + "/transfer-ownership", {});
      await refreshSession();
      setNotice("Đã chuyển quyền OWNER. Quyền truy cập đã được làm mới.");
      setTransferTarget(null); await members.reload();
    } catch (e) { setError(e.message || "Không thể chuyển quyền sở hữu."); }
    finally { setBusy(false); }
  }

  if (!isOwner && !isManager) return null;
  return (
    <Card className="mt-6 p-5">
      <SectionHeading icon="users" title="Thành viên & phân quyền"
        description="Membership thuộc từng cửa hàng; một tài khoản có thể giữ vai trò khác nhau ở nhiều shop." />
      {error && <Alert tone="danger" className="mt-4">{error}</Alert>}
      {notice && <Alert tone="success" className="mt-4" onClose={() => setNotice("")}>{notice}</Alert>}
      <form onSubmit={invite} className="mt-4 grid gap-3 rounded-xl bg-slate-50 p-4 md:grid-cols-[1fr_180px_auto]">
        <label className="block">
          <span className="mb-1 block text-xs font-semibold text-slate-600">Email hoặc số điện thoại E.164</span>
          <input type="text" required value={identifier} onChange={e => setIdentifier(e.target.value)}
            placeholder="nhanvien@example.com hoặc +84901234567" className="input w-full" />
        </label>
        <label className="block">
          <span className="mb-1 block text-xs font-semibold text-slate-600">Vai trò được mời</span>
          <select value={inviteRole} onChange={e => setInviteRole(e.target.value)} className="input w-full">
            <option value="STAFF">STAFF</option>
            {isOwner && <option value="MANAGER">MANAGER</option>}
          </select>
        </label>
        <div className="flex items-end"><Button type="submit" disabled={busy}>Gửi lời mời</Button></div>
      </form>
      {members.loading ? <div className="mt-4"><LoadingPanel rows={3} /></div> :
        members.error ? <Alert tone="danger" className="mt-4">{members.error.message}</Alert> :
        members.data?.length ? (
          <div className="mt-4 overflow-x-auto">
            <table className="data-table">
              <thead><tr><th>Thành viên</th><th>Vai trò</th><th>Trạng thái</th><th className="text-right">Quản lý</th></tr></thead>
              <tbody>
                {members.data.map(member => {
                  const self = member.userId === currentUserId;
                  const canManage = isOwner ? member.role !== "OWNER" : member.role === "STAFF";
                  return <tr key={member.userId}>
                    <td><div className="font-semibold text-slate-900">{member.displayName || member.email}</div>
                      <div className="text-xs text-slate-500">{member.email}</div></td>
                    <td>{isOwner && canManage ? <select disabled={busy} value={member.role}
                      onChange={e => updateRole(member.userId, e.target.value)} className="input text-xs">
                      <option value="MANAGER">MANAGER</option><option value="STAFF">STAFF</option>
                    </select> : <Badge tone={member.role === "OWNER" ? "violet" : "slate"}>{member.role}</Badge>}</td>
                    <td><StatusBadge status={member.status} /></td>
                    <td><div className="flex justify-end gap-1">
                      {isOwner && member.status === "ACTIVE" && !self && member.role !== "OWNER" &&
                        <Button size="sm" variant="secondary" disabled={busy} onClick={() => setTransferTarget(member)}>Chuyển OWNER</Button>}
                      {canManage && ["ACTIVE", "SUSPENDED"].includes(member.status) &&
                        <Button size="sm" variant="secondary" disabled={busy} onClick={() => updateStatus(member)}>
                          {member.status === "ACTIVE" ? "Tạm ngưng" : "Kích hoạt"}
                        </Button>}
                      {canManage && !self && member.role !== "OWNER" &&
                        <Button size="sm" variant="ghost" disabled={busy} onClick={() => setRemoveTarget(member)}>Thu hồi</Button>}
                    </div></td>
                  </tr>;
                })}
              </tbody>
            </table>
          </div>
        ) : <EmptyState icon="users" title="Chưa có thành viên" description="Mời nhân viên hoặc quản lý tham gia cửa hàng." />}
      <ConfirmModal open={Boolean(removeTarget)} onClose={() => setRemoveTarget(null)}
        onConfirm={removeMember} title="Thu hồi membership"
        description={"Thu hồi quyền truy cập cửa hàng của " + (removeTarget?.email || "") + "?"}
        confirmLabel="Thu hồi" />
      <ConfirmModal open={Boolean(transferTarget)} onClose={() => setTransferTarget(null)}
        onConfirm={transferOwnership} title="Chuyển quyền sở hữu"
        description={"Chuyển OWNER cho " + (transferTarget?.email || "") + ". Tài khoản hiện tại sẽ thành MANAGER."}
        confirmLabel="Chuyển OWNER" />
    </Card>
  );
}

export default function SellerSettingsPage() {
  const { seller, role, refresh: refreshSeller } = useSeller();
  const { session, refreshSession } = useAuth();
  const sellerId = seller?.id;
  const [notice, setNotice] = useState("");
  const [profileOpen, setProfileOpen] = useState(false);
  const [addressForm, setAddressForm] = useState({ open: false, editing: null });
  const [payoutForm, setPayoutForm] = useState({ open: false, editing: null });
  const [deletingAddress, setDeletingAddress] = useState(null);
  const [deletingPayout, setDeletingPayout] = useState(null);

  const addressData = useAsync(
    () => api.user.get(`/sellers/${sellerId}/addresses`),
    [sellerId],
    Boolean(sellerId),
  );
  const payoutData = useAsync(
    () => api.user.get(`/sellers/${sellerId}/payout-accounts`),
    [sellerId],
    Boolean(sellerId),
  );

  if (!seller) return null;
  if (role === "STAFF") return <Alert tone="warning" title="Không đủ quyền">Chỉ OWNER hoặc MANAGER được quản lý hồ sơ cửa hàng, địa chỉ kho và tài khoản nhận tiền.</Alert>;

  const addresses = addressData.data || [];
  const payouts = payoutData.data || [];

  const reloadAll = async () => {
    await Promise.allSettled([addressData.reload(), payoutData.reload(), refreshSeller()]);
  };

  return (
    <div>
      <PageHeader
        eyebrow="Cửa hàng"
        title="Hồ sơ & thanh toán"
        description={`Thông tin công khai, địa chỉ vận hành và tài khoản nhận tiền của ${seller.displayName}.`}
        actions={
          <Button variant="secondary" onClick={reloadAll}>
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
      {(addressData.error || payoutData.error) && (
        <Alert tone="danger" className="mt-5">
          {(addressData.error || payoutData.error).message}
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
            description="BUSINESS, WAREHOUSE hoặc RETURN. Địa chỉ WAREHOUSE/BUSINESS được chọn làm kho xuất hàng cho từng SKU; mỗi loại nên có tối đa một địa chỉ mặc định."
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
            {addressData.error && !addresses.length ? (
              <Alert tone="danger" title="Không tải được địa chỉ seller">
                {addressData.error.message} · Kiểm tra user-service và quyền địa chỉ của thành viên.
              </Alert>
            ) : addressData.loading && !addresses.length ? (
              <LoadingPanel label="Đang tải địa chỉ…" rows={2} />
            ) : addresses.length ? (
              <>
              {addressData.error && <Alert tone="warning">Không làm mới được danh sách từ server: {addressData.error.message}</Alert>}
              {addresses.map((address) => (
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
              ))}
              </>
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
          actions={role === "OWNER" ? (
            <Button size="sm" onClick={() => setPayoutForm({ open: true, editing: null })}>
              <Icon name="plus" size={14} /> Thêm tài khoản
            </Button>
          ) : null}
        />

        {payoutData.error ? (
          <Alert tone="danger" className="mt-4">{payoutData.error.message}</Alert>
        ) : payoutData.loading ? (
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
                    {payout.verificationStatus === "REJECTED" && payout.verificationNote && (
                      <div className="mt-2 text-xs text-rose-700">
                        Lý do từ chối: {payout.verificationNote}
                      </div>
                    )}
                    {payout.defaultAccount && (
                      <div className="mt-1.5">
                        <Badge tone="green">Mặc định</Badge>
                      </div>
                    )}
                  </div>
                  {role === "OWNER" && <div className="flex gap-1">
                    <button type="button" className="btn btn-ghost btn-sm px-2"
                      onClick={() => setPayoutForm({ open: true, editing: payout })}
                      aria-label="Sửa tài khoản nhận tiền"><Icon name="edit" size={15} /></button>
                    <button type="button" className="btn btn-ghost btn-sm px-2 text-rose-600 hover:bg-rose-50"
                      onClick={() => setDeletingPayout(payout)}
                      aria-label="Xoá tài khoản nhận tiền"><Icon name="trash" size={15} /></button>
                  </div>}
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

      <MembershipManagement sellerId={sellerId} role={role} currentUserId={session?.userId} refreshSession={refreshSession} />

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

      <SellerAddressDialog
        open={addressForm.open}
        onClose={() => setAddressForm({ open: false, editing: null })}
        initialAddress={addressForm.editing}
        onSubmit={async (values) => {
          const payload = addressPayload(values);
          let saved;
          if (addressForm.editing) {
            saved = await api.user.put(
              `/sellers/${sellerId}/addresses/${addressForm.editing.id}`,
              payload,
            );
            setNotice("Đã cập nhật địa chỉ seller.");
          } else {
            saved = await api.user.post(`/sellers/${sellerId}/addresses`, payload);
            setNotice("Đã thêm địa chỉ seller.");
          }
          addressData.setData((current) => {
            const currentAddresses = current || [];
            return addressForm.editing
              ? currentAddresses.map((item) => item.id === saved.id ? saved : item)
              : [saved, ...currentAddresses];
          });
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
          await payoutData.reload();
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
          addressData.setData((current) => (current || []).filter((item) => item.id !== deletingAddress.id));
          setDeletingAddress(null);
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
          await payoutData.reload();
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
