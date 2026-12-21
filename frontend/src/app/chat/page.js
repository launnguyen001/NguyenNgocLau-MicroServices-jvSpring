"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { connectStomp } from "@/lib/stomp-client";
import Icon from "@/components/icons";
import { Alert, Avatar, Badge, Button, Card, EmptyState, LoadingPanel } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { api } from "@/lib/api";

export default function ChatPage() {
  const { session, isAuthenticated, ready } = useAuth();
  const [conversations, setConversations] = useState([]);
  const [selectedId, setSelectedId] = useState("");
  const [messages, setMessages] = useState([]);
  const [search, setSearch] = useState("");
  const [users, setUsers] = useState([]);
  const [content, setContent] = useState("");
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState("");
  const [searching, setSearching] = useState(false);
  const [groupMode, setGroupMode] = useState(false);
  const [groupName, setGroupName] = useState("");
  const [selectedUserIds, setSelectedUserIds] = useState([]);
  const [peerOnline, setPeerOnline] = useState(false);
  const [peerTyping, setPeerTyping] = useState(false);
  const [peerReadAt, setPeerReadAt] = useState(null);
  const messagesContainerRef = useRef(null);
  const stompSendRef = useRef(null);
  const typingTimerRef = useRef(null);
  const selectedIdRef = useRef("");

  const selected = useMemo(() => conversations.find((item) => item.id === selectedId) || null, [conversations, selectedId]);
  const peer = selected?.participants?.find((item) => item.userId !== session?.userId);
  useEffect(() => { selectedIdRef.current = selectedId; }, [selectedId]);
  useEffect(() => { if (typingTimerRef.current) window.clearTimeout(typingTimerRef.current); setPeerTyping(false); setPeerReadAt(null); }, [selectedId]);

  const loadConversations = useCallback(async () => {
    try {
      const result = await api.chat.get("/chat/conversations");
      setConversations(Array.isArray(result) ? result : []);
      const requestedRoom = new URLSearchParams(window.location.search).get("room");
      setSelectedId((current) => requestedRoom || current || result?.[0]?.id || "");
    } catch (e) { setError(e.message); }
    finally { setLoading(false); }
  }, []);

  useEffect(() => { if (isAuthenticated) loadConversations(); }, [isAuthenticated, loadConversations]);

  useEffect(() => {
    if (!selectedId) { setMessages([]); setPeerTyping(false); return; }
    let active = true;
    (async () => {
      try {
        const result = await api.chat.get(`/chat/conversations/${selectedId}/messages?page=0&size=60`);
        if (!active) return;
        const ordered = [...(result || [])].reverse();
        setMessages(ordered);
        await api.chat.patch(`/chat/conversations/${selectedId}/read`, {
          lastReadMessageId: ordered.at(-1)?.id || null,
        });
        window.dispatchEvent(new Event("chat:unread-refresh"));
        setConversations((items) => items.map((item) => item.id === selectedId ? { ...item, unreadCount: 0 } : item));
      } catch (e) { if (active) setError(e.message); }
    })();
    return () => { active = false; };
  }, [selectedId]);

  useEffect(() => {
    if (!session?.accessToken) return;
    const cleanup = connectStomp({
      url: process.env.NEXT_PUBLIC_CHAT_WS_URL || "ws://127.0.0.1:8086/ws",
      token: session.accessToken,
      destinations: ["/user/queue/chat"],
      onConnect: (send) => { stompSendRef.current = send; },
      onMessage: (_destination, body) => {
        const event = JSON.parse(body || "{}");
        if (event.type === "MESSAGE_CREATED" && event.message) {
          if (event.roomId === selectedIdRef.current) {
            setMessages((items) => items.some((m) => m.id === event.message.id) ? items : [...items, event.message]);
            api.chat.patch(`/chat/conversations/${event.roomId}/read`, { lastReadMessageId: event.message.id })
              .then(() => window.dispatchEvent(new Event("chat:unread-refresh")))
              .catch(() => {});
          }
          setConversations((items) => items.map((item) => item.id === event.roomId ? {
            ...item,
            lastMessagePreview: event.message.content,
            lastMessageAt: event.message.createdAt,
            unreadCount: event.roomId === selectedIdRef.current || event.actorId === session.userId
              ? 0 : (item.unreadCount || 0) + 1,
          } : item).sort((a, b) => new Date(b.lastMessageAt || b.updatedAt) - new Date(a.lastMessageAt || a.updatedAt)));
        } else if (event.roomId === selectedIdRef.current) {
          if (event.type === "TYPING") setPeerTyping(true);
          if (event.type === "STOP_TYPING") setPeerTyping(false);
          if (event.type === "PRESENCE_ONLINE") setPeerOnline(true);
          if (event.type === "PRESENCE_OFFLINE") setPeerOnline(false);
          if (event.type === "READ" && event.actorId !== session.userId) setPeerReadAt(event.occurredAt);
        }
      },
    });
    return () => {
      stompSendRef.current = null;
      if (typingTimerRef.current) window.clearTimeout(typingTimerRef.current);
      cleanup();
    };
  }, [session?.accessToken, session?.userId]);

  useEffect(() => {
    const container = messagesContainerRef.current;
    if (container) container.scrollTop = container.scrollHeight;
  }, [messages]);

  useEffect(() => {
    if (!peer?.userId) { setPeerOnline(false); return; }
    let active = true;
    api.chat.get(`/chat/presence/${peer.userId}`)
      .then((result) => { if (active) setPeerOnline(Boolean(result?.online)); })
      .catch(() => { if (active) setPeerOnline(false); });
    return () => { active = false; };
  }, [peer?.userId, selectedId]);

  async function searchUsers(event) {
    event.preventDefault();
    if (search.trim().length < 2) return;
    setSearching(true); setError("");
    try {
      const result = await api.chat.get(`/chat/users?q=${encodeURIComponent(search.trim())}&limit=20`);
      setUsers(result || []);
    } catch (e) { setError(e.message); }
    finally { setSearching(false); }
  }

  async function startConversation(user) {
    try {
      const room = await api.chat.post("/chat/conversations/direct", { participantId: user.userId });
      setConversations((items) => [room, ...items.filter((item) => item.id !== room.id)]);
      setSelectedId(room.id); setUsers([]); setSearch(""); setGroupMode(false);
    } catch (e) { setError(e.message); }
  }

  function toggleGroupUser(userId) {
    setSelectedUserIds((current) => current.includes(userId)
      ? current.filter((id) => id !== userId) : [...current, userId]);
  }

  async function createGroupConversation() {
    if (selectedUserIds.length < 2 || !groupName.trim()) return;
    try {
      const room = await api.chat.post("/chat/conversations/group", {
        name: groupName.trim(), participantIds: selectedUserIds,
      });
      setConversations((items) => [room, ...items.filter((item) => item.id !== room.id)]);
      setSelectedId(room.id); setUsers([]); setSearch(""); setGroupMode(false);
      setGroupName(""); setSelectedUserIds([]);
    } catch (e) { setError(e.message); }
  }

  function handleContentChange(event) {
    setContent(event.target.value);
    if (!selectedId || !stompSendRef.current) return;
    stompSendRef.current(`/app/chat/${selectedId}/typing`, { typing: true });
    if (typingTimerRef.current) window.clearTimeout(typingTimerRef.current);
    typingTimerRef.current = window.setTimeout(() => {
      stompSendRef.current?.(`/app/chat/${selectedId}/typing`, { typing: false });
    }, 1200);
  }

  async function sendMessage(event) {
    event.preventDefault();
    if (!content.trim() || !selectedId || sending) return;
    setSending(true); setError("");
    try {
      stompSendRef.current?.(`/app/chat/${selectedId}/typing`, { typing: false });
      const message = await api.chat.post(`/chat/conversations/${selectedId}/messages`, { content: content.trim() });
      setMessages((items) => items.some((m) => m.id === message.id) ? items : [...items, message]);
      setContent("");
      setConversations((items) => items.map((item) => item.id === selectedId ? {
        ...item, lastMessagePreview: message.content, lastMessageAt: message.createdAt, unreadCount: 0,
      } : item));
    } catch (e) { setError(e.message); }
    finally { setSending(false); }
  }

  if (!ready) return <div className="mx-auto max-w-6xl p-6"><LoadingPanel label="Đang tải phiên..." rows={3} /></div>;
  if (!isAuthenticated) return <div className="mx-auto max-w-3xl p-8"><EmptyState icon="message-circle" title="Đăng nhập để sử dụng Chat" description="Tin nhắn được gắn với tài khoản marketplace của bạn." /></div>;

  return (
    <div className="mx-auto max-w-7xl px-3 py-5 sm:px-6 lg:px-8">
      <div className="mb-5 flex items-center justify-between">
        <div><p className="text-xs font-bold uppercase tracking-widest text-brand-700">Communication</p><h1 className="text-2xl font-extrabold text-slate-900">Tin nhắn</h1><p className="mt-1 text-sm text-slate-500">Trao đổi trực tiếp với khách hàng, nhà bán và đội ngũ marketplace.</p></div>
        <Badge tone="green">Realtime</Badge>
      </div>
      {error && <Alert tone="danger" className="mb-4" onClose={() => setError("")}>{error}</Alert>}
      <Card className="grid min-h-[680px] overflow-hidden p-0 md:grid-cols-[320px_minmax(0,1fr)]">
        <aside className="border-b border-slate-200 md:border-b-0 md:border-r">
          <form onSubmit={searchUsers} className="border-b border-slate-100 p-4">
            <div className="mb-2 flex items-center justify-between gap-2"><label className="block text-xs font-semibold text-slate-600">Tìm người để nhắn tin</label><button type="button" onClick={() => {setGroupMode((v)=>!v);setSelectedUserIds([]);}} className="text-xs font-semibold text-brand-700 hover:underline">{groupMode ? "Nhắn riêng" : "Tạo nhóm"}</button></div>
            <div className="flex gap-2"><input className="input min-w-0" value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Tên hiển thị..." /><Button size="sm" loading={searching}><Icon name="search" size={15}/></Button></div>
            {groupMode && <div className="mt-3 space-y-2"><input className="input" value={groupName} onChange={(e)=>setGroupName(e.target.value)} placeholder="Tên nhóm..." /><div className="text-xs text-slate-500">Đã chọn {selectedUserIds.length} thành viên (cần ít nhất 2 người khác).</div><Button size="sm" block disabled={selectedUserIds.length<2||!groupName.trim()} onClick={createGroupConversation}>Tạo nhóm chat</Button></div>}
            {users.length > 0 && <div className="mt-3 space-y-1">{users.map((user) => <div key={user.userId} className="flex items-center gap-2 rounded-lg p-2 hover:bg-slate-50"><Avatar name={user.displayName} src={user.avatarUrl} size={32}/><span className="min-w-0 flex-1 truncate text-sm font-medium text-slate-700">{user.displayName}</span>{groupMode ? <button type="button" onClick={()=>toggleGroupUser(user.userId)} className={`rounded-lg px-2 py-1 text-xs font-semibold ${selectedUserIds.includes(user.userId)?"bg-brand-100 text-brand-800":"bg-slate-100 text-slate-600"}`}>{selectedUserIds.includes(user.userId)?"Đã chọn":"Thêm"}</button> : <button type="button" onClick={()=>startConversation(user)} className="rounded-lg p-2 text-brand-700 hover:bg-brand-50"><Icon name="message-circle" size={15}/></button>}</div>)}</div>}
          </form>
          <div className="border-b border-slate-100 px-4 py-3 text-xs font-bold uppercase tracking-wider text-slate-500">Hội thoại ({conversations.length})</div>
          <div className="max-h-[540px] overflow-y-auto">
            {loading ? <div className="p-4"><LoadingPanel rows={4}/></div> : conversations.length ? conversations.map((room) => {
              const other = room.participants?.find((item) => item.userId !== session?.userId);
              const title = room.roomType === "GROUP" ? room.name : other?.displayName || "Hội thoại";
              return <button type="button" key={room.id} onClick={() => setSelectedId(room.id)} className={`flex w-full items-center gap-3 border-b border-slate-50 px-4 py-3 text-left transition ${selectedId === room.id ? "bg-brand-50" : "hover:bg-slate-50"}`}>
                <Avatar name={title} src={other?.avatarUrl} size={40}/>
                <span className="min-w-0 flex-1"><span className="block truncate text-sm font-semibold text-slate-800">{title}</span><span className="mt-1 block truncate text-xs text-slate-500">{room.lastMessagePreview || "Chưa có tin nhắn"}</span></span>
                {room.unreadCount > 0 && <span className="rounded-full bg-brand-600 px-2 py-0.5 text-[10px] font-bold text-white">{room.unreadCount}</span>}
              </button>;
            }) : <div className="p-5"><EmptyState icon="message-circle" title="Chưa có hội thoại" description="Tìm một người dùng để bắt đầu trò chuyện." /></div>}
          </div>
        </aside>
        <section className="flex min-h-[600px] min-w-0 flex-col">
          {selected ? <>
            <header className="flex items-center gap-3 border-b border-slate-100 px-5 py-4"><Avatar name={selected.roomType === "GROUP" ? selected.name : peer?.displayName} src={peer?.avatarUrl} size={40}/><div className="min-w-0"><h2 className="truncate font-bold text-slate-900">{selected.roomType === "GROUP" ? selected.name : peer?.displayName || "Hội thoại"}</h2><p className="text-xs text-slate-500">{selected.roomType === "GROUP" ? `${selected.participants?.length || 0} thành viên` : peerOnline ? "Đang hoạt động" : "Ngoại tuyến"}</p></div></header>
            <div ref={messagesContainerRef} className="flex-1 space-y-3 overflow-y-auto bg-slate-50/70 p-4 sm:p-6">
              {messages.map((message, index) => { const mine = message.senderId === session?.userId; const lastMine = mine && !messages.slice(index + 1).some((item) => item.senderId === session?.userId); const seen = lastMine && peerReadAt && new Date(peerReadAt) >= new Date(message.createdAt); return <div key={message.id} className={`flex ${mine ? "justify-end" : "justify-start"}`}><div className={`max-w-[82%] rounded-2xl px-4 py-2.5 shadow-sm ${mine ? "rounded-br-md bg-brand-700 text-white" : "rounded-bl-md border border-slate-200 bg-white text-slate-800"}`}><p className="whitespace-pre-wrap break-words text-sm">{message.content}</p><p className={`mt-1 text-right text-[10px] ${mine ? "text-brand-100" : "text-slate-400"}`}>{new Date(message.createdAt).toLocaleTimeString([], {hour:"2-digit",minute:"2-digit"})}</p>{seen && <p className="mt-1 text-right text-[10px] text-brand-100">Đã xem</p>}</div></div>; })}
              {peerTyping && <div className="text-xs italic text-slate-500">Đang nhập tin nhắn...</div>}
            </div>
            <form onSubmit={sendMessage} className="flex items-end gap-2 border-t border-slate-100 bg-white p-3 sm:p-4"><textarea rows={1} className="textarea max-h-32 min-h-11 flex-1 resize-y" value={content} onChange={handleContentChange} onBlur={() => stompSendRef.current?.(`/app/chat/${selectedId}/typing`, { typing: false })} onKeyDown={(e) => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); sendMessage(e); } }} placeholder="Nhập tin nhắn..." /><Button type="submit" disabled={!content.trim() || sending} loading={sending}><Icon name="send" size={16}/> Gửi</Button></form>
          </> : <div className="flex flex-1 items-center justify-center p-8"><EmptyState icon="messages-square" title="Chọn một hội thoại" description="Chọn cuộc trò chuyện ở bên trái hoặc tìm người dùng để bắt đầu." /></div>}
        </section>
      </Card>
    </div>
  );
}
