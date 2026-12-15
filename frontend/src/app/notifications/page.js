"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import Icon from "@/components/icons";
import { Alert, Badge, Button, Card, EmptyState, LoadingPanel } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { connectStomp } from "@/lib/stomp-client";
import { api } from "@/lib/api";

function destination(item, isAdmin) {
  if (item.referenceType === "LISTING") return isAdmin ? "/admin/listings" : "/seller/listings";
  if (item.referenceType === "PRODUCT") return isAdmin ? "/admin/products" : "/seller/products";
  if (item.referenceType === "BRAND") return isAdmin ? "/admin/brands" : "/seller/catalog-requests";
  if (item.referenceType === "CATEGORY") return isAdmin ? "/admin/categories" : "/seller/catalog-requests";
  if (item.referenceType === "ORDER") return isAdmin ? "/admin/orders" : "/account/orders";
  if (item.referenceType === "SELLER") return isAdmin ? "/admin/sellers" : "/seller/settings";
  return null;
}

export default function NotificationsPage() {
  const { session, isAuthenticated, ready, isAdmin } = useAuth();
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const load = useCallback(async () => {
    try {
      const result = await api.chat.get("/notifications?page=0&size=100");
      setItems(Array.isArray(result) ? result.filter(Boolean) : []);
    }
    catch (e) { setError(e.message); }
    finally { setLoading(false); }
  }, []);
  useEffect(() => { if (isAuthenticated) load(); }, [isAuthenticated, load]);

  useEffect(() => {
    if (!session?.accessToken) return;
    return connectStomp({
      url: process.env.NEXT_PUBLIC_CHAT_WS_URL || "ws://127.0.0.1:8086/ws",
      token: session.accessToken,
      destinations: ["/user/queue/notifications"],
      onMessage: (_destination, body) => {
        const notification = JSON.parse(body || "{}");
        if (notification?.id) setItems((current) => [notification, ...current.filter((item) => item && item.id !== notification.id)]);
      },
    });
  }, [session?.accessToken]);

  async function markRead(item) {
    try {
      await api.chat.patch(`/notifications/${item.id}/read`, {});
      setItems((current) => current.filter(Boolean).map((row) => row.id === item.id ? { ...row, isRead: true } : row));
      window.dispatchEvent(new Event("notifications:refresh"));
    } catch (e) { setError(e.message); }
  }
  async function markAll() {
    try { await api.chat.patch("/notifications/read-all", {}); setItems((current) => current.filter(Boolean).map((item) => ({...item,isRead:true}))); window.dispatchEvent(new Event("notifications:refresh")); }
    catch (e) { setError(e.message); }
  }
  async function remove(item) {
    try { await api.chat.delete(`/notifications/${item.id}`); setItems((current) => current.filter((row) => row && row.id !== item.id)); window.dispatchEvent(new Event("notifications:refresh")); }
    catch (e) { setError(e.message); }
  }

  if (!ready) return <div className="mx-auto max-w-4xl p-6"><LoadingPanel rows={4}/></div>;
  if (!isAuthenticated) return <div className="mx-auto max-w-3xl p-8"><EmptyState icon="bell" title="Đăng nhập để xem thông báo" description="Thông báo được lưu theo tài khoản của bạn." /></div>;
  const safeItems = items.filter(Boolean);
  const unread = safeItems.filter((item) => !item.isRead).length;
  return <div className="mx-auto max-w-4xl px-4 py-8 sm:px-6">
    <div className="mb-6 flex flex-wrap items-end justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-widest text-brand-700">Activity center</p><h1 className="text-2xl font-extrabold text-slate-900">Thông báo</h1><p className="mt-1 text-sm text-slate-500">{unread} thông báo chưa đọc</p></div><Button variant="secondary" disabled={!unread} onClick={markAll}><Icon name="check-check" size={16}/> Đánh dấu tất cả đã đọc</Button></div>
    {error && <Alert tone="danger" className="mb-4" onClose={() => setError("")}>{error}</Alert>}
    <Card className="overflow-hidden p-0">
      {loading ? <div className="p-5"><LoadingPanel rows={5}/></div> : safeItems.length ? <div className="divide-y divide-slate-100">
        {safeItems.map((item) => { const href = destination(item, isAdmin); return <div key={item.id} className={`flex gap-3 p-4 sm:p-5 ${item.isRead ? "bg-white" : "bg-brand-50/50"}`}>
          <span className={`mt-1 flex h-9 w-9 shrink-0 items-center justify-center rounded-xl ${item.isRead ? "bg-slate-100 text-slate-500" : "bg-brand-100 text-brand-700"}`}><Icon name="bell" size={17}/></span>
          <div className="min-w-0 flex-1"><div className="flex flex-wrap items-center gap-2"><h2 className="font-semibold text-slate-900">{item.title}</h2>{!item.isRead && <Badge tone="info">Mới</Badge>}</div><p className="mt-1 text-sm leading-6 text-slate-600">{item.message}</p><p className="mt-2 text-xs text-slate-400">{new Date(item.createdAt).toLocaleString()}</p>
            <div className="mt-3 flex flex-wrap gap-2">{href && <Link href={href} onClick={() => !item.isRead && markRead(item)} className="text-xs font-semibold text-brand-700 hover:underline">Mở chi tiết</Link>}{!item.isRead && <button onClick={() => markRead(item)} className="text-xs font-semibold text-slate-600 hover:underline">Đánh dấu đã đọc</button>}<button onClick={() => remove(item)} className="text-xs font-semibold text-rose-600 hover:underline">Xóa</button></div>
          </div>
        </div>; })}
      </div> : <div className="p-8"><EmptyState icon="bell" title="Chưa có thông báo" description="Các cập nhật về tài khoản, catalog, listing và đơn hàng sẽ xuất hiện tại đây." /></div>}
    </Card>
  </div>;
}
