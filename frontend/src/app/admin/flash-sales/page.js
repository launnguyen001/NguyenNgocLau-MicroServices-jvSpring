"use client";

import { useEffect, useMemo, useState } from "react";
import Icon from "@/components/icons";
import { Alert, Badge, Button, Card, EmptyState, LoadingPanel, PageHeader, StatusBadge } from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatDateTime, formatMoney, shortId } from "@/lib/format";

function toLocalInput(date) {
  const offset = date.getTimezoneOffset();
  return new Date(date.getTime() - offset * 60000).toISOString().slice(0, 16);
}

function parseLocal(value) {
  if (!value) return null;
  const [datePart, timePart] = String(value).split("T");
  if (!datePart || !timePart) return null;
  const [y, m, d] = datePart.split("-").map(Number);
  const [hh, mm] = timePart.split(":").map(Number);
  const dt = new Date(y, (m || 1) - 1, d || 1, hh || 0, mm || 0, 0, 0);
  return Number.isNaN(dt.getTime()) ? null : dt;
}

function addHours(value, hours) {
  const dt = parseLocal(value);
  if (!dt) return "";
  dt.setHours(dt.getHours() + Number(hours));
  return toLocalInput(dt);
}

function defaultSaleStart() {
  const value = new Date();
  value.setDate(value.getDate() + 1);
  value.setHours(9, 0, 0, 0);
  return toLocalInput(value);
}

function defaultRegStart() {
  const value = new Date();
  value.setMinutes(0, 0, 0);
  value.setHours(value.getHours() + 1);
  return toLocalInput(value);
}

function formatDuration(hours) {
  const total = Number(hours);
  if (total < 24) return `${total} giờ`;
  const days = Math.floor(total / 24);
  const rem = total % 24;
  return rem ? `${days} ngày ${rem} giờ` : `${days} ngày`;
}

