"use client";
import { useMemo,useState } from "react";
import { Alert,Badge,Card,EmptyState,LoadingPanel,PageHeader,StatusBadge } from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { useSeller } from "@/lib/seller-context";
import { api,qs } from "@/lib/api";
import { formatDateTime,formatMoney } from "@/lib/format";
export default function SellerOrdersPage(){
 const {seller}=useSeller();
 const [busy,setBusy]=useState("");
 const [notice,setNotice]=useState("");
 const orders=useAsync(()=>api.order.get(qs("/orders/operations",{sellerId:seller?.id,page:0,size:100})),[seller?.id],Boolean(seller?.id));
 const shipping=useAsync(()=>api.shipping.get("/shipments/operations"),[seller?.id],Boolean(seller?.id));
 const shipments=useMemo(()=> (shipping.data||[]).filter(x=>x.sellerId===seller?.id),[shipping.data,seller?.id]);
 async function updateOrder(order,status){
  if(status==="CANCELLED"&&!window.confirm("Từ chối đơn hàng này và giải phóng reservation?"))return;
  setBusy(order.id);setNotice("");
  try{await api.order.patch(`/orders/operations/${order.id}/status`,{status});setNotice(status==="CONFIRMED"?"Đã xác nhận đơn hàng.":"Đã từ chối đơn hàng.");await orders.reload();}
  catch(error){setNotice(error.message);}
  finally{setBusy("");}
 }
 if(!seller)return null;
 return <div><PageHeader eyebrow="Vận hành nhà bán" title="Đơn hàng & vận chuyển" description="Đơn hàng chỉ hiển thị các SKU thuộc gian hàng đang chọn. Trạng thái shipment được đồng bộ từ GHN/GHTK."/>
  {notice&&<Alert tone="info" className="mt-5" onClose={()=>setNotice("")}>{notice}</Alert>}
  {(orders.error||shipping.error)&&<Alert tone="danger" className="mt-5">{orders.error?.message||shipping.error?.message}</Alert>}
  <div className="mt-5 grid gap-5 xl:grid-cols-2"><Card className="overflow-hidden"><div className="border-b border-slate-100 p-4 font-bold">Đơn hàng</div>{orders.loading?<div className="p-4"><LoadingPanel label="Đang tải đơn..." rows={3}/></div>:orders.data?.content?.length?<div className="divide-y divide-slate-100">{orders.data.content.map(order=><div key={order.id} className="p-4"><div className="flex justify-between gap-3"><b>#{order.id.slice(0,8)}</b><StatusBadge status={order.status}/></div><div className="mt-1 text-xs text-slate-500">{formatDateTime(order.createdAt)} · Khách hàng {order.customerId.slice(0,8)}</div>{order.items?.map(item=><div key={item.id} className="mt-2 flex justify-between gap-3 text-sm"><span>{item.skuLabel} × {item.quantity}</span><b>{formatMoney(Number(item.unitPrice)*item.quantity,item.currency)}</b></div>)}<div className="mt-3 text-xs text-slate-600">{order.deliveryAddress?.recipientName} · {order.deliveryAddress?.recipientPhone}<br/>{[order.deliveryAddress?.addressLine1,order.deliveryAddress?.ward,order.deliveryAddress?.district,order.deliveryAddress?.city].filter(Boolean).join(", ")}</div>{order.status==="PENDING"&&<div className="mt-3 flex justify-end gap-2"><button className="btn btn-secondary btn-sm" disabled={busy===order.id} onClick={()=>updateOrder(order,"CANCELLED")}>Từ chối</button><button className="btn btn-primary btn-sm" disabled={busy===order.id} onClick={()=>updateOrder(order,"CONFIRMED")}>Xác nhận đơn</button></div>}</div>)}</div>:<div className="p-5"><EmptyState title="Chưa có đơn hàng" description="Đơn có sản phẩm của gian hàng sẽ xuất hiện tại đây."/></div>}</Card>
  <Card className="overflow-hidden"><div className="border-b border-slate-100 p-4 font-bold">Shipment & tracking</div>{shipping.loading?<div className="p-4"><LoadingPanel label="Đang tải shipment..." rows={3}/></div>:shipments.length?<div className="divide-y divide-slate-100">{shipments.map(item=><div key={item.id} className="p-4"><div className="flex justify-between gap-3"><b>{item.provider} · #{item.id.slice(0,8)}</b><StatusBadge status={item.status}/></div><div className="mt-1 text-xs text-slate-500">Order {item.orderId} · {formatDateTime(item.updatedAt)}</div><div className="mt-2 text-sm">Phí vận chuyển: {formatMoney(item.shippingFee,"VND")}</div></div>)}</div>:<div className="p-5"><EmptyState title="Chưa có shipment" description="Shipment được tạo từ sự kiện OrderCreated."/></div>}</Card></div>
 </div>;
}