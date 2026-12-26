"use client";

import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import { Alert, Badge, Button, Card, EmptyState, LoadingPanel, PageHeader, StatusBadge } from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { useSeller } from "@/lib/seller-context";
import { formatDateTime, formatMoney, shortId } from "@/lib/format";

export default function SellerFlashSalesPage() {
  const { seller, role } = useSeller();
  const sellerId = seller?.id;
  const canRegister = ["OWNER", "MANAGER"].includes(role);
  const [selectedCampaignId, setSelectedCampaignId] = useState("");
  const [skuId, setSkuId] = useState("");
  const [quantity, setQuantity] = useState("1");
  const [salePrice, setSalePrice] = useState("");
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");

  const data = useAsync(async () => {
    const [campaignPage, listingsPage, sellerLines] = await Promise.all([
      api.product.get("/flash-sale/campaigns?page=0&size=100&sort=registrationStartAt,asc"),
      api.product.get("/listings?size=200&sort=createdAt,desc"),
      api.product.get(`/seller/flash-sale/lines?sellerId=${encodeURIComponent(sellerId)}`),
    ]);
    const listings = (listingsPage?.content || []).filter((item) => item.sellerId === sellerId && ["APPROVED", "ACTIVE"].includes(item.listingStatus));
    const skuGroups = await Promise.all(listings.map(async (listing) => {
      try {
        const page = await api.product.get(`/listings/${listing.id}/skus?size=100`);
        const skus = Array.isArray(page) ? page : page?.content || [];
        return skus.filter((sku) => sku.skuStatus === "ACTIVE").map((sku) => ({ ...sku, listingTitle: listing.title }));
      } catch { return []; }
    }));
    const now = Date.now();
    const campaigns = (campaignPage?.content || []).filter((campaign) => campaign.status === "OPEN" &&
      new Date(campaign.registrationStartAt).getTime() <= now && new Date(campaign.registrationEndAt).getTime() >= now);
    return {
      campaigns,
      skus: skuGroups.flat(),
      lines: Array.isArray(sellerLines) ? sellerLines : [],
    };
  }, [sellerId], Boolean(sellerId));

  const selectedCampaign = useMemo(
    () => data.data?.campaigns.find((campaign) => campaign.id === selectedCampaignId) || null,
    [data.data, selectedCampaignId],
  );
  const selectedSku = useMemo(() => data.data?.skus.find((sku) => sku.id === skuId), [data.data, skuId]);

  async function register(event) {
    event.preventDefault();
    if (!canRegister) { setError("Vai trò hiện tại không có quyền đăng ký Flash Sale."); return; }
    if (!selectedCampaignId) { setError("Vui lòng chọn một campaign đang mở để đăng ký."); return; }
    setBusy(true); setNotice(""); setError("");
    try {
      await api.product.post(`/seller/flash-sale/campaigns/${selectedCampaignId}/lines`, {
        skuId,
        registeredQuantity: Number(quantity),
        salePrice: Number(salePrice),
        currency: selectedSku?.currency || "VND",
      });
      setNotice("Đã gửi line Flash Sale để admin duyệt.");
      setSalePrice(""); setQuantity("1"); setSkuId("");
      await data.reload();
    } catch (requestError) { setError(requestError.message || "Không đăng ký được line."); }
    finally { setBusy(false); }
  }

  return (
    <div>
      <PageHeader eyebrow="Kinh doanh" title="Đăng ký Flash Sale" description="Chọn campaign đang mở đăng ký, sau đó gửi SKU của cửa hàng để admin duyệt. Tồn chỉ được earmark (allocated) sau khi line được duyệt." />
      {notice && <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>{notice}</Alert>}
      {error && <Alert tone="danger" className="mt-5" onClose={() => setError("")}>{error}</Alert>}
      {data.error && <Alert tone="danger" className="mt-5">{data.error.message}</Alert>}
      {!sellerId ? <Card className="mt-6 p-5"><EmptyState icon="store" title="Chọn cửa hàng" description="Chọn cửa hàng ở thanh bên để xem campaign, SKU và line Flash Sale." /></Card> : data.loading ? (
        <div className="mt-6"><LoadingPanel label="Đang tải campaign và SKU..." rows={4} /></div>
      ) : (
        <div className="mt-6 space-y-5">
          <Card className="p-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <h2 className="text-lg font-bold text-slate-900">Campaign đang mở đăng ký</h2>
                <p className="mt-1 text-sm text-slate-500">Chọn một campaign để đăng ký line. Chỉ campaign đang trong thời gian nhận đăng ký mới hiển thị.</p>
              </div>
              <Badge tone="blue">{data.data?.campaigns.length || 0} campaign</Badge>
            </div>
            {!data.data?.campaigns.length ? (
              <EmptyState className="mt-4" icon="calendar" title="Không có campaign đang mở" description="Khi admin mở campaign và đang trong thời gian đăng ký, campaign sẽ xuất hiện tại đây." />
            ) : (
              <div className="mt-4 grid gap-3 md:grid-cols-2 xl:grid-cols-3">
                {data.data.campaigns.map((campaign) => {
                  const selected = campaign.id === selectedCampaignId;
                  return (
                    <button
                      key={campaign.id}
                      type="button"
                      onClick={() => setSelectedCampaignId(campaign.id)}
                      className={`rounded-xl border p-4 text-left transition ${selected ? "border-brand-500 bg-brand-50 ring-2 ring-brand-200" : "border-slate-200 bg-white hover:border-brand-300 hover:bg-slate-50"}`}
                    >
                      <div className="flex items-start justify-between gap-3">
                        <div className="min-w-0">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="font-semibold text-slate-900">{campaign.name}</span>
                            <StatusBadge status={campaign.status} />
                          </div>
                          <div className="mt-2 space-y-1 text-xs text-slate-500">
                            <div><span className="font-medium text-slate-600">Đăng ký:</span> {formatDateTime(campaign.registrationStartAt)} – {formatDateTime(campaign.registrationEndAt)}</div>
                            <div><span className="font-medium text-slate-600">Sale:</span> {formatDateTime(campaign.saleStartAt)} – {formatDateTime(campaign.saleEndAt)}</div>
                          </div>
                        </div>
                        <span className={`mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full border ${selected ? "border-brand-600 bg-brand-600 text-white" : "border-slate-300 bg-white text-transparent"}`}>
                          <Icon name="check" size={13} />
                        </span>
                      </div>
                      {selected && <div className="mt-3 text-xs font-semibold text-brand-700">Đang chọn để đăng ký</div>}
                    </button>
                  );
                })}
              </div>
            )}
          </Card>

          <div className="grid gap-5 xl:grid-cols-[minmax(0,1fr)_minmax(320px,.85fr)]">
            <Card className="p-5">
              <h2 className="text-lg font-bold text-slate-900">Line của cửa hàng</h2>
              <p className="mt-1 text-sm text-slate-500">Theo dõi trạng thái duyệt và số lượng đã được earmark cho từng line.</p>
              {!data.data?.lines.length ? <EmptyState className="mt-4" icon="calendar" title="Chưa đăng ký line" description="Line sau khi gửi sẽ hiện trạng thái duyệt tại đây." /> : (
                <div className="mt-4 space-y-2">{data.data.lines.map((line) => (
                  <div key={line.id} className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 p-4">
                    <div>
                      <div className="font-semibold text-slate-900">SKU {shortId(line.skuId)}</div>
                      <div className="mt-1 text-xs text-slate-500">Campaign {shortId(line.flashSaleId)} · Đăng ký {line.registeredQuantity} · Đã earmark (allocated) {line.allocatedQuantity}</div>
                      <div className="mt-1 text-sm font-bold text-brand-700">{formatMoney(line.salePrice, line.currency)}</div>
                    </div>
                    <StatusBadge status={line.status} />
                  </div>
                ))}</div>
              )}
            </Card>

            <Card className="p-5">
              <h2 className="text-lg font-bold text-slate-900">Đăng ký line mới</h2>
              <p className="mt-1 text-sm text-slate-500">Gửi SKU vào campaign đã chọn. Admin duyệt sẽ chuyển tồn từ on-hand sang allocated.</p>
              {!canRegister && <Alert tone="info" className="mt-3">Chỉ OWNER/MANAGER có quyền đăng ký Flash Sale cho cửa hàng.</Alert>}
              <div className="mt-4 rounded-xl border border-slate-200 bg-slate-50 p-3">
                <div className="text-xs font-medium uppercase tracking-wide text-slate-500">Campaign đã chọn</div>
                {selectedCampaign ? (
                  <div className="mt-2">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-semibold text-slate-900">{selectedCampaign.name}</span>
                      <StatusBadge status={selectedCampaign.status} />
                    </div>
                    <div className="mt-1 text-xs text-slate-500">Sale: {formatDateTime(selectedCampaign.saleStartAt)} – {formatDateTime(selectedCampaign.saleEndAt)}</div>
                  </div>
                ) : (
                  <div className="mt-2 text-sm text-slate-500">Chưa chọn campaign. Hãy chọn một campaign ở danh sách phía trên.</div>
                )}
              </div>
              <form className="mt-4 space-y-3" onSubmit={register}>
                <label className="block">
                  <span className="label">SKU</span>
                  <select className="input" required value={skuId} onChange={(event) => { const next = data.data?.skus.find((sku) => sku.id === event.target.value); setSkuId(event.target.value); setSalePrice(next?.price ? String(next.price) : ""); }}>
                    <option value="">Chọn SKU của cửa hàng</option>
                    {data.data?.skus.map((sku) => <option key={sku.id} value={sku.id}>{sku.listingTitle} · {sku.sellerSku} · {formatMoney(sku.price, sku.currency)}</option>)}
                  </select>
                </label>
                {selectedSku && <p className="text-xs text-slate-500">Giá niêm yết: {formatMoney(selectedSku.price, selectedSku.currency)}. On-hand khả dụng sẽ được kiểm tra khi admin duyệt.</p>}
                <label className="block"><span className="label">Số lượng đăng ký</span><input className="input" type="number" min="1" step="1" required value={quantity} onChange={(event) => setQuantity(event.target.value)} /></label>
                <label className="block"><span className="label">Giá Flash Sale</span><input className="input" type="number" min="0.0001" step="0.0001" required value={salePrice} onChange={(event) => setSalePrice(event.target.value)} /></label>
                <Button type="submit" disabled={busy || !canRegister || !selectedCampaignId || !data.data?.skus.length}>
                  <Icon name="plus" size={15} />{busy ? "Đang gửi..." : "Gửi đăng ký"}
                </Button>
              </form>
            </Card>
          </div>
        </div>
      )}
    </div>
  );
}
