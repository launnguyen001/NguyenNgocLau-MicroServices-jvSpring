"use client";

import { useEffect, useMemo, useState } from "react";
import Icon from "@/components/icons";
import { Alert, Badge, Button, Card, EmptyState, LoadingPanel, PageHeader, StatusBadge } from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatDateTime, formatMoney, shortId } from "@/lib/format";

function localDate(daysFromNow, hour) {
  const value = new Date();
  value.setDate(value.getDate() + daysFromNow);
  value.setHours(hour, 0, 0, 0);
  return new Date(value.getTime() - value.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}

export default function AdminFlashSalesPage() {
  const [selectedId, setSelectedId] = useState("");
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const [form, setForm] = useState({
    name: "", registrationStartAt: localDate(0, 9), registrationEndAt: localDate(1, 18),
    saleStartAt: localDate(2, 9), saleEndAt: localDate(2, 12),
  });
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
      const created = await api.product.post("/admin/flash-sale/campaigns", {
        name: form.name.trim(),
        registrationStartAt: new Date(form.registrationStartAt).toISOString(),
        registrationEndAt: new Date(form.registrationEndAt).toISOString(),
        saleStartAt: new Date(form.saleStartAt).toISOString(),
        saleEndAt: new Date(form.saleEndAt).toISOString(),
      });
      setNotice("Đã tạo campaign ở trạng thái DRAFT.");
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
                  <div className="mt-2 text-xs text-slate-500">Sale: {formatDateTime(campaign.saleStartAt)} – {formatDateTime(campaign.saleEndAt)}</div>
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
          <h2 className="text-lg font-bold text-slate-900">Tạo campaign</h2>
          <form className="mt-4 space-y-3" onSubmit={createCampaign}>
            <label className="block"><span className="label">Tên campaign</span><input className="input" required maxLength={200} value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} /></label>
            {["registrationStartAt", "registrationEndAt", "saleStartAt", "saleEndAt"].map((field) => (
              <label key={field} className="block"><span className="label">{{ registrationStartAt: "Mở đăng ký", registrationEndAt: "Đóng đăng ký", saleStartAt: "Bắt đầu sale", saleEndAt: "Kết thúc sale" }[field]}</span><input className="input" type="datetime-local" required value={form[field]} onChange={(event) => setForm({ ...form, [field]: event.target.value })} /></label>
            ))}
            <Button type="submit" disabled={busy === "create"}><Icon name="plus" size={15} />{busy === "create" ? "Đang tạo..." : "Tạo campaign"}</Button>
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
