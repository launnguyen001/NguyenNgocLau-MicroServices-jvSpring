"use client";

import { useEffect, useId, useState } from "react";
import {
  Alert,
  Button,
  Field,
  Modal,
  Select,
  StatusBadge,
  Textarea,
} from "@/components/ui";

const DEFAULT_OPTIONS = [
  {
    value: "APPROVED",
    label: "Duyệt — hiển thị công khai",
  },
  {
    value: "REJECTED",
    label: "Từ chối — yêu cầu chỉnh sửa",
  },
  {
    value: "PENDING_REVIEW",
    label: "Chuyển về chờ duyệt",
  },
];

const ACTION_LABELS = {
  APPROVED: "Duyệt",
  REJECTED: "Từ chối",
  SUSPENDED: "Tạm ngưng",
  PENDING_REVIEW: "Chuyển về chờ duyệt",
};

export function approvalActionLabel(status) {
  return ACTION_LABELS[status] || "Cập nhật trạng thái";
}

export default function ApprovalModal({
  open,
  onClose,
  subject,
  entityLabel = "nội dung",
  currentStatus,
  initialStatus = "APPROVED",
  options = DEFAULT_OPTIONS,
  onSubmit,
  help,
}) {
  const formId = useId();
  const [status, setStatus] = useState(initialStatus);
  const [reason, setReason] = useState("");
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!open) return;
    setStatus(initialStatus);
    setReason("");
    setError("");
  }, [open, initialStatus]);

  const requiresReason = status === "REJECTED" || status === "SUSPENDED";

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (requiresReason && !reason.trim()) {
      setError("Vui lòng nhập phản hồi để người gửi biết cần sửa gì.");
      return;
    }
    setSaving(true);
    setError("");
    try {
      await onSubmit({ status, reason: reason.trim() });
      onClose?.();
    } catch (err) {
      setError(err?.message || "Không cập nhật được trạng thái duyệt.");
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={saving ? undefined : onClose}
      title={`Duyệt ${entityLabel}`}
      description={subject}
      size="md"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={saving}>
            Hủy
          </Button>
          <Button
            type="submit"
            form={formId}
            loading={saving}
            variant={requiresReason ? "danger" : "primary"}
          >
            {approvalActionLabel(status)}
          </Button>
        </>
      }
    >
      <form id={formId} onSubmit={handleSubmit} className="space-y-4">
        {error && <Alert tone="danger">{error}</Alert>}

        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-slate-50 px-4 py-3">
          <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
            Trạng thái hiện tại
          </span>
          <StatusBadge status={currentStatus} />
        </div>

        <Field label="Quyết định duyệt" htmlFor={`${formId}-status`} required>
          <Select
            id={`${formId}-status`}
            value={status}
            onChange={(event) => setStatus(event.target.value)}
          >
            {options.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </Field>

        {requiresReason ? (
          <Field
            label={status === "SUSPENDED" ? "Lý do tạm ngưng" : "Lý do từ chối"}
            htmlFor={`${formId}-reason`}
            required
            help="Nội dung này sẽ được lưu cùng bản ghi để người gửi biết cần chỉnh sửa gì."
          >
            <Textarea
              id={`${formId}-reason`}
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              rows={4}
              maxLength={2000}
              placeholder="Ví dụ: Hình ảnh chưa đúng danh mục, mô tả còn thiếu thông tin…"
            />
          </Field>
        ) : (
          <Alert tone="info">
            {status === "APPROVED"
              ? "Sau khi duyệt, nội dung có thể xuất hiện trên storefront nếu đang hoạt động."
              : "Nội dung sẽ quay lại hàng chờ duyệt và không hiển thị công khai."}
          </Alert>
        )}

        {help && <p className="text-xs leading-5 text-slate-500">{help}</p>}
      </form>
    </Modal>
  );
}
