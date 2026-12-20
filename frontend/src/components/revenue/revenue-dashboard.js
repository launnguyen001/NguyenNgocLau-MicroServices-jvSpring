"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import Icon from "@/components/icons";
import { Alert, Badge, Button, Card, EmptyState, Modal, PageHeader, StatusBadge } from "@/components/ui";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatMoney, formatNumber, statusMeta } from "@/lib/format";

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

function Metric({ label, value, detail, tone, icon }) {
  const styles = {
    amber: "border-amber-200 bg-amber-50/70",
    green: "border-emerald-200 bg-emerald-50/70",
    rose: "border-rose-200 bg-rose-50/70",
    slate: "border-slate-200 bg-white",
  };
  const iconStyles = {
    amber: "bg-amber-100 text-amber-700",
    green: "bg-emerald-100 text-emerald-700",
    rose: "bg-rose-100 text-rose-700",
    slate: "bg-slate-100 text-slate-600",
  };
  return <Card className={`border p-4 ${styles[tone] || styles.slate}`}>
    <div className="flex items-start justify-between gap-3">
      <div>
        <div className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</div>
        <div className="mt-2 text-2xl font-black tracking-tight text-slate-900">{value}</div>
        <div className="mt-1.5 text-[11px] leading-5 text-slate-500">{detail}</div>
      </div>
      <span className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${iconStyles[tone] || iconStyles.slate}`}>
        <Icon name={icon || "chart"} size={18} />
      </span>
    </div>
  </Card>;
}

function Breakdown({ title, rows, selected, onSelect, currency, icon = "chart", empty = "Chưa có dữ liệu." }) {
  const max = Math.max(...rows.map((row) => row.amount), 1);
  const total = rows.reduce((sum, row) => sum + (row.amount || 0), 0);
  return <Card className="p-4">
    <div className="flex items-start justify-between gap-3">
      <div>
        <div className="flex items-center gap-2">
          <span className="flex h-7 w-7 items-center justify-center rounded-lg bg-slate-100 text-slate-600"><Icon name={icon} size={14} /></span>
          <h2 className="text-sm font-bold text-slate-900">{title}</h2>
        </div>
        <p className="mt-1.5 text-xs text-slate-500">Bấm một dòng để mở drill-down chi tiết (lọc danh sách đơn bên dưới).</p>
      </div>
      <Badge tone="slate">{rows.length} mục</Badge>
    </div>
    <div className="mt-4 space-y-2.5">
      {rows.length ? rows.slice(0, 8).map((row) => {
        const share = total > 0 ? Math.round((row.amount / total) * 100) : 0;
        const active = selected === row.id;
        return (
          <button key={row.id} type="button" onClick={() => onSelect(row.id)} className={`group block w-full rounded-xl border p-3 text-left transition ${active ? "border-brand-300 bg-brand-50/60 shadow-sm" : "border-slate-200 hover:border-slate-300 hover:bg-slate-50"}`}>
            <div className="flex items-center justify-between gap-3 text-xs">
              <span className="min-w-0 truncate font-semibold text-slate-800">{row.name}</span>
              <span className="flex shrink-0 items-center gap-2">
                <span className="font-bold text-slate-900">{formatMoney(row.amount, currency)}</span>
                <span className={`rounded-md px-1.5 py-0.5 text-[10px] font-semibold ${active ? "bg-brand-100 text-brand-700" : "bg-slate-100 text-slate-500"}`}>{share}%</span>
              </span>
            </div>
            <div className="mt-2 h-2 overflow-hidden rounded-full bg-slate-100"><div className={`h-full rounded-full ${active ? "bg-brand-600" : "bg-brand-400 group-hover:bg-brand-500"}`} style={{ width: `${Math.max(3, row.amount / max * 100)}%` }} /></div>
            <div className="mt-1.5 flex items-center justify-between text-[10px] text-slate-500">
              <span>{row.orders} đơn · {row.quantity} sản phẩm</span>
              <span className={active ? "font-semibold text-brand-700" : "text-slate-400 group-hover:text-slate-600"}>{active ? "Đang xem chi tiết" : "Xem chi tiết →"}</span>
            </div>
          </button>
        );
      }) : <div className="rounded-xl border border-dashed border-slate-200 py-8 text-center text-xs text-slate-500">{empty}</div>}
    </div>
  </Card>;
}

export default function RevenueDashboard({ sellerId = null, sellerName = null, embedded = false }) {
  const [orders, setOrders] = useState([]);
  const [catalog, setCatalog] = useState({ listings: [], products: [], brands: [], categories: [], sellers: [] });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [revenueFilter, setRevenueFilter] = useState("ALL");
  const [keyword, setKeyword] = useState("");
  const [fromDate, setFromDate] = useState("");
  const [toDate, setToDate] = useState("");
  const [dimension, setDimension] = useState("ALL");
  const [dimensionValue, setDimensionValue] = useState(null);
  const [drillOpen, setDrillOpen] = useState(false);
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
    listings: new Map((catalog.listings || []).map((x) => [x.id, x])),
    products: new Map((catalog.products || []).map((x) => [x.id, x])),
    brands: new Map((catalog.brands || []).map((x) => [x.id, x])),
    categories: new Map((catalog.categories || []).map((x) => [x.id, x])),
    sellers: new Map((catalog.sellers || []).map((x) => [x.id, x])),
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
    const same = dimensionValue === id && dimension === type;
    if (same) {
      // Đã chọn rồi: mở lại modal (không toggle tắt để tránh "không bật được modal")
      setDrillOpen(true);
    } else {
      setDimension(type);
      setDimensionValue(id);
      setDrillOpen(true);
    }
    setPage(0);
  }

  const dimensionTitle = dimension === "SELLER" ? "Seller" : dimension === "BRAND" ? "Brand" : "Danh mục";
  const dimensionRows = dimension === "SELLER" ? (breakdown.SELLER || []) : dimension === "BRAND" ? (breakdown.BRAND || []) : dimension === "CATEGORY" ? (breakdown.CATEGORY || []) : [];
  const drillLabel = dimensionRows.find((row) => row.id === dimensionValue)?.name || dimensionValue || "";
  const drillOrders = dimensionValue ? filtered : [];
  const drillItems = useMemo(() => {
    if (!dimensionValue || dimension === "ALL") return [];
    const map = new Map();
    for (const order of filtered) {
      for (const item of order.items || []) {
        const matched = dimension === "SELLER" ? item.sellerId === dimensionValue : dimension === "BRAND" ? item.brandId === dimensionValue : item.categoryId === dimensionValue;
        if (!matched) continue;
        const key = item.productId || item.listingId || item.skuId || item.id || `${order.id}-${item.skuLabel}`;
        const label = item.productName || item.skuLabel || "Sản phẩm";
        const row = map.get(key) || { key, label, amount: 0, quantity: 0, orders: new Set() };
        row.amount += money(item.unitPrice) * money(item.quantity);
        row.quantity += money(item.quantity);
        row.orders.add(order.id);
        map.set(key, row);
      }
    }
    return Array.from(map.values()).map((row) => ({ ...row, orders: row.orders.size })).sort((a, b) => b.amount - a.amount);
  }, [filtered, dimension, dimensionValue]);
  const drillStats = useMemo(() => {
    if (!dimensionValue || dimension === "ALL") return { amount: 0, orders: 0, quantity: 0, products: 0 };
    let amount = 0; let quantity = 0; const orderIds = new Set();
    for (const order of filtered) {
      for (const item of order.items || []) {
        const matched = dimension === "SELLER" ? item.sellerId === dimensionValue : dimension === "BRAND" ? item.brandId === dimensionValue : item.categoryId === dimensionValue;
        if (!matched) continue;
        amount += money(item.unitPrice) * money(item.quantity);
        quantity += money(item.quantity);
        orderIds.add(order.id);
      }
    }
    return { amount, orders: orderIds.size, quantity, products: drillItems.length };
  }, [filtered, dimension, dimensionValue, drillItems.length]);
  const currency = enriched[0]?.currency || "VND";

  const totalRevenue = summary.PENDING.amount + summary.RECOGNIZED.amount + summary.FAILED.amount;
  const recognizedRate = totalRevenue > 0 ? Math.round((summary.RECOGNIZED.amount / totalRevenue) * 100) : 0;

  return <div>
    {!embedded ? <PageHeader eyebrow={sellerId ? "Kênh người bán" : "Trung tâm điều hành"} title={sellerId ? "Doanh thu cửa hàng" : "Tổng quan doanh thu marketplace"}
      description={sellerId ? `Theo dõi doanh thu, trạng thái đơn và hiệu suất của ${sellerName || "cửa hàng"}.` : "Theo dõi sức khỏe doanh thu, hiệu suất seller và chi tiết đơn hàng trên toàn marketplace."}
      actions={<Button variant="secondary" onClick={load} loading={loading}><Icon name="refresh" size={16} />Làm mới</Button>} />
    : <div className="flex items-center justify-between gap-3">
        <p className="text-xs text-slate-500">Số liệu tổng hợp từ đơn hàng của cửa hàng. Bấm một dòng breakdown để mở drill-down.</p>
        <Button variant="secondary" size="sm" onClick={load} loading={loading}>Làm mới doanh thu</Button>
      </div>}
    {error && <Alert tone="danger" className="mt-5" title="Không tải được dữ liệu doanh thu">{error}</Alert>}

    <div className="mt-5 grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
      <Metric label="Doanh thu đã ghi nhận" value={formatMoney(summary.RECOGNIZED.amount, currency)} detail={`${summary.RECOGNIZED.count} đơn COMPLETED · ${recognizedRate}% tổng giá trị`} tone="green" icon="check" />
      <Metric label="Doanh thu chờ nhận" value={formatMoney(summary.PENDING.amount, currency)} detail={`${summary.PENDING.count} đơn đang xử lý`} tone="amber" icon="clock" />
      <Metric label="Doanh thu thất bại" value={formatMoney(summary.FAILED.amount, currency)} detail={`${summary.FAILED.count} đơn FAILED / CANCELLED / CANT_DELIVER / RETURN`} tone="rose" icon="alert" />
      <Metric label="Tổng giá trị đơn hàng" value={formatMoney(totalRevenue, currency)} detail={`${enriched.length} đơn trong phạm vi dữ liệu`} tone="slate" icon="chart" />
    </div>

    <div className="mt-5 grid gap-4 xl:grid-cols-3">
      <Breakdown title="Theo Seller" icon="store" rows={breakdown.SELLER || []} selected={dimension === "SELLER" ? dimensionValue : null} onSelect={(id) => selectDimension("SELLER", id)} currency={currency} empty="Chưa có doanh thu ghi nhận theo seller." />
      <Breakdown title="Theo danh mục" icon="grid" rows={breakdown.CATEGORY || []} selected={dimension === "CATEGORY" ? dimensionValue : null} onSelect={(id) => selectDimension("CATEGORY", id)} currency={currency} empty="Chưa có doanh thu ghi nhận theo danh mục." />
      <Breakdown title="Theo Brand" icon="tag" rows={breakdown.BRAND || []} selected={dimension === "BRAND" ? dimensionValue : null} onSelect={(id) => selectDimension("BRAND", id)} currency={currency} empty="Chưa có doanh thu ghi nhận theo brand." />
    </div>
    <Card className="mt-5 p-4">
      <div className="flex flex-wrap items-end gap-3">
        <label className="min-w-48 flex-1 text-xs font-semibold text-slate-600">Tìm kiếm<input className="input mt-1" value={keyword} onChange={(e) => { setKeyword(e.target.value); setPage(0); }} placeholder="Mã đơn, seller, SKU, brand…" /></label>
        <label className="text-xs font-semibold text-slate-600">Trạng thái đơn<select className="input mt-1" value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }}><option value="ALL">Tất cả trạng thái</option>{statusOptions.map((status) => <option key={status} value={status}>{statusMeta(status).label}</option>)}</select></label>
        <label className="text-xs font-semibold text-slate-600">Trạng thái doanh thu<select className="input mt-1" value={revenueFilter} onChange={(e) => { setRevenueFilter(e.target.value); setPage(0); }}><option value="ALL">Tất cả doanh thu</option>{Object.entries(REVENUE_LABELS).map(([key, label]) => <option key={key} value={key}>{label}</option>)}</select></label>
        <label className="text-xs font-semibold text-slate-600">Từ ngày<input type="date" className="input mt-1" value={fromDate} onChange={(e) => { setFromDate(e.target.value); setPage(0); }} /></label>
        <label className="text-xs font-semibold text-slate-600">Đến ngày<input type="date" className="input mt-1" value={toDate} onChange={(e) => { setToDate(e.target.value); setPage(0); }} /></label>
        <Button variant="secondary" size="sm" onClick={() => { setStatusFilter("ALL"); setRevenueFilter("ALL"); setKeyword(""); setFromDate(""); setToDate(""); setDimension("ALL"); setDimensionValue(null); setDrillOpen(false); setPage(0); }}><Icon name="close" size={14} />Xóa lọc</Button>
      </div>
      {dimensionValue && <div className="mt-3 flex flex-wrap items-center gap-2 rounded-xl border border-brand-200 bg-brand-50/60 px-3 py-2 text-xs text-brand-800"><Badge tone="brand">{dimensionTitle}</Badge><span className="font-semibold">{drillLabel || dimensionValue}</span><span className="text-brand-700/70">đang lọc danh sách đơn bên dưới</span><button className="font-semibold underline" onClick={() => setDrillOpen(true)}>Xem drill-down</button><button className="font-semibold underline" onClick={() => { setDimensionValue(null); setDimension("ALL"); setDrillOpen(false); }}>Bỏ drill-down</button></div>}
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
    <Modal open={drillOpen && !!dimensionValue} onClose={() => setDrillOpen(false)} title={`Drill-down ${dimensionTitle.toLowerCase()}: ${drillLabel || dimensionValue || ""}`} description="Phân tích nhanh theo phạm vi đã chọn; bấm một đơn để xem chi tiết và lịch sử trạng thái." size="xl">
      {dimensionValue && <div className="space-y-5">
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          <div className="rounded-xl border border-slate-200 bg-slate-50 p-3"><div className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">Giá trị khớp</div><div className="mt-1 text-lg font-black text-slate-900">{formatMoney(drillStats.amount, currency)}</div></div>
          <div className="rounded-xl border border-slate-200 bg-slate-50 p-3"><div className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">Đơn liên quan</div><div className="mt-1 text-lg font-black text-slate-900">{drillStats.orders}</div></div>
          <div className="rounded-xl border border-slate-200 bg-slate-50 p-3"><div className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">Sản phẩm</div><div className="mt-1 text-lg font-black text-slate-900">{drillStats.products}</div></div>
          <div className="rounded-xl border border-slate-200 bg-slate-50 p-3"><div className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">Số lượng</div><div className="mt-1 text-lg font-black text-slate-900">{formatNumber(drillStats.quantity)}</div></div>
        </div>

        <div>
          <div className="flex items-center justify-between gap-2">
            <h3 className="text-sm font-bold text-slate-900">Top sản phẩm đóng góp</h3>
            <Badge tone="slate">theo giá trị hàng hóa</Badge>
          </div>
          {drillItems.length ? <div className="mt-3 space-y-2">{drillItems.slice(0, 8).map((item, index) => {
            const max = drillItems[0]?.amount || 1;
            return <div key={item.key} className="flex items-center gap-3 rounded-lg border border-slate-200 px-3 py-2">
              <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-md bg-slate-100 text-[10px] font-bold text-slate-600">{index + 1}</span>
              <div className="min-w-0 flex-1">
                <div className="truncate text-xs font-semibold text-slate-800">{item.label}</div>
                <div className="mt-1 h-1.5 overflow-hidden rounded-full bg-slate-100"><div className="h-full rounded-full bg-brand-500" style={{ width: `${Math.max(3, (item.amount / max) * 100)}%` }} /></div>
              </div>
              <div className="shrink-0 text-right"><div className="text-xs font-bold text-slate-900">{formatMoney(item.amount, currency)}</div><div className="text-[10px] text-slate-500">{formatNumber(item.quantity)} SL · {item.orders} đơn</div></div>
            </div>;
          })}</div> : <p className="mt-3 rounded-xl border border-dashed border-slate-200 py-6 text-center text-xs text-slate-500">Không có sản phẩm khớp drill-down.</p>}
        </div>

        <div className="flex items-center justify-between gap-2 border-t border-slate-100 pt-4">
          <h3 className="text-sm font-bold text-slate-900">Đơn hàng khớp ({drillOrders.length})</h3>
          <Button size="sm" variant="secondary" onClick={() => { setDimensionValue(null); setDimension("ALL"); setDrillOpen(false); }}>Bỏ drill-down</Button>
        </div>
        {drillOrders.length ? <div className="overflow-x-auto"><table className="data-table"><thead><tr><th>Đơn hàng</th><th>Ngày</th><th>Trạng thái</th><th>Doanh thu</th><th>Giá trị khớp</th><th /></tr></thead><tbody>{drillOrders.map((order) => {
          const matched = (order.items || []).filter((item) => dimension === "SELLER" ? item.sellerId === dimensionValue : dimension === "BRAND" ? item.brandId === dimensionValue : item.categoryId === dimensionValue);
          const matchedAmount = matched.reduce((sum, item) => sum + money(item.unitPrice) * money(item.quantity), 0);
          const matchedQty = matched.reduce((sum, item) => sum + money(item.quantity), 0);
          return <tr key={order.id}>
            <td><button className="font-semibold text-brand-700 hover:underline" onClick={() => { setDrillOpen(false); openOrder(order); }}>#{order.id.slice(0, 8).toUpperCase()}</button><div className="text-[10px] text-slate-400">{matchedQty} sản phẩm khớp</div></td>
            <td className="text-xs text-slate-500">{formatDateTime(order.createdAt)}</td>
            <td><StatusBadge status={order.status} /></td>
            <td><span className={`text-xs font-semibold ${order.revenueStatus === "RECOGNIZED" ? "text-emerald-700" : order.revenueStatus === "FAILED" ? "text-rose-700" : "text-amber-700"}`}>{REVENUE_LABELS[order.revenueStatus]}</span></td>
            <td className="font-semibold">{formatMoney(matchedAmount, order.currency || currency)}</td>
            <td><Button size="sm" variant="secondary" onClick={() => { setDrillOpen(false); openOrder(order); }}>Chi tiết</Button></td>
          </tr>;
        })}</tbody></table></div> : <EmptyState title="Không có đơn hàng khớp" description="Không có đơn nào khớp drill-down với bộ lọc hiện tại." />}
      </div>}
    </Modal>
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
