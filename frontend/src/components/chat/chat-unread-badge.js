"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import Icon from "@/components/icons";
import { useAuth } from "@/lib/auth-context";
import { api } from "@/lib/api";
import { connectStomp } from "@/lib/stomp-client";

const CHAT_UNREAD_REFRESH_EVENT = "chat:unread-refresh";

export default function ChatUnreadBadge() {
  const { session, isAuthenticated } = useAuth();
  const [count, setCount] = useState(0);

  useEffect(() => {
    if (!isAuthenticated) {
      setCount(0);
      return;
    }

    let active = true;
    const load = async () => {
      try {
        const conversations = await api.chat.get("/chat/conversations");
        if (!active) return;
        const unread = Array.isArray(conversations)
          ? conversations.reduce((total, room) => total + Math.max(0, Number(room?.unreadCount) || 0), 0)
          : 0;
        setCount(unread);
      } catch {
        // Keep the current badge while Chat Service is unavailable.
      }
    };

    load();
    const timer = window.setInterval(load, 30000);
    window.addEventListener(CHAT_UNREAD_REFRESH_EVENT, load);
    return () => {
      active = false;
      window.clearInterval(timer);
      window.removeEventListener(CHAT_UNREAD_REFRESH_EVENT, load);
    };
  }, [isAuthenticated]);

  useEffect(() => {
    if (!session?.accessToken) return;
    return connectStomp({
      url: process.env.NEXT_PUBLIC_CHAT_WS_URL || "ws://127.0.0.1:8086/ws",
      token: session.accessToken,
      destinations: ["/user/queue/chat"],
      onMessage: (_destination, body) => {
        try {
          const event = JSON.parse(body || "{}");
          if (event.type === "MESSAGE_CREATED" || event.type === "READ") {
            window.dispatchEvent(new Event(CHAT_UNREAD_REFRESH_EVENT));
          }
        } catch {
          // Ignore malformed realtime events.
        }
      },
    });
  }, [session?.accessToken]);

  if (!isAuthenticated) return null;
  const label = count > 0 ? `Tin nhắn, ${count} chưa đọc` : "Tin nhắn";

  return (
    <Link
      href="/chat"
      aria-label={label}
      className="relative inline-flex h-9 w-9 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-600 hover:bg-slate-50"
    >
      <Icon name="message-circle" size={18} />
      {count > 0 && (
        <span className="absolute -right-1 -top-1 flex min-w-5 items-center justify-center rounded-full bg-brand-700 px-1 text-[10px] font-bold leading-5 text-white">
          {count > 99 ? "99+" : count}
        </span>
      )}
    </Link>
  );
}
