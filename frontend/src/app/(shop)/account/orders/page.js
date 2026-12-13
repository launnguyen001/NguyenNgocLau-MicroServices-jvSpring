"use client";
import Link from "next/link";
import { useState } from "react";
import Icon from "@/components/icons";
import { Alert,Button,Card,EmptyState,LoadingPanel,PageHeader,StatusBadge } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { useAsync } from "@/lib/hooks";
import { api,qs } from "@/lib/api";
import { formatDateTime,formatMoney } from "@/lib/format";
export default function CustomerOrdersPage(){
 const {session,ready,hasRole}=useAuth();
 const [busy,setBusy]=useState("");
 const orders=useAsync(()=>api.order.get(qs("/orders",{page:0,size:100})),[session?.userId],Boolean(session?.userId));
 async function cancel(order){
  if(!window.confirm("Bạn chắc chắn muốn hủy đơn hàng này?"))return;
  setBusy(order.id);
  try{await api.order.post(`/orders/${order.id}/cancel`);await orders.reload();}
  catch(error){window.alert(error.message);}
  finally{setBusy("");}
 }
 if(!ready)return <div className="shop-container py-10"><LoadingPanel label="Đang tải..." rows={3}/></div>;
 if(!session||!hasRole("CUSTOMER"))return <div className="shop-container py-10"><Card className="p-6"><h1 className="text-xl font-bold">Đăng nhập tài khoản khách hàng</h1><Link href="/login?next=%2Faccount%2Forders" className="btn btn-primary mt-4">Đăng nhập</Link></Card></div>;
 return <div className="shop-container py-10">
  <PageHeader eyebrow="Tài khoản" title="Đơn mua của tôi" description="Theo dõi trạng thái xử lý, vận chuyển và hủy đơn trước khi bàn giao cho hãng vận chuyển." actions={<Link href="/products" className="btn btn-secondary btn-sm">Tiếp tục mua sắm</Link>}/>
  {orders.error&&<Alert tone="danger" className="mt-5">{orders.error.message}</Alert>}
  {orders.loading?<div className="mt-5"><LoadingPanel label="Đang tải đơn hàng..." rows={4}/></div>:orders.data?.content?.length?<div className="mt-5 space-y-4">{orders.data.content.map(order=><Card key={order.id} className="overflow-hidden">
   <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 p-4"><div><div className="font-semibold text-slate-900">Đơn #{order.id.slice(0,8)}</div><div className="mt-1 text-xs text-slate-500">{formatDateTime(order.createdAt)} · {order.shippingProvider}</div></div><StatusBadge status={order.status}/></div>
   <div className="grid gap-4 p-4 md:grid-cols-[1fr_280px]"><div className="space-y-2">{order.items?.map(item=><div key={item.id} className="flex flex-wrap justify-between gap-3 text-sm"><span className="text-slate-700">{item.skuLabel} × {item.quantity}</span><span className="font-semibold">{formatMoney(Number(item.unitPrice)*item.quantity,item.currency)}</span></div>)}<div className="border-t border-slate-100 pt-3 text-xs leading-5 text-slate-500">{order.recipientName} · {order.recipientPhone}<br/>{[order.addressLine1,order.addressLine2,order.ward,order.district,order.city].filter(Boolean).join(", ")}</div></div>
    <div className="rounded-xl bg-slate-50 p-3"><div className="flex justify-between text-sm"><span className="text-slate-500">Tiền hàng</span><b>{formatMoney(order.subtotal,order.currency)}</b></div><div className="mt-1 flex justify-between text-sm"><span className="text-slate-500">Vận chuyển</span><b>{formatMoney(order.shippingFee,"VND")}</b></div><div className="mt-3 flex justify-between border-t border-slate-200 pt-3"><span className="font-semibold">Tổng</span><b>{formatMoney(Number(order.subtotal)+Number(order.shippingFee),order.currency)}</b></div>
     {["PENDING","CONFIRMED"].includes(order.status)&&<Button className="mt-3 w-full" variant="danger" size="sm" loading={busy===order.id} onClick={()=>cancel(order)}>Hủy đơn hàng</Button>}
     {["IN_TRANSIT","DELIVERED","RETURNED"].includes(order.status)&&<p className="mt-3 text-xs text-slate-500">Trạng thái được đồng bộ từ Shipping Service và webhook hãng vận chuyển.</p>}
    </div></div>
  </Card>)}</div>:<Card className="mt-5 p-6"><EmptyState icon="package" title="Chưa có đơn hàng" description="Đơn hàng bạn đặt sẽ xuất hiện tại đây." action={<Link href="/products" className="btn btn-primary btn-sm">Khám phá sản phẩm</Link>}/></Card>}
 </div>;
}