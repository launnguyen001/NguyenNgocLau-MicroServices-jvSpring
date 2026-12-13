"use client";
import Link from "next/link";
import { useEffect, useState } from "react";
import Icon from "@/components/icons";
import { Button, Card, EmptyState, PageHeader } from "@/components/ui";
import { formatMoney } from "@/lib/format";
const CART_KEY="nnl-marketplace.cart";
export default function CartPage(){
 const [items,setItems]=useState([]);
 useEffect(()=>{try{setItems(JSON.parse(window.localStorage.getItem(CART_KEY)||"[]"));}catch{setItems([]);}},[]);
 const persist=(next)=>{setItems(next);window.localStorage.setItem(CART_KEY,JSON.stringify(next));};
 const update=(skuId,quantity)=>persist(items.map(i=>i.skuId===skuId?{...i,quantity:Math.max(1,Math.min(99,quantity))}:i));
 const remove=(skuId)=>persist(items.filter(i=>i.skuId!==skuId));
 const total=items.reduce((sum,i)=>sum+Number(i.price)*i.quantity,0);
 return <div className="shop-container py-10">
  <PageHeader eyebrow="Mua sắm" title="Giỏ hàng" description="Các SKU được nhóm theo nhà bán khi thanh toán." actions={<Link href="/products" className="btn btn-secondary btn-sm">Tiếp tục mua sắm</Link>}/>
  {!items.length?<Card className="mt-6 p-6"><EmptyState icon="shoppingCart" title="Giỏ hàng đang trống" description="Chọn một SKU đang hoạt động từ trang chi tiết sản phẩm để bắt đầu." action={<Link href="/products" className="btn btn-primary btn-sm">Khám phá sản phẩm</Link>}/></Card>:
   <div className="mt-6 grid gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
    <div className="space-y-3">{items.map(item=><Card key={item.skuId} className="flex flex-wrap items-center gap-4 p-4">
      <div className="min-w-0 flex-1"><div className="font-semibold text-slate-900">{item.productName}</div><div className="mt-1 text-xs text-slate-500">{item.listingTitle||"Listing"} · {item.skuLabel}</div><div className="mt-2 text-sm font-bold text-brand-700">{formatMoney(item.price,item.currency)}</div></div>
      <div className="flex items-center gap-2"><button className="btn btn-secondary btn-sm" onClick={()=>update(item.skuId,item.quantity-1)} disabled={item.quantity<=1}>−</button><span className="w-7 text-center text-sm font-semibold">{item.quantity}</span><button className="btn btn-secondary btn-sm" onClick={()=>update(item.skuId,item.quantity+1)} disabled={item.quantity>=99}>+</button></div>
      <div className="w-28 text-right text-sm font-bold text-slate-900">{formatMoney(Number(item.price)*item.quantity,item.currency)}</div>
      <button className="btn btn-ghost btn-sm text-rose-600" onClick={()=>remove(item.skuId)} aria-label="Xoá khỏi giỏ"><Icon name="trash" size={15}/></button>
    </Card>)}</div>
    <Card className="h-fit p-5"><h2 className="font-bold text-slate-900">Tóm tắt</h2><div className="mt-4 flex justify-between text-sm text-slate-500"><span>{items.length} SKU</span><span>{items.reduce((n,i)=>n+i.quantity,0)} sản phẩm</span></div><div className="mt-4 flex justify-between border-t border-slate-100 pt-4"><span className="font-semibold text-slate-700">Tạm tính</span><span className="font-extrabold text-slate-900">{formatMoney(total,"VND")}</span></div><p className="mt-2 text-xs leading-5 text-slate-500">Phí vận chuyển được báo giá theo từng nhà bán tại bước thanh toán. Giỏ hàng hiện hỗ trợ VND.</p><Link href="/checkout" className="btn btn-primary mt-5 w-full">Tiến hành đặt hàng <Icon name="arrowRight" size={16}/></Link></Card>
   </div>}
 </div>;
}