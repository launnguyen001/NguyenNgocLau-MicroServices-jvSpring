"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import { Alert, Button, Card, EmptyState, Modal, PageHeader, StatusBadge } from "@/components/ui";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatMoney, statusMeta } from "@/lib/format";

const FAILED = new Set(["FAILED", "CANCELLED", "CANT_DELIVER", "RETURN"]);
const RECOGNIZED = new Set(["COMPLETED"]);
const revenueStatus = (status) => RECOGNIZED.has(status) ? "RECOGNIZED" : FAILED.has(status) ? "FAILED" : "PENDING";
const REVENUE_LABELS = { PENDING: "Chờ nhận", RECOGNIZED: "Đã ghi nhận", FAILED: "Thất bại" };
const money = (value) => Number(value || 0);

function Timeline({ entries }) {
  if (!entries?.length) return <p className="text-sm text-slate-500">Chưa có lịch sử trạng thái.</p>;
  return <ol className="space-y-3">{entries.map((entry, index) => (
    <li key={entry.id || index} className="relative border-l border-slate-200 pl-4 last:border-transparent">
      <span className="absolute -left-[5px] top-1 h-2 w-2 rounded-full bg-brand-500" />
      <div className="flex flex-wrap items-center gap-2 text-sm font-semibold text-slate-800">
        {entry.fromStatus || "Khởi tạo"} → {entry.toStatus}
        <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[10px] font-medium text-slate-600">{entry.actorType || "SYSTEM"}</span>
      </div>
      <div className="mt-1 text-xs text-slate-500">{formatDateTime(entry.createdAt)} · {entry.eventType || "STATUS_CHANGED"}</div>
      {entry.note && <p className="mt-1 text-xs text-slate-600">{entry.note}</p>}
    </li>
  ))}</ol>;
}

function Metric({ label, value, detail, tone }) {
  const styles = { amber: "border-amber-200 bg-amber-50", green: "border-emerald-200 bg-emerald-50", rose: "border-rose-200 bg-rose-50", slate: "border-slate-200 bg-white" };
  return <Card className={`border p-4 ${styles[tone] || styles.slate}`}>
    <div className="text-xs font-medium text-slate-500">{label}</div>
    <div className="mt-1 text-xl font-bold text-slate-900">{value}</div>
    <div className="mt-1 text-[11px] text-slate-500">{detail}</div>
  </Card>;
}

function Breakdown({ title, rows, selected, onSelect, currency }) {
  const max = Math.max(...rows.map((row) => row.amount), 1);
  return <Card className="p-4">
    <h2 className="text-sm font-bold text-slate-900">{title}</h2>
    <p className="mt-1 text-xs text-slate-500">Chọn một dòng để lọc danh sách đơn hàng bên dưới.</p>
    <div className="mt-4 space-y-3">
      {rows.length ? rows.slice(0, 10).map((row) => (
        <button key={row.id} type="button" onClick={() => onSelect(selected === row.id ? null : row.id)} className={`block w-full rounded-lg p-2 text-left transition ${selected === row.id ? "bg-brand-50 ring-1 ring-brand-200" : "hover:bg-slate-50"}`}>
          <div className="flex items-center justify-between gap-3 text-xs">
            <span className="truncate font-semibold text-slate-700">{row.name}</span>
            <span className="shrink-0 font-bold text-slate-900">{formatMoney(row.amount, currency)}</span>
          </div>
          <div className="mt-2 h-2 overflow-hidden rounded-full bg-slate-100"><div className="h-full rounded-full bg-brand-500" style={{ width: `${Math.max(2, row.amount / max * 100)}%` }} /></div>
          <div className="mt-1 text-[10px] text-slate-500">{row.orders} đơn · {row.quantity} sản phẩm</div>
        </button>
      )) : <div className="py-6 text-center text-xs text-slate-500">Chưa có dữ liệu.</div>}
    </div>
  </Card>;
}

export default function RevenueDashboard({ sellerId = null, sellerName = null }) {
  const [orders, setOrders] = useState([]);
  const [catalog, setCatalog] = useState({ listings: [], products: [], brands: [], categories: [] });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [revenueFilter, setRevenueFilter] = useState("ALL");
  const [keyword, setKeyword] = useState("");
  const [fromDate, setFromDate] = useState("");
  const [toDate, setToDate] = useState("");
  const [dimension, setDimension] = useState("ALL");
  const [dimensionValue, setDimensionValue] = useState(null);
  const [selectedOrder, setSelectedOrder] = useState(null);
  const [history, setHistory] = useState([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [page, setPage] = useState(0);

  const load = useCallback(async () => {
    setLoading(true); setError("");
    try {
      const first = await api.order.get(qs("/orders/operations", { page: 0, size: 100, sellerId }));
      const pages = first?.totalPages || 1;
      const rest = await Promise.all(Array.from({ length: Math.max(0, pages - 1) }, (_, index) =>
        api.order.get(qs("/orders/operations", { page: index + 1, size: 100, sellerId }))));
      const allOrders = [first, ...rest].flatMap((result) => result?.content || []);
      const [listingsPage, productsPage, brandsPage, categoriesPage, sellersPage] = await Promise.all([
        api.product.get("/listings?size=200").catch(() => ({ content: [] })),
        api.product.get("/products?size=200").catch(() => ({ content: [] })),
        api.product.get("/brands?size=200").catch(() => ({ content: [] })),
        api.product.get("/categories?size=200").catch(() => ({ content: [] })),
        api.user.get("/sellers?size=200&sort=displayName,asc").catch(() => ({ content: [] })),
      ]);
      setOrders(allOrders);
      setCatalog({
        listings: listingsPage?.content || [],
        products: productsPage?.content || [],
        brands: brandsPage?.content || [],
        categories: categoriesPage?.content || [],
        sellers: sellersPage?.content || [],
      });
    } catch (e) { setError(e.message || "Không tải được dữ liệu doanh thu."); }
    finally { setLoading(false); }
  }, [sellerId]);

  useEffect(() => { load(); }, [load]);

  const maps = useMemo(() => ({
    listings: new Map(catalog.listings.map((x) => [x.id, x])),
    products: new Map(catalog.products.map((x) => [x.id, x])),
    brands: new Map(catalog.brands.map((x) => [x.id, x])),
    categories: new Map(catalog.categories.map((x) => [x.id, x])),
    sellers: new Map(catalog.sellers.map((x) => [x.id, x])),
  }), [catalog]);

  const enriched = useMemo(() => orders.map((order) => {
    const items = (order.items || []).map((item) => {
      const listing = maps.listings.get(item.listingId);
      const product = maps.products.get(item.productId) || (listing ? maps.products.get(listing.productId) : null);
      const brand = product ? maps.brands.get(product.brandId) : null;
      const category = product ? maps.categories.get(product.categoryId) : null;
      return { ...item, sellerName: maps.sellers.get(item.sellerId)?.displayName || (item.sellerId === sellerId ? sellerName : null) || item.sellerId || "Chưa xác định", productName: product?.name || listing?.title || item.skuLabel,
        brandId: item.brandId || product?.brandId || "unknown", brandName: brand?.name || item.brandId || "Chưa xác định",
        categoryId: item.categoryId || product?.categoryId || "unknown", categoryName: category?.name || item.categoryId || "Chưa xác định" };
    });
    return { ...order, items, revenueStatus: revenueStatus(order.status) };
  }), [orders, maps, sellerId, sellerName]);

  const filtered = useMemo(() => {
    const q = keyword.trim().toLowerCase();
    return enriched.filter((order) => {
      if (statusFilter !== "ALL" && order.status !== statusFilter) return false;
      if (revenueFilter !== "ALL" && order.revenueStatus !== revenueFilter) return false;
      if (fromDate && new Date(order.createdAt) < new Date(`${fromDate}T00:00:00`)) return false;
      if (toDate && new Date(order.createdAt) > new Date(`${toDate}T23:59:59`)) return false;
      if (dimensionValue && dimension !== "ALL") {
        const matched = order.items.some((item) => dimension === "SELLER" ? item.sellerId === dimensionValue : dimension === "BRAND" ? item.brandId === dimensionValue : item.categoryId === dimensionValue);
        if (!matched) return false;
      }
      if (q && ![order.id, order.customerId, ...(order.items || []).flatMap((item) => [item.skuLabel, item.sellerId, item.productName, item.brandName, item.categoryName])].filter(Boolean).join(" ").toLowerCase().includes(q)) return false;
      return true;
    });
  }, [enriched, statusFilter, revenueFilter, fromDate, toDate, dimension, dimensionValue, keyword]);

  const summary = useMemo(() => {
    const result = { PENDING: { amount: 0, count: 0 }, RECOGNIZED: { amount: 0, count: 0 }, FAILED: { amount: 0, count: 0 } };
    for (const order of enriched) {
      const key = order.revenueStatus;
      result[key].amount += money(order.sellerSubtotal ?? order.subtotal);
      result[key].count += 1;
    }
    return result;
  }, [enriched]);

  const breakdown = useMemo(() => {
    const grouped = { SELLER: new Map(), CATEGORY: new Map(), BRAND: new Map() };
    for (const order of filtered.filter((item) => item.revenueStatus === "RECOGNIZED")) {
      for (const item of order.items || []) {
        const amount = money(item.unitPrice) * money(item.quantity);
        const values = [
          ["SELLER", item.sellerId || "unknown", item.sellerName || item.sellerId || "Chưa xác định"],
          ["CATEGORY", item.categoryId, item.categoryName],
          ["BRAND", item.brandId, item.brandName],
        ];
        for (const [type, id, name] of values) {
          const row = grouped[type].get(id) || { id, name, amount: 0, orders: new Set(), quantity: 0 };
          row.amount += amount; row.orders.add(order.id); row.quantity += money(item.quantity);
          grouped[type].set(id, row);
        }
      }
    }
    return Object.fromEntries(Object.entries(grouped).map(([key, map]) => [key, [...map.values()].map((row) => ({ ...row, orders: row.orders.size })).sort((a, b) => b.amount - a.amount)]));
  }, [filtered]);

  const statusOptions = [...new Set(enriched.map((order) => order.status))].sort();
  const pageSize = 20;
  const pageCount = Math.max(1, Math.ceil(filtered.length / pageSize));
  const pageRows = filtered.slice(page * pageSize, (page + 1) * pageSize);

  async function openOrder(order) {
    setSelectedOrder(order); setHistory([]); setHistoryLoading(true);
    try { setHistory(await api.order.get(`/orders/${order.id}/status-history`)); }
    catch (e) { setHistory([{ id: "history-error", toStatus: "Không tải được lịch sử", actorType: "SYSTEM", note: e.message }]); }
    finally { setHistoryLoading(false); }
  }

  function selectDimension(type, id) {
    setDimensionValue((current) => current === id && dimension === type ? null : id);
    setDimension(type);
    setPage(0);
  }

  const dimensionTitle = dimension === "SELLER" ? "Seller" : dimension === "BRAND" ? "Brand" : "Danh mục";
  const currency = enriched[0]?.currency || "VND";

  return <div>
    <PageHeader eyebrow={sellerId ? "Kênh người bán" : "Quản trị marketplace"} title="Quản trị doanh thu"
      description={sellerId ? `Doanh thu và đơn hàng của ${sellerName || "cửa hàng"}.` : "Tổng hợp doanh thu và toàn bộ đơn hàng trên marketplace."}
      actions={<Button variant="secondary" onClick={load} loading={loading}>Làm mới</Button>} />
    {error && <Alert tone="danger" className="mt-5">{error}</Alert>}
    <div className="mt-3 rounded-xl border border-slate-200 bg-white px-4 py-3 text-xs leading-5 text-slate-500">Số liệu hiện được tổng hợp từ giá trị hàng hóa trong đơn (subtotal / sellerSubtotal), chưa trừ hoa hồng nền tảng và chưa phản ánh bút toán thanh toán hoặc quyết toán seller. Phí vận chuyển được hiển thị riêng trong chi tiết đơn.</div>
    <div className="mt-5 grid gap-3 sm:grid-cols-3">
      <Metric label="Doanh thu chờ nhận" value={formatMoney(summary.PENDING.amount, currency)} detail={`${summary.PENDING.count} đơn đang xử lý`} tone="amber" />
      <Metric label="Doanh thu đã ghi nhận" value={formatMoney(summary.RECOGNIZED.amount, currency)} detail={`${summary.RECOGNIZED.count} đơn COMPLETED`} tone="green" />
      <Metric label="Doanh thu thất bại" value={formatMoney(summary.FAILED.amount, currency)} detail={`${summary.FAILED.count} đơn FAILED / CANCELLED / CANT_DELIVER / RETURN`} tone="rose" />
    </div>
    <div className="mt-5 grid gap-4 xl:grid-cols-3">
      <Breakdown title="Doanh thu đã ghi nhận theo Seller" rows={breakdown.SELLER || []} selected={dimension === "SELLER" ? dimensionValue : null} onSelect={(id) => selectDimension("SELLER", id)} currency={currency} />
      <Breakdown title="Doanh thu đã ghi nhận theo danh mục" rows={breakdown.CATEGORY || []} selected={dimension === "CATEGORY" ? dimensionValue : null} onSelect={(id) => selectDimension("CATEGORY", id)} currency={currency} />
      <Breakdown title="Doanh thu đã ghi nhận theo Brand" rows={breakdown.BRAND || []} selected={dimension === "BRAND" ? dimensionValue : null} onSelect={(id) => selectDimension("BRAND", id)} currency={currency} />
    </div>
    <Card className="mt-5 p-4">
      <div className="flex flex-wrap items-end gap-3">
        <label className="min-w-40 flex-1 text-xs font-medium text-slate-600">Tìm kiếm<input className="input mt-1" value={keyword} onChange={(e) => { setKeyword(e.target.value); setPage(0); }} placeholder="Mã đơn, seller, SKU, brand…" /></label>
        <label className="text-xs font-medium text-slate-600">Trạng thái đơn<select className="input mt-1" value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }}><option value="ALL">Tất cả trạng thái</option>{statusOptions.map((status) => <option key={status} value={status}>{statusMeta(status).label}</option>)}</select></label>
        <label className="text-xs font-medium text-slate-600">Trạng thái doanh thu<select className="input mt-1" value={revenueFilter} onChange={(e) => { setRevenueFilter(e.target.value); setPage(0); }}><option value="ALL">Tất cả doanh thu</option>{Object.entries(REVENUE_LABELS).map(([key, label]) => <option key={key} value={key}>{label}</option>)}</select></label>
        <label className="text-xs font-medium text-slate-600">Từ ngày<input type="date" className="input mt-1" value={fromDate} onChange={(e) => { setFromDate(e.target.value); setPage(0); }} /></label>
        <label className="text-xs font-medium text-slate-600">Đến ngày<input type="date" className="input mt-1" value={toDate} onChange={(e) => { setToDate(e.target.value); setPage(0); }} /></label>
        <Button variant="secondary" size="sm" onClick={() => { setStatusFilter("ALL"); setRevenueFilter("ALL"); setKeyword(""); setFromDate(""); setToDate(""); setDimension("ALL"); setDimensionValue(null); setPage(0); }}>Xóa lọc</Button>
      </div>
      {dimensionValue && <div className="mt-3 text-xs text-brand-700">Đang drill-down: {dimensionTitle} · {dimensionValue} <button className="ml-2 underline" onClick={() => { setDimensionValue(null); setDimension("ALL"); }}>Bỏ drill-down</button></div>}
    </Card>
    <Card className="mt-5 overflow-hidden">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 px-4 py-3"><div><h2 className="font-bold text-slate-900">Danh sách đơn hàng</h2><p className="text-xs text-slate-500">Hiển thị mọi trạng thái đơn; phân loại doanh thu độc lập với trạng thái đơn.</p></div><span className="text-xs text-slate-500">{filtered.length} đơn</span></div>
      {loading ? <div className="p-8 text-center text-sm text-slate-500">Đang tải dữ liệu…</div> : pageRows.length ? <div className="overflow-x-auto"><table className="data-table"><thead><tr><th>Đơn hàng</th><th>Ngày tạo</th><th>Seller</th><th>Trạng thái đơn</th><th>Doanh thu</th><th>Giá trị</th><th /></tr></thead><tbody>{pageRows.map((order) => <tr key={order.id}>
        <td><button className="font-semibold text-brand-700 hover:underline" onClick={() => openOrder(order)}>#{order.id.slice(0, 8).toUpperCase()}</button><div className="font-mono text-[10px] text-slate-400">{order.id}</div></td>
        <td className="text-xs text-slate-500">{formatDateTime(order.createdAt)}</td>
        <td className="font-mono text-xs">{order.sellerName || order.items?.[0]?.sellerName || order.sellerId || order.items?.[0]?.sellerId || "—"}</td>
        <td><StatusBadge status={order.status} /></td>
        <td><span className={`text-xs font-semibold ${order.revenueStatus === "RECOGNIZED" ? "text-emerald-700" : order.revenueStatus === "FAILED" ? "text-rose-700" : "text-amber-700"}`}>{REVENUE_LABELS[order.revenueStatus]}</span></td>
        <td className="font-semibold">{formatMoney(order.sellerSubtotal ?? order.subtotal, order.currency)}</td>
        <td><Button size="sm" variant="secondary" onClick={() => openOrder(order)}>Chi tiết</Button></td>
      </tr>)}</tbody></table></div> : <div className="p-6"><EmptyState title="Không có đơn hàng phù hợp" description="Thử thay đổi bộ lọc hoặc từ khóa." /></div>}
      <div className="flex items-center justify-between border-t border-slate-100 px-4 py-3 text-xs text-slate-500"><span>Trang {page + 1}/{pageCount}</span><div className="flex gap-2"><Button size="sm" variant="secondary" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Trước</Button><Button size="sm" variant="secondary" disabled={page + 1 >= pageCount} onClick={() => setPage((p) => p + 1)}>Sau</Button></div></div>
    </Card>
    <Modal open={!!selectedOrder} onClose={() => setSelectedOrder(null)} title={selectedOrder ? `Chi tiết đơn #${selectedOrder.id.slice(0, 8).toUpperCase()}` : "Chi tiết đơn hàng"} size="xl">
      {selectedOrder && <div className="space-y-5">
        <div className="grid gap-3 sm:grid-cols-2"><div className="rounded-xl bg-slate-50 p-3"><div className="text-xs text-slate-500">Trạng thái đơn</div><div className="mt-1"><StatusBadge status={selectedOrder.status} /></div></div><div className="rounded-xl bg-slate-50 p-3"><div className="text-xs text-slate-500">Trạng thái doanh thu</div><div className="mt-1 text-sm font-semibold">{REVENUE_LABELS[revenueStatus(selectedOrder.status)]}</div></div></div>
        <div><h3 className="mb-2 text-sm font-bold">Thông tin giao hàng</h3><div className="text-sm text-slate-700">{selectedOrder.recipientName || selectedOrder.deliveryAddress?.recipientName || "—"} · {selectedOrder.recipientPhone || selectedOrder.deliveryAddress?.recipientPhone || "—"}</div><div className="mt-1 text-xs text-slate-500">{[selectedOrder.addressLine1 || selectedOrder.deliveryAddress?.addressLine1, selectedOrder.ward || selectedOrder.deliveryAddress?.ward, selectedOrder.district || selectedOrder.deliveryAddress?.district, selectedOrder.city || selectedOrder.deliveryAddress?.city].filter(Boolean).join(", ") || "—"}</div></div>
        <div><h3 className="mb-2 text-sm font-bold">Sản phẩm</h3><div className="divide-y divide-slate-100">{(selectedOrder.items || []).map((item) => <div key={item.id} className="flex justify-between gap-3 py-2 text-sm"><div><div className="font-medium">{item.productName || item.skuLabel}</div><div className="text-xs text-slate-500">{item.brandName} · {item.categoryName} · SL {item.quantity}</div></div><div className="shrink-0 font-semibold">{formatMoney(money(item.unitPrice) * money(item.quantity), item.currency)}</div></div>)}</div></div>
        <div className="grid gap-3 sm:grid-cols-2"><div className="rounded-xl bg-slate-50 p-3 text-sm"><div className="text-xs text-slate-500">Tiền hàng</div><b>{formatMoney(selectedOrder.sellerSubtotal ?? selectedOrder.subtotal, selectedOrder.currency)}</b></div><div className="rounded-xl bg-slate-50 p-3 text-sm"><div className="text-xs text-slate-500">Phí vận chuyển</div><b>{formatMoney(selectedOrder.shippingFee, "VND")}</b></div></div>
        <div><h3 className="mb-3 text-sm font-bold">Lịch sử trạng thái</h3>{historyLoading ? <p className="text-xs text-slate-500">Đang tải lịch sử…</p> : <Timeline entries={history} />}</div>
      </div>}
    </Modal>
  </div>;
}
