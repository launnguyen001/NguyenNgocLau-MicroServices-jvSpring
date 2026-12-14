"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Client } from "@stomp/stompjs";
import Icon from "@/components/icons";
import { useAuth } from "@/lib/auth-context";
import { api } from "@/lib/api";

export default function NotificationBell() {
  const { session, isAuthenticated } = useAuth();
  const [count, setCount] = useState(0);

  useEffect(() => {
    if (!isAuthenticated) { setCount(0); return; }
    let active = true;
    const load = async () => {
      try {
        const result = await api.chat.get("/notifications/unread-count");
        if (active) setCount(Number(result?.count || 0));
      } catch { /* The bell remains usable while Chat Service is starting. */ }
    };
    load();
    const timer = window.setInterval(load, 30000);
    return () => { active = false; window.clearInterval(timer); };
  }, [isAuthenticated]);

  useEffect(() => {
    if (!session?.accessToken) return;
    const client = new Client({
      brokerURL: process.env.NEXT_PUBLIC_CHAT_WS_URL || "ws://127.0.0.1:8086/ws",
      connectHeaders: { Authorization: `Bearer ${session.accessToken}` },
      reconnectDelay: 5000,
      onConnect: () => client.subscribe("/user/queue/notifications", () => {
        setCount((value) => value + 1);
      }),
    });
    client.activate();
    return () => { client.deactivate(); };
  }, [session?.accessToken]);

  if (!isAuthenticated) return null;
  return (
    <Link href="/notifications" aria-label="Thông báo" className="relative inline-flex h-9 w-9 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-600 hover:bg-slate-50">
      <Icon name="bell" size={18} />
      {count > 0 && <span className="absolute -right-1 -top-1 flex min-w-5 items-center justify-center rounded-full bg-rose-600 px-1 text-[10px] font-bold leading-5 text-white">{count > 99 ? "99+" : count}</span>}
    </Link>
  );
}
