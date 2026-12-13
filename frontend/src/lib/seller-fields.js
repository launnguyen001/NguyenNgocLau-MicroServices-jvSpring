export const SELLER_ADDRESS_FIELDS = [
  {
    name: "addressType",
    label: "Loại địa chỉ",
    type: "select",
    required: true,
    options: [
      { value: "BUSINESS", label: "BUSINESS — Trụ sở" },
      { value: "WAREHOUSE", label: "WAREHOUSE — Kho" },
      { value: "RETURN", label: "RETURN — Nhận trả hàng" },
    ],
    defaultValue: "BUSINESS",
  },
  { name: "contactName", label: "Người liên hệ", required: true },
  {
    name: "contactPhoneE164",
    label: "Điện thoại (E.164)",
    required: true,
    placeholder: "+84901234567",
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
  {
    name: "addressLine1",
    label: "Địa chỉ dòng 1",
    required: true,
    fullWidth: true,
  },
  { name: "addressLine2", label: "Địa chỉ dòng 2", fullWidth: true },
  { name: "latitude", type: "hidden", defaultValue: null },
  { name: "longitude", type: "hidden", defaultValue: null },
  {
    name: "defaultAddress",
    label: "Địa chỉ mặc định",
    type: "checkbox",
  },
];

export const SELLER_PAYOUT_FIELDS = [
  {
    name: "providerCode",
    label: "Mã nhà cung cấp",
    required: true,
    placeholder: "VNPAY, MOMO, BANK…",
    help: "Tối đa 32 ký tự.",
  },
  {
    name: "accountHolderName",
    label: "Tên chủ tài khoản",
    required: true,
    fullWidth: true,
  },
  {
    name: "accountReference",
    label: "Số tài khoản / tham chiếu",
    required: true,
    fullWidth: true,
    help: "Được mã hoá AES-256-GCM; response chỉ trả về 4 ký tự cuối.",
  },
];

export function sellerAddressPayload(values) {
  return {
    addressType: values.addressType,
    contactName: values.contactName?.trim(),
    contactPhoneE164: values.contactPhoneE164?.trim(),
    countryCode: values.countryCode?.trim().toUpperCase(),
    postalCode: values.postalCode?.trim() || null,
    region: values.region?.trim() || null,
    city: values.city?.trim(),
    district: values.district?.trim() || null,
    ward: values.ward?.trim() || null,
    addressLine1: values.addressLine1?.trim(),
    addressLine2: values.addressLine2?.trim() || null,
    latitude: values.latitude == null ? null : Number(values.latitude),
    longitude: values.longitude == null ? null : Number(values.longitude),
    defaultAddress: Boolean(values.defaultAddress),
  };
}

export function sellerPayoutPayload(values) {
  return {
    providerCode: values.providerCode?.trim().toUpperCase(),
    accountHolderName: values.accountHolderName?.trim(),
    accountReference: values.accountReference?.trim(),
  };
}

export const SELLER_ACCOUNT_STATUSES = [
  "PENDING",
  "ACTIVE",
  "SUSPENDED",
  "CLOSED",
];

export const SELLER_VERIFICATION_STATUSES = [
  "DRAFT",
  "PENDING_REVIEW",
  "VERIFIED",
  "REJECTED",
];
