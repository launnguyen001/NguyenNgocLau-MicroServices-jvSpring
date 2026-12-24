"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Alert, Badge, Button, Card, EmptyState, LoadingPanel, PageHeader } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatDateTime, formatMoney, shortId } from "@/lib/format";

export default function FlashSalesPage() {
  const router = useRouter();
  const { ready, session, hasRole } = useAuth();
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const campaigns = useAsync(async () => {
    const page = await api.product.get("/flash-sale/campaigns?page=0&size=100&sort=saleStartAt,asc");
    const active = (page?.content || []).filter((campaign) => campaign.status === "ACTIVE");
    return Promise.all(active.map(async (campaign) => {
      const lines = await api.product.get(`/flash-sale/campaigns/${campaign.id}/lines`);
      const available = await Promise.all((Array.isArray(lines) ? lines : []).map(async (line) => {
        if (line.status !== "APPROVED" || Number(line.allocatedQuantity) <= 0) return null;
        try {
          const sku = await api.product.get(`/skus/${line.skuId}`);
          const listing = await api.product.get(`/listings/${sku.listingId}`);
          const product = await api.product.get(`/products/${listing.productId}`);
          return { ...line, productName: product?.name || "Sản phẩm Flash Sale", listingTitle: listing?.title || "" };
        } catch {
          return { ...line, productName: "Sản phẩm Flash Sale", listingTitle: "" };
        }
      }));
      return { campaign, lines: available.filter(Boolean) };
    }));
  }, []);

  async function addToCart(line) {
    setNotice("");
    setError("");
    if (!ready || !session || !hasRole("CUSTOMER")) {
      router.push("/login?next=%2Fflash-sales");
      return;
    }
    setBusy(line.id);
    try {
      await api.order.post("/cart/items", {
        skuId: line.skuId,
        quantity: 1,
        flashSaleLineId: line.id,
      });
      setNotice(`Đã thêm “${line.productName}” vào giỏ với giá Flash Sale.`);
    } catch (requestError) {
      setError(requestError.message || "Không thể thêm sản phẩm Flash Sale vào giỏ.");
    } finally {
      setBusy("");
    }
  }

  return (
    <div className="shop-container py-10">
      <PageHeader
        eyebrow="Ưu đãi có phân bổ tồn riêng"
        title="Flash Sale đang diễn ra"
        description="Giá và số lượng được xác nhận lại tại Order Service khi checkout. Mỗi line Flash Sale giữ riêng nguồn hàng và giá snapshot."
        actions={<Link className="btn btn-secondary btn-sm" href="/cart">Mở giỏ hàng</Link>}
      />
      {notice && <Alert tone="success" className="mt-5" onClose={() => setNotice("")}>{notice}</Alert>}
      {error && <Alert tone="danger" className="mt-5" onClose={() => setError("")}>{error}</Alert>}
      {campaigns.error && <Alert tone="danger" className="mt-5">{campaigns.error.message}</Alert>}
      {campaigns.loading ? (
        <div className="mt-6"><LoadingPanel label="Đang tải chương trình Flash Sale..." rows={4} /></div>
      ) : !campaigns.data?.some((group) => group.lines.length) ? (
        <Card className="mt-6 p-6">
          <EmptyState icon="calendar" title="Chưa có Flash Sale đang mở" description="Các line đã được duyệt sẽ xuất hiện tại đây trong thời gian campaign hoạt động." />
        </Card>
      ) : (
        <div className="mt-6 space-y-6">
          {campaigns.data.filter((group) => group.lines.length).map(({ campaign, lines }) => (
            <section key={campaign.id}>
              <Card className="mb-3 flex flex-wrap items-center justify-between gap-3 p-5">
                <div>
                  <div className="flex items-center gap-2"><Badge tone="green">Đang diễn ra</Badge><span className="text-xs text-slate-500">#{shortId(campaign.id)}</span></div>
                  <h2 className="mt-2 text-xl font-bold text-slate-900">{campaign.name}</h2>
                </div>
                <div className="text-sm text-slate-500">Kết thúc {formatDateTime(campaign.saleEndAt)}</div>
              </Card>
              <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
                {lines.map((line) => (
                  <Card key={line.id} className="flex flex-col p-5">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <h3 className="font-semibold text-slate-900">{line.productName}</h3>
                        <p className="mt-1 truncate text-xs text-slate-500">{line.listingTitle || `SKU #${shortId(line.skuId)}`}</p>
                      </div>
                      <Badge tone="blue">Flash Sale</Badge>
                    </div>
                    <div className="mt-5 flex items-end justify-between gap-4">
                      <div>
                        <div className="text-xl font-extrabold text-rose-700">{formatMoney(line.salePrice, line.currency)}</div>
                        <div className="mt-1 text-xs text-slate-500">Còn {line.allocatedQuantity} suất</div>
                      </div>
                      <Button disabled={busy === line.id || Number(line.allocatedQuantity) < 1} onClick={() => addToCart(line)}>
                        {busy === line.id ? "Đang thêm..." : "Thêm vào giỏ"}
                      </Button>
                    </div>
                  </Card>
                ))}
              </div>
            </section>
          ))}
        </div>
      )}
    </div>
  );
}
