"use client";
import Link from "next/link";
import { useEffect, useState } from "react";
import { Alert,Button,Card,EmptyState,LoadingPanel,PageHeader,StatusBadge } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { useAsync } from "@/lib/hooks";
import { api,qs } from "@/lib/api";
import { formatDateTime,formatMoney } from "@/lib/format";
export default function CustomerOrdersPage(){
 const {session,ready,hasRole}=useAuth();
 const [busy,setBusy]=useState("");
 const [shipments,setShipments]=useState({});
 const [deliveryReasons,setDeliveryReasons]=useState({});
 const [statusHistory,setStatusHistory]=useState({});
 const orders=useAsync(()=>api.order.get(qs("/orders",{page:0,size:100})),[session?.userId],Boolean(session?.userId));
 useEffect(()=>{
  let cancelled=false;
  const list=orders.data?.content||[];
  Promise.all(list.map(async order=>{
   const needsTracking=["CONFIRMED","PACKING","READY","PICKUP","IN_TRANSIT","COMPLETED","RETURN","CANT_DELIVER"].includes(order.status);
   const needsReasons=true;
   const [shipmentResult,reasonResult,historyResult]=await Promise.allSettled([
    needsTracking?api.shipping.get("/shipments/orders/"+order.id):Promise.resolve(null),
    needsReasons?api.order.get("/orders/"+order.id+"/cant-deliver-reasons"):Promise.resolve([]),
    api.order.get("/orders/"+order.id+"/status-history")
   ]);
   return {
    id:order.id,
    shipment:shipmentResult.status==="fulfilled"?shipmentResult.value:null,
    reasons:reasonResult.status==="fulfilled"?reasonResult.value:[],
    history:historyResult.status==="fulfilled"?historyResult.value:[]
   };
  })).then(results=>{
   if(cancelled)return;
   setShipments(Object.fromEntries(results.map(item=>[item.id,item.shipment])));
   setDeliveryReasons(Object.fromEntries(results.map(item=>[item.id,item.reasons])));
   setStatusHistory(Object.fromEntries(results.map(item=>[item.id,item.history])));
  });
  return ()=>{cancelled=true;};
 },[orders.data]);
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
  <PageHeader eyebrow="Tài khoản" title="Đơn mua của tôi" description="Theo dõi trạng thái xử lý và các mốc vận chuyển do Admin cập nhật. Bạn chỉ có thể hủy trước khi hàng được tiếp nhận." actions={<Link href="/products" className="btn btn-secondary btn-sm">Tiếp tục mua sắm</Link>}/>
  {orders.error&&<Alert tone="danger" className="mt-5">{orders.error.message}</Alert>}
  {orders.loading?<div className="mt-5"><LoadingPanel label="Đang tải đơn hàng..." rows={4}/></div>:orders.data?.content?.length?<div className="mt-5 space-y-4">{orders.data.content.map(order=><Card key={order.id} className="overflow-hidden">
   <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 p-4"><div><div className="font-semibold text-slate-900">Đơn #{order.id.slice(0,8)}</div><div className="mt-1 text-xs text-slate-500">{formatDateTime(order.createdAt)} · Báo giá: {order.shippingProvider}</div></div><StatusBadge status={order.status}/></div>
   <div className="grid gap-4 p-4 md:grid-cols-[1fr_280px]"><div className="space-y-2">{order.items?.map(item=><div key={item.id} className="flex flex-wrap justify-between gap-3 text-sm"><span className="text-slate-700">{item.skuLabel} × {item.quantity}</span><span className="font-semibold">{formatMoney(Number(item.unitPrice)*item.quantity,item.currency)}</span></div>)}<div className="border-t border-slate-100 pt-3 text-xs leading-5 text-slate-500">{order.recipientName} · {order.recipientPhone}<br/>{[order.addressLine1,order.addressLine2,order.ward,order.district,order.city].filter(Boolean).join(", ")}</div></div>
    <div className="rounded-xl bg-slate-50 p-3"><div className="flex justify-between text-sm"><span className="text-slate-500">Tiền hàng</span><b>{formatMoney(order.subtotal,order.currency)}</b></div><div className="mt-1 flex justify-between text-sm"><span className="text-slate-500">Vận chuyển</span><b>{formatMoney(order.shippingFee,"VND")}</b></div><div className="mt-3 flex justify-between border-t border-slate-200 pt-3"><span className="font-semibold">Tổng</span><b>{formatMoney(Number(order.subtotal)+Number(order.shippingFee),order.currency)}</b></div>
     {["PENDING","CONFIRMED","PACKING","READY"].includes(order.status)&&<Button className="mt-3 w-full" variant="danger" size="sm" loading={busy===order.id} onClick={()=>cancel(order)}>Hủy đơn hàng</Button>}
     {shipments[order.id]?.status&&<p className="mt-3 text-xs text-slate-600">Trạng thái vận chuyển do Admin cập nhật: <b>{shipments[order.id].status}</b></p>}
     {deliveryReasons[order.id]?.length>0&&<div className="mt-3 rounded-lg border border-rose-200 bg-rose-50 p-3 text-xs text-rose-800">
      <b>Lý do hủy / không thể giao hàng</b>{deliveryReasons[order.id].some(reason=>reason.resolutionStatus==="PENDING")&&<p className="mt-1 font-semibold">Yêu cầu đang được xử lý; trạng thái hủy chỉ được chốt sau khi giải phóng tồn kho.</p>}
      {deliveryReasons[order.id].map(reason=><p key={reason.id} className="mt-1">{reason.reasonDescription} · Mã: {reason.reasonCode} · Trách nhiệm: {reason.responsibleParty} · Xử lý: {reason.resolutionStatus}</p>)}
     </div>}
     {statusHistory[order.id]?.length>0&&<div className="mt-3 rounded-lg border border-slate-200 bg-white p-3">
      <b className="text-xs text-slate-800">Lịch sử trạng thái</b>
      <ol className="mt-2 space-y-2">{statusHistory[order.id].map((entry,index)=><li key={index} className="border-l-2 border-slate-200 pl-3 text-xs">
       <div className="font-semibold text-slate-800">{entry.fromStatus||"—"} → {entry.toStatus}</div>
       <div className="text-slate-500">{entry.actorType} · {entry.eventType} · {formatDateTime(entry.createdAt)}</div>
       {entry.note&&<p className="mt-1 text-slate-600">{entry.note}</p>}
      </li>)}</ol>
     </div>}
     {["PICKUP","IN_TRANSIT","COMPLETED","CANT_DELIVER","RETURN"].includes(order.status)&&<p className="mt-3 text-xs text-slate-500">Đơn đã qua giai đoạn có thể hủy hoặc đã kết thúc; không thể hủy ở trạng thái này.</p>}
    </div></div>
  </Card>)}</div>:<Card className="mt-5 p-6"><EmptyState icon="box" title="Chưa có đơn hàng" description="Đơn hàng bạn đặt sẽ xuất hiện tại đây." action={<Link href="/products" className="btn btn-primary btn-sm">Khám phá sản phẩm</Link>}/></Card>}
 </div>;
}