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
  const [campaignId, setCampaignId] = useState("");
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
    return {
      campaigns: (campaignPage?.content || []).filter((campaign) => campaign.status === "OPEN" &&
        new Date(campaign.registrationStartAt).getTime() <= now && new Date(campaign.registrationEndAt).getTime() >= now),
      skus: skuGroups.flat(),
      lines: Array.isArray(sellerLines) ? sellerLines : [],
    };
  }, [sellerId], Boolean(sellerId));

  const selectedSku = useMemo(() => data.data?.skus.find((sku) => sku.id === skuId), [data.data, skuId]);

  async function register(event) {
    event.preventDefault();
    if (!canRegister) { setError("Vai trò hiện tại không có quyền đăng ký Flash Sale."); return; }
    setBusy(true); setNotice(""); setError("");
    try {
      await api.product.post(`/seller/flash-sale/campaigns/${campaignId}/lines`, {
        skuId,
        registeredQuantity: Number(quantity),
        salePrice: Number(salePrice),
        currency: selectedSku?.currency || "VND",
      });
      setNotice("Đã gửi line Flash Sale để admin duyệt.");
      setSalePrice(""); setQuantity("1");
      await data.reload();
    } catch (requestError) { setError(requestError.message || "Không đăng ký được line."); }
    finally { setBusy(false); }
  }

  return (
    <div>
      <PageHeader eyebrow="Kinh doanh" title="Đăng ký Flash Sale" description="Chọn campaign đang mở và SKU thuộc cửa hàng hiện tại. Tồn chỉ được earmark sau khi Admin duyệt line." />
      {notice && <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>{notice}</Alert>}
      {error && <Alert tone="danger" className="mt-5" onClose={() => setError("")}>{error}</Alert>}
      {data.error && <Alert tone="danger" className="mt-5">{data.error.message}</Alert>}
      {!sellerId ? <Card className="mt-6 p-5"><EmptyState icon="store" title="Chọn cửa hàng" description="Chọn cửa hàng ở thanh bên để xem SKU và line Flash Sale." /></Card> : data.loading ? (
        <div className="mt-6"><LoadingPanel label="Đang tải campaign và SKU..." rows={4} /></div>
      ) : (
        <div className="mt-6 grid gap-5 xl:grid-cols-[minmax(0,1fr)_minmax(320px,.8fr)]">
          <Card className="p-5">
            <h2 className="text-lg font-bold text-slate-900">Line của cửa hàng</h2>
            {!data.data?.lines.length ? <EmptyState className="mt-4" icon="calendar" title="Chưa đăng ký line" description="Line sau khi gửi sẽ hiện trạng thái duyệt tại đây." /> : (
              <div className="mt-4 space-y-2">{data.data.lines.map((line) => <div key={line.id} className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 p-4">
                <div><div className="font-semibold text-slate-900">SKU {shortId(line.skuId)}</div><div className="mt-1 text-xs text-slate-500">Campaign {shortId(line.flashSaleId)} · đăng ký {line.registeredQuantity} · allocation {line.allocatedQuantity}</div><div className="mt-1 text-sm font-bold text-brand-700">{formatMoney(line.salePrice, line.currency)}</div></div>
                <StatusBadge status={line.status} />
              </div>)}</div>
            )}
          </Card>
          <Card className="p-5">
            <h2 className="text-lg font-bold text-slate-900">Đăng ký line mới</h2>
            {!canRegister && <Alert tone="info" className="mt-3">Chỉ OWNER/MANAGER có quyền quản lý Flash Sale cho cửa hàng.</Alert>}
            {!data.data?.campaigns.length && <Alert tone="info" className="mt-3">Hiện không có campaign trong thời gian nhận đăng ký.</Alert>}
            <form className="mt-4 space-y-3" onSubmit={register}>
              <label className="block"><span className="label">Campaign</span><select className="input" required value={campaignId} onChange={(event) => setCampaignId(event.target.value)}><option value="">Chọn campaign</option>{data.data?.campaigns.map((item) => <option key={item.id} value={item.id}>{item.name} · sale {formatDateTime(item.saleStartAt)}</option>)}</select></label>
              <label className="block"><span className="label">SKU</span><select className="input" required value={skuId} onChange={(event) => { const next = data.data?.skus.find((sku) => sku.id === event.target.value); setSkuId(event.target.value); setSalePrice(next?.price ? String(next.price) : ""); }}><option value="">Chọn SKU của cửa hàng</option>{data.data?.skus.map((sku) => <option key={sku.id} value={sku.id}>{sku.listingTitle} · {sku.sellerSku} · {formatMoney(sku.price, sku.currency)}</option>)}</select></label>
              {selectedSku && <p className="text-xs text-slate-500">Giá niêm yết: {formatMoney(selectedSku.price, selectedSku.currency)}.</p>}
              <label className="block"><span className="label">Số lượng đăng ký</span><input className="input" type="number" min="1" step="1" required value={quantity} onChange={(event) => setQuantity(event.target.value)} /></label>
              <label className="block"><span className="label">Giá Flash Sale</span><input className="input" type="number" min="0.0001" step="0.0001" required value={salePrice} onChange={(event) => setSalePrice(event.target.value)} /></label>
              <Button type="submit" disabled={busy || !canRegister || !data.data?.campaigns.length || !data.data?.skus.length}><Icon name="plus" size={15} />{busy ? "Đang gửi..." : "Gửi duyệt"}</Button>
            </form>
          </Card>
        </div>
      )}
    </div>
  );
}