export default function AdminFlashSalesPage() {
  const [selectedId, setSelectedId] = useState("");
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const [durationHours, setDurationHours] = useState(3);
  const [form, setForm] = useState({
    name: "",
    registrationStartAt: defaultRegStart(),
    saleStartAt: defaultSaleStart(),
  });

  const saleEndAt = useMemo(() => addHours(form.saleStartAt, durationHours), [form.saleStartAt, durationHours]);

  const campaigns = useAsync(async () => {
    const page = await api.product.get("/admin/flash-sale/campaigns?page=0&size=100&sort=createdAt,desc");
    return page?.content || [];
  }, []);
  const selected = useMemo(() => campaigns.data?.find((item) => item.id === selectedId) || campaigns.data?.[0] || null,
    [campaigns.data, selectedId]);
  const lines = useAsync(async () => {
    if (!selected?.id) return [];
    return api.product.get(`/flash-sale/campaigns/${selected.id}/lines`);
  }, [selected?.id], Boolean(selected?.id));

  useEffect(() => {
    if (!selectedId && campaigns.data?.length) setSelectedId(campaigns.data[0].id);
  }, [campaigns.data, selectedId]);

  async function createCampaign(event) {
    event.preventDefault();
    setBusy("create"); setError(""); setNotice("");
    try {
      const regStart = parseLocal(form.registrationStartAt);
      const start = parseLocal(form.saleStartAt);
      const end = parseLocal(saleEndAt);
      if (!regStart) throw new Error("Thời gian mở đăng ký không hợp lệ.");
      if (!start || !end) throw new Error("Thời gian sale không hợp lệ.");
      if (!(regStart < start)) throw new Error("Thời gian mở đăng ký phải trước thời gian bắt đầu sale.");
      if (end <= start) throw new Error("Thời gian kết thúc sale phải sau thời gian bắt đầu.");

      // Registration closes when sale starts.
      const regEnd = start;

      const created = await api.product.post("/admin/flash-sale/campaigns", {
        name: form.name.trim(),
        registrationStartAt: regStart.toISOString(),
        registrationEndAt: regEnd.toISOString(),
        saleStartAt: start.toISOString(),
        saleEndAt: end.toISOString(),
      });
      setNotice("Đã tạo campaign (DRAFT). Bạn có thể mở đăng ký khi đến thời gian cho seller đăng ký.");
      setForm((value) => ({ ...value, name: "" }));
      await campaigns.reload();
      setSelectedId(created.id);
    } catch (requestError) { setError(requestError.message || "Không tạo được campaign."); }
    finally { setBusy(""); }
  }

  async function action(campaign, suffix) {
    if (suffix === "close" && !window.confirm("Đóng campaign và thu hồi allocation chưa reserve?")) return;
    setBusy(`${campaign.id}:${suffix}`); setError(""); setNotice("");
    try {
      await api.product.post(`/admin/flash-sale/campaigns/${campaign.id}/${suffix}`, {});
      setNotice(`Đã ${suffix === "open" ? "mở đăng ký" : suffix === "activate" ? "kích hoạt" : "đóng"} campaign.`);
      await campaigns.reload();
      await lines.reload();
    } catch (requestError) { setError(requestError.message || "Thao tác campaign thất bại."); }
    finally { setBusy(""); }
  }

  async function reviewLine(line, decision) {
    setBusy(line.id); setError(""); setNotice("");
    try {
      await api.product.post(`/admin/flash-sale/lines/${line.id}/${decision}`, {});
      setNotice(decision === "approve" ? "Đã duyệt line và earmark tồn kho." : "Đã từ chối line.");
      await lines.reload();
    } catch (requestError) { setError(requestError.message || "Không cập nhật được line."); }
    finally { setBusy(""); }
  }

  const regStartDate = parseLocal(form.registrationStartAt);
  const startDate = parseLocal(form.saleStartAt);
  const endDate = parseLocal(saleEndAt);
  const durationPercent = ((Number(durationHours) - 1) / (72 - 1)) * 100;

  return (
    <div>
      <PageHeader eyebrow="Vận hành" title="Flash Sale" description="Tạo campaign, kiểm duyệt line đăng ký và quản lý việc mở hoặc đóng phân bổ tồn." />
      {notice && <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>{notice}</Alert>}
      {error && <Alert tone="danger" className="mt-5" onClose={() => setError("")}>{error}</Alert>}
      <div className="mt-6 grid gap-5 xl:grid-cols-[minmax(0,1.2fr)_minmax(320px,.8fr)]">
        <Card className="p-5">
          <div className="flex items-center justify-between gap-3">
            <div><h2 className="text-lg font-bold text-slate-900">Campaigns</h2><p className="mt-1 text-sm text-slate-500">Chuyển DRAFT → OPEN → ACTIVE → CLOSED.</p></div>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => campaigns.reload()}><Icon name="refresh" size={14} />Tải lại</button>
          </div>
          {campaigns.loading ? <div className="mt-4"><LoadingPanel label="Đang tải campaign..." rows={3} /></div> : !campaigns.data?.length ? (
            <EmptyState className="mt-5" icon="calendar" title="Chưa có campaign" description="Tạo campaign từ biểu mẫu bên cạnh." />
          ) : (
            <div className="mt-4 space-y-2">
              {campaigns.data.map((campaign) => (
                <button key={campaign.id} type="button" onClick={() => setSelectedId(campaign.id)}
                  className={`w-full rounded-xl border p-4 text-left transition ${selected?.id === campaign.id ? "border-brand-400 bg-brand-50" : "border-slate-200 hover:border-slate-300"}`}>
                  <div className="flex flex-wrap items-center justify-between gap-2"><span className="font-semibold text-slate-900">{campaign.name}</span><StatusBadge status={campaign.status} /></div>
                  <div className="mt-2 text-xs text-slate-500">Đăng ký: {formatDateTime(campaign.registrationStartAt)} – {formatDateTime(campaign.registrationEndAt)}</div>
                  <div className="mt-1 text-xs text-slate-500">Sale: {formatDateTime(campaign.saleStartAt)} – {formatDateTime(campaign.saleEndAt)}</div>
                </button>
              ))}
            </div>
          )}
          {selected && <div className="mt-4 flex flex-wrap gap-2 border-t border-slate-100 pt-4">
            {selected.status === "DRAFT" && <Button size="sm" disabled={Boolean(busy)} onClick={() => action(selected, "open")}>Mở đăng ký</Button>}
            {selected.status === "OPEN" && <Button size="sm" disabled={Boolean(busy)} onClick={() => action(selected, "activate")}>Kích hoạt</Button>}
            {["OPEN", "ACTIVE"].includes(selected.status) && <button className="btn btn-secondary btn-sm" disabled={Boolean(busy)} onClick={() => action(selected, "close")}>Đóng campaign</button>}
          </div>}
        </Card>

        <Card className="p-5">
          <div className="flex items-start justify-between gap-3">
            <div>
              <h2 className="text-lg font-bold text-slate-900">Tạo campaign mới</h2>
              <p className="mt-1 text-sm text-slate-500">Đặt tên, thời gian mở đăng ký cho seller, thời gian bắt đầu sale và kéo để chọn thời lượng.</p>
            </div>
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
              <Icon name="calendar" size={20} />
            </span>
          </div>

          <form className="mt-5 space-y-5" onSubmit={createCampaign}>
            <label className="block">
              <span className="label">Tên campaign</span>
              <input
                className="input"
                required
                maxLength={200}
                value={form.name}
                onChange={(event) => setForm({ ...form, name: event.target.value })}
                placeholder="VD: Flash Sale cuối tuần"
              />
            </label>

            <div className="grid gap-4 sm:grid-cols-2">
              <label className="block">
                <span className="label">Mở đăng ký cho seller</span>
                <input
                  className="input"
                  type="datetime-local"
                  required
                  value={form.registrationStartAt}
                  onChange={(event) => setForm({ ...form, registrationStartAt: event.target.value })}
                />
                <p className="mt-1.5 text-xs text-slate-500">Thời điểm seller bắt đầu được gửi line.</p>
              </label>

              <label className="block">
                <span className="label">Bắt đầu sale</span>
                <input
                  className="input"
                  type="datetime-local"
                  required
                  value={form.saleStartAt}
                  onChange={(event) => setForm({ ...form, saleStartAt: event.target.value })}
                />
                <p className="mt-1.5 text-xs text-slate-500">Cũng là lúc đóng đăng ký seller.</p>
              </label>
            </div>

            <div className="rounded-2xl border border-slate-200 bg-slate-50/80 p-4">
              <div className="flex items-center justify-between gap-3">
                <div>
                  <span className="label mb-0">Thời lượng sale</span>
                  <p className="mt-0.5 text-xs text-slate-500">Kéo để cộng thêm giờ vào thời gian bắt đầu sale</p>
                </div>
                <div className="rounded-xl bg-white px-3 py-2 text-right shadow-sm ring-1 ring-slate-200">
                  <div className="text-lg font-extrabold leading-none text-brand-700">{durationHours}h</div>
                  <div className="mt-1 text-[11px] text-slate-500">{formatDuration(durationHours)}</div>
                </div>
              </div>

              <div className="mt-4">
                <input
                  type="range"
                  min={1}
                  max={72}
                  step={1}
                  value={durationHours}
                  onChange={(event) => setDurationHours(Number(event.target.value))}
                  className="w-full cursor-pointer accent-brand-600"
                  style={{
                    background: `linear-gradient(90deg, #0f766e 0%, #14b8a6 ${durationPercent}%, #dbe3ea ${durationPercent}%, #dbe3ea 100%)`,
                    height: "8px",
                    borderRadius: "9999px",
                    WebkitAppearance: "none",
                    appearance: "none",
                  }}
                  aria-label="Thời lượng sale (giờ)"
                />
                <div className="mt-2 flex justify-between text-[11px] font-medium text-slate-400">
                  <span>1 giờ</span>
                  <span>24 giờ</span>
                  <span>48 giờ</span>
                  <span>72 giờ</span>
                </div>
              </div>

              <div className="mt-4 grid gap-3 sm:grid-cols-3">
                <div className="rounded-xl bg-white p-3 ring-1 ring-slate-200">
                  <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">Mở đăng ký</div>
                  <div className="mt-1 text-sm font-semibold text-slate-900">{regStartDate ? formatDateTime(regStartDate.toISOString()) : "—"}</div>
                </div>
                <div className="rounded-xl bg-white p-3 ring-1 ring-slate-200">
                  <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">Bắt đầu sale</div>
                  <div className="mt-1 text-sm font-semibold text-slate-900">{startDate ? formatDateTime(startDate.toISOString()) : "—"}</div>
                </div>
                <div className="rounded-xl bg-brand-50 p-3 ring-1 ring-brand-200">
                  <div className="text-[11px] font-semibold uppercase tracking-wide text-brand-700">Kết thúc sale</div>
                  <div className="mt-1 text-sm font-semibold text-brand-900">{endDate ? formatDateTime(endDate.toISOString()) : "—"}</div>
                </div>
              </div>
            </div>

            <div className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2.5 text-xs leading-5 text-amber-800">
              <span className="font-semibold">Lưu ý:</span> đăng ký seller tự đóng khi sale bắt đầu. Sau khi tạo (DRAFT), cần bấm <span className="font-semibold">Mở đăng ký</span> để campaign chuyển OPEN.
            </div>

            <Button type="submit" disabled={busy === "create" || !form.name.trim() || !form.registrationStartAt || !form.saleStartAt} className="w-full justify-center">
              <Icon name="plus" size={15} />
              {busy === "create" ? "Đang tạo campaign..." : "Tạo campaign"}
            </Button>
          </form>
        </Card>
      </div>

      {selected && <Card className="mt-5 overflow-hidden">
        <div className="border-b border-slate-100 p-5"><h2 className="text-lg font-bold text-slate-900">Line đăng ký</h2><p className="mt-1 text-sm text-slate-500">Duyệt line sẽ earmark số lượng từ on-hand sang allocated (pool Flash Sale). Đóng campaign sẽ trả phần allocated chưa reserve về on-hand.</p></div>
        {lines.loading ? <div className="p-5"><LoadingPanel label="Đang tải line..." rows={3} /></div> : !lines.data?.length ? <div className="p-5"><EmptyState icon="box" title="Chưa có line đăng ký" description="Seller có thể đăng ký sau khi campaign mở." /></div> : (
          <div className="divide-y divide-slate-100">
            {lines.data.map((line) => <div key={line.id} className="flex flex-wrap items-center justify-between gap-4 p-4">
              <div className="min-w-[240px] flex-1"><div className="flex items-center gap-2"><span className="font-semibold text-slate-900">SKU {shortId(line.skuId)}</span><StatusBadge status={line.status} /></div><div className="mt-1 text-xs text-slate-500">Seller {shortId(line.sellerId)} · Đăng ký {line.registeredQuantity} · Đã earmark (allocated) {line.allocatedQuantity}</div><div className="mt-1 text-sm font-bold text-brand-700">{formatMoney(line.salePrice, line.currency)}</div></div>
              {line.status === "PENDING" && <div className="flex gap-2"><Button size="sm" disabled={Boolean(busy)} onClick={() => reviewLine(line, "approve")}>Duyệt</Button><button className="btn btn-secondary btn-sm" disabled={Boolean(busy)} onClick={() => reviewLine(line, "reject")}>Từ chối</button></div>}
            </div>)}
          </div>
        )}
      </Card>}
    </div>
  );
}
