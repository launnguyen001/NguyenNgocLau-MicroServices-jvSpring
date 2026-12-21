"use client";

import { useState } from "react";
import { Alert, Button } from "@/components/ui";
import ApprovalModal from "@/components/admin/approval-modal";
import { api } from "@/lib/api";

export default function ModerationRowActions({ resource, item, onUpdated }) {
  const [decision, setDecision] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const status = item.status;
  const reviewable = ["PENDING", "PENDING_REVIEW", "REJECTED", "SUSPENDED"].includes(status);
  const canReopen = resource === "listings" && status === "PAUSED";
  const canSuspend = resource !== "reviews" && status === "APPROVED";
  const canApprove = reviewable || canReopen;

  async function approve() {
    setBusy(true);
    setError("");
    try {
      await api.product.patch(`/admin/moderation/${resource}/${item.id}`, {
        status: "APPROVED",
        reason: null,
      });
      await onUpdated?.();
    } catch (cause) {
      setError(cause.message || "Không cập nhật được trạng thái.");
    } finally {
      setBusy(false);
    }
  }

  async function submitDecision({ status: nextStatus, reason }) {
    await api.product.patch(`/admin/moderation/${resource}/${item.id}`, {
      status: nextStatus,
      reason,
    });
    await onUpdated?.();
  }

  return (
    <div className="flex flex-wrap items-center justify-end gap-1.5">
      {error && <span className="w-full text-right text-xs text-rose-600">{error}</span>}
      {canApprove && (
        <Button size="sm" disabled={busy} onClick={approve}>
          {busy ? "Đang lưu…" : status === "PAUSED" ? "Mở lại" : status === "SUSPENDED" || status === "REJECTED" ? "Duyệt lại" : "Duyệt"}
        </Button>
      )}
      {reviewable && (
        <Button size="sm" variant="ghost" className="text-rose-700 hover:bg-rose-50" disabled={busy} onClick={() => setDecision("REJECTED")}>
          Từ chối
        </Button>
      )}
      {canSuspend && (
        <Button size="sm" variant="secondary" disabled={busy} onClick={() => setDecision("SUSPENDED")}>
          Tạm ngưng
        </Button>
      )}
      <ApprovalModal
        open={Boolean(decision)}
        onClose={() => setDecision("")}
        subject={item.name || item.title || item.id}
        entityLabel={resource === "listings" ? "listing" : resource === "reviews" ? "đánh giá" : "nội dung catalog"}
        currentStatus={status}
        initialStatus={decision || "REJECTED"}
        options={decision === "SUSPENDED"
          ? [{ value: "SUSPENDED", label: "Tạm ngưng — yêu cầu chỉnh sửa" }]
          : [{ value: "REJECTED", label: "Từ chối — yêu cầu chỉnh sửa" }]}
        onSubmit={submitDecision}
      />
    </div>
  );
}
