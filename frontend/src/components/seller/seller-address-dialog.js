"use client";

import { useEffect, useId, useState } from "react";
import AddressMapPicker from "@/components/address-map-picker";
import { Alert, Button, Checkbox, Field, Input, Modal, Select } from "@/components/ui";

const EMPTY = {
  addressType: "WAREHOUSE",
  contactName: "",
  contactPhoneE164: "",
  countryCode: "VN",
  postalCode: "",
  region: "",
  city: "",
  district: "",
  ward: "",
  addressLine1: "",
  addressLine2: "",
  defaultAddress: false,
  latitude: null,
  longitude: null,
};

export default function SellerAddressDialog({ open, initialAddress, onClose, onSubmit }) {
  const formId = useId();
  const [form, setForm] = useState(EMPTY);
  const [coordinates, setCoordinates] = useState(null);
  const [saveError, setSaveError] = useState("");
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!open) return;
    const next = { ...EMPTY, ...(initialAddress || {}) };
    setForm(next);
    const lat = Number(next.latitude);
    const lng = Number(next.longitude);
    setCoordinates(Number.isFinite(lat) && Number.isFinite(lng) ? { latitude: lat, longitude: lng } : null);
    setSaveError("");
  }, [open, initialAddress]);

  function update(name, value) {
    setForm((current) => ({ ...current, [name]: value }));
  }

  async function submit(event) {
    event.preventDefault();
    setSaving(true);
    setSaveError("");
    try {
      await onSubmit({
        ...form,
        latitude: coordinates?.latitude ?? form.latitude,
        longitude: coordinates?.longitude ?? form.longitude,
        defaultAddress: Boolean(form.defaultAddress),
      });
      onClose();
    } catch (error) {
      setSaveError(error?.message || "Không lưu được địa chỉ.");
    } finally {
      setSaving(false);
    }
  }

  const textField = (name, label, required = false, className = "") => (
    <Field key={name} label={label} required={required} className={className}>
      <Input required={required} value={form[name] || ""} onChange={(event) => update(name, event.target.value)} />
    </Field>
  );

  return (
    <Modal
      open={open}
      onClose={saving ? undefined : onClose}
      title={initialAddress ? "Sửa địa chỉ seller" : "Thêm địa chỉ kho"}
      description="Tìm địa chỉ hoặc ghim vị trí trên bản đồ để điền tự động các trường; vui lòng kiểm tra và bổ sung phường/xã trước khi lưu."
      size="xl"
      footer={<><Button variant="secondary" onClick={onClose} disabled={saving}>Đóng</Button><Button type="submit" form={formId} loading={saving}>{initialAddress ? "Lưu thay đổi" : "Thêm địa chỉ"}</Button></>}
    >
      <form id={formId} onSubmit={submit} className="space-y-5">
        {saveError && <Alert tone="danger">{saveError}</Alert>}
        <div className="grid gap-3 sm:grid-cols-[200px_1fr]">
          <Field label="Loại địa chỉ" required>
            <Select required value={form.addressType} onChange={(event) => update("addressType", event.target.value)}>
              <option value="WAREHOUSE">WAREHOUSE — Kho</option>
              <option value="BUSINESS">BUSINESS — Trụ sở</option>
              <option value="RETURN">RETURN — Nhận trả hàng</option>
            </Select>
          </Field>
          <div className="flex items-end text-sm text-slate-500">Tra cứu địa chỉ Việt Nam và chọn kết quả phù hợp.</div>
        </div>
        <AddressMapPicker
          enabled={open}
          initialCoordinates={initialAddress}
          onCoordinatesChange={(point) => setCoordinates({ latitude: point.lat, longitude: point.lng })}
          onAddressFound={(fields) => {
            Object.entries(fields).forEach(([name, value]) => update(name, value));
          }}
        />
        <div className="grid gap-3 sm:grid-cols-2">
          {textField("contactName", "Người liên hệ", true)}
          {textField("contactPhoneE164", "Điện thoại E.164", true)}
          {textField("addressLine1", "Địa chỉ dòng 1", true, "sm:col-span-2")}
          {textField("addressLine2", "Địa chỉ dòng 2", false, "sm:col-span-2")}
          {textField("ward", "Phường / xã", true)}
          {textField("district", "Quận / huyện", true)}
          {textField("city", "Thành phố / tỉnh", true)}
          {textField("region", "Tỉnh / bang", true)}
          {textField("postalCode", "Mã bưu chính")}
          <Field label="Mã quốc gia" required>
            <Input required minLength={2} maxLength={2} value={form.countryCode || "VN"} onChange={(event) => update("countryCode", event.target.value.toUpperCase())} />
          </Field>
        </div>
        <Checkbox label="Đặt làm địa chỉ mặc định cho loại này" checked={Boolean(form.defaultAddress)} onChange={(event) => update("defaultAddress", event.target.checked)} />
      </form>
    </Modal>
  );
}
