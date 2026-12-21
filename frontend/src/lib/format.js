export function formatMoney(value, currency = "VND") {
  const amount = Number(value);
  if (Number.isNaN(amount)) return "—";
  const normalized = (currency || "VND").toUpperCase();
  try {
    return new Intl.NumberFormat("vi-VN", {
      style: "currency",
      currency: normalized,
      maximumFractionDigits: ["VND", "JPY", "KRW"].includes(normalized) ? 0 : 2,
    }).format(amount);
  } catch {
    return `${new Intl.NumberFormat("vi-VN").format(amount)} ${normalized}`;
  }
}

export function formatNumber(value) {
  const amount = Number(value);
  if (Number.isNaN(amount)) return "—";
  return new Intl.NumberFormat("vi-VN").format(amount);
}

export function formatDate(value) {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return new Intl.DateTimeFormat("vi-VN", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
  }).format(date);
}

export function formatDateTime(value) {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return new Intl.DateTimeFormat("vi-VN", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}

export function shortId(value, length = 8) {
  if (!value) return "—";
  const text = String(value);
  return text.length <= length ? text : `${text.slice(0, length)}…`;
}

export function initials(name, fallback = "SP") {
  if (!name) return fallback;
  return name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase())
    .join("");
}

export function slugify(value) {
  return String(value || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/g, "d")
    .replace(/Đ/g, "D")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 180);
}

export function uuid() {
  if (typeof crypto !== "undefined" && crypto.randomUUID) {
    return crypto.randomUUID();
  }
  return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (char) => {
    const random = (Math.random() * 16) | 0;
    const value = char === "x" ? random : (random & 0x3) | 0x8;
    return value.toString(16);
  });
}

export function isUuid(value) {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(
    String(value || "").trim(),
  );
}

export function toDateTimeLocal(value) {
  const date = value ? new Date(value) : new Date();
  if (Number.isNaN(date.getTime())) return "";
  const offset = date.getTimezoneOffset();
  const local = new Date(date.getTime() - offset * 60_000);
  return local.toISOString().slice(0, 16);
}

export function hoursFromNowLocal(hours = 24) {
  return toDateTimeLocal(new Date(Date.now() + hours * 3600_000));
}

const STATUS_META = {
  APPROVED: { label: "Đã duyệt", tone: "green" },
  PENDING_REVIEW: { label: "Chờ duyệt", tone: "amber" },
  DRAFT: { label: "Nháp", tone: "slate" },
  REJECTED: { label: "Từ chối", tone: "red" },
  ACTIVE: { label: "Hoạt động", tone: "green" },
  INACTIVE: { label: "Tạm dừng", tone: "slate" },
  LOCKED: { label: "Đã khóa", tone: "amber" },
  DISABLED: { label: "Vô hiệu hóa", tone: "slate" },
  CLOSED: { label: "Đã đóng", tone: "red" },
  SUSPENDED: { label: "Tạm khóa", tone: "amber" },
  PROCESSING: { label: "Đang xử lý checkout", tone: "blue" },
  CANCELLATION_PENDING: { label: "Đang hoàn tác tồn kho", tone: "amber" },
  PENDING: { label: "Chờ seller xác nhận", tone: "amber" },
  FAILED: { label: "Checkout thất bại", tone: "red" },
  CONFIRMED: { label: "Seller đã xác nhận", tone: "blue" },
  PACKING: { label: "Đang đóng gói", tone: "blue" },
  CANT_DELIVER: { label: "Không thể giao hàng", tone: "red" },
  READY: { label: "Sẵn sàng bàn giao", tone: "blue" },
  PICKUP: { label: "Đã lấy hàng", tone: "violet" },
  PICKED_UP: { label: "Admin đã tiếp nhận hàng", tone: "violet" },
  AWAITING_SELLER: { label: "Chờ seller chuẩn bị hàng", tone: "amber" },
  READY_FOR_HANDOVER: { label: "Sẵn sàng bàn giao cho Admin", tone: "blue" },
  RETURN: { label: "Đã hoàn trả", tone: "amber" },
  CANCELLED: { label: "Đã hủy", tone: "red" },
  IN_TRANSIT: { label: "Đang vận chuyển", tone: "violet" },
  DELIVERED: { label: "Đã giao", tone: "green" },
  COMMITTED: { label: "Đã chốt", tone: "green" },
  RELEASED: { label: "Đã giải phóng", tone: "blue" },
  EXPIRED: { label: "Hết hạn", tone: "red" },
  VERIFIED: { label: "Đã xác minh", tone: "green" },
  UNVERIFIED: { label: "Chưa xác minh", tone: "slate" },
  PAUSED: { label: "Tạm dừng", tone: "amber" },
  ARCHIVED: { label: "Lưu trữ", tone: "slate" },
  IMAGE: { label: "Hình ảnh", tone: "blue" },
  VIDEO: { label: "Video", tone: "violet" },
};

export function statusMeta(status) {
  if (!status) return { label: "—", tone: "slate" };
  const key = String(status).toUpperCase();
  return (
    STATUS_META[key] || {
      label: key
        .toLowerCase()
        .replace(/_/g, " ")
        .replace(/^\w/, (char) => char.toUpperCase()),
      tone: "slate",
    }
  );
}

export function valueOrDash(value) {
  if (value === null || value === undefined || value === "") return "—";
  return value;
}

export function humanizeKey(key) {
  const text = String(key)
    .replace(/([a-z0-9])([A-Z])/g, "$1 $2")
    .replace(/[_-]+/g, " ");
  return text.charAt(0).toUpperCase() + text.slice(1);
}

export function pageNumbers(current, total, max = 5) {
  if (!total) return [];
  const pages = [];
  const half = Math.floor(max / 2);
  let start = Math.max(0, current - half);
  let end = Math.min(total - 1, start + max - 1);
  start = Math.max(0, end - max + 1);
  for (let index = start; index <= end; index += 1) pages.push(index);
  return pages;
}
