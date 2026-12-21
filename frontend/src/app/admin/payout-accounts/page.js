"use client";

import Link from "next/link";
import { useState } from "react";
import Icon from "@/components/icons";
import {
  Alert,
  Badge,
  Button,
  Card,
  EmptyState,
  LoadingPanel,
  PageHeader,
  Select,
  StatusBadge,
} from "@/components/ui";
import { api } from "@/lib/api";
import { useAsync } from "@/lib/hooks";
import { formatDateTime } from "@/lib/format";

const STATUS_OPTIONS = [
  ["PENDING", "Chờ xác nhận"],
  ["VERIFIED", "Đã xác nhận"],
  ["REJECTED", "Đã từ chối"],
];

export default function AdminPayoutAccountsPage() {
  const [status, setStatus] = useState("PENDING");
  const [notes, setNotes] = useState({});
  const [busyId, setBusyId] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const accounts = useAsync(
    () => api.user.get(`/admin/payout-accounts?status=${status}`),
    [status],
  );

  async function review(account, verificationStatus) {
    const note = (notes[account.id] || "").trim();
    if (verificationStatus === "REJECTED" && !note) {
      setError("Cần nhập lý do từ chối để nhà bán biết cách xử lý.");
      return;
    }
    setBusyId(`${account.id}:${verificationStatus}`);
    setError("");
    setNotice("");
    try {
      await api.user.patch(`/admin/payout-accounts/${account.id}/verification`, {
        verificationStatus,
        note: note || null,
      });
      setNotice(verificationStatus === "VERIFIED"
        ? "Đã xác nhận tài khoản nhận tiền."
        : "Đã từ chối và gửi lý do về hồ sơ nhà bán.");
      await accounts.reload();
    } catch (e) {
      setError(e.message || "Không thể cập nhật trạng thái tài khoản.");
    } finally {
      setBusyId("");
    }
  }

  return (
    <div>
      <PageHeader
        eyebrow="Vận hành"
        title="Tài khoản nhận tiền"
        description="Xem thông tin đã che số tài khoản, xác nhận hoặc từ chối yêu cầu của nhà bán."
        actions={<Select value={status} onChange={(event) => setStatus(event.target.value)} aria-label="Lọc trạng thái tài khoản nhận tiền">
          {STATUS_OPTIONS.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </Select>}
      />

      {error && <Alert tone="danger" className="mt-5">{error}</Alert>}
      {notice && <Alert tone="success" className="mt-5">{notice}</Alert>}
      {accounts.error && <Alert tone="danger" className="mt-5">{accounts.error.message}</Alert>}

      <Card className="mt-5 p-5">
        {accounts.loading ? <LoadingPanel label="Đang tải tài khoản nhận tiền…" rows={4} /> : accounts.data?.length ? (
          <div className="space-y-3">
            {accounts.data.map((account) => (
              <div key={account.id} className="rounded-xl border border-slate-200 p-4">
                <div className="flex flex-col justify-between gap-4 lg:flex-row lg:items-start">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <Badge tone="blue">{account.providerCode}</Badge>
                      <StatusBadge status={account.verificationStatus} />
                      <span className="font-mono text-xs text-slate-500">•••• {account.accountReferenceLast4}</span>
                    </div>
                    <div className="mt-2 font-semibold text-slate-900">{account.accountHolderName}</div>
                    <div className="mt-1 text-xs text-slate-500">
                      Nhà bán: <Link className="font-medium text-brand-700 hover:underline" href={`/admin/sellers/${account.sellerId}`}>{account.sellerId}</Link>
                      {account.createdAt ? ` · Gửi ${formatDateTime(account.createdAt)}` : ""}
                    </div>
                    {account.verificationNote && <p className="mt-2 text-sm text-rose-700">Lý do từ chối: {account.verificationNote}</p>}
                    {account.reviewedAt && <p className="mt-1 text-xs text-slate-500">Xử lý lúc {formatDateTime(account.reviewedAt)}</p>}
                  </div>
                  {account.verificationStatus === "PENDING" && (
                    <div className="flex w-full flex-col gap-2 lg:max-w-lg">
                      <input
                        value={notes[account.id] || ""}
                        onChange={(event) => setNotes((current) => ({ ...current, [account.id]: event.target.value }))}
                        className="input h-9 text-sm"
                        maxLength={1000}
                        placeholder="Lý do từ chối (bắt buộc nếu từ chối)"
                        aria-label={`Lý do xử lý tài khoản ${account.providerCode}`}
                      />
                      <div className="flex justify-end gap-2">
                        <Button variant="danger" size="sm" disabled={Boolean(busyId)} loading={busyId === `${account.id}:REJECTED`} onClick={() => review(account, "REJECTED")}>
                          Từ chối
                        </Button>
                        <Button size="sm" disabled={Boolean(busyId)} loading={busyId === `${account.id}:VERIFIED`} onClick={() => review(account, "VERIFIED")}>
                          <Icon name="check" size={14} /> Xác nhận
                        </Button>
                      </div>
                    </div>
                  )}
                </div>
              </div>
            ))}
          </div>
        ) : (
          <EmptyState icon="wallet" title="Không có tài khoản cần hiển thị" description={status === "PENDING" ? "Các yêu cầu mới của nhà bán sẽ xuất hiện tại đây." : "Không tìm thấy tài khoản ở trạng thái này."} />
        )}
      </Card>
    </div>
  );
}
