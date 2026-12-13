"use client";
import Link from "next/link";
import { useEffect,useMemo,useState } from "react";
import Icon from "@/components/icons";
import { Alert,Button,Card,LoadingPanel,PageHeader,Select } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatMoney } from "@/lib/format";
const CART_KEY="nnl-marketplace.cart";
export default function CheckoutPage(){
 const {session,ready,hasRole}=useAuth();
 const [cart,setCart]=useState([]);
 const [addressId,setAddressId]=useState("");
 const [weight,setWeight]=useState(500);
 const [saving,setSaving]=useState(false);
 const [message,setMessage]=useState("");
 const [created,setCreated]=useState([]);
 useEffect(()=>{try{setCart(JSON.parse(window.localStorage.getItem(CART_KEY)||"[]"));}catch{setCart([]);}},[]);
 const addresses=useAsync(()=>api.user.get(`/users/${session.userId}/addresses`),[session?.userId],Boolean(session?.userId));
 const sellerKey=useMemo(()=>[...new Set(cart.map(i=>i.sellerId))].sort().join(","),[cart]);
 const sellerAddresses=useAsync(async()=>{
  const ids=sellerKey.split(",").filter(Boolean);
  const values=await Promise.all(ids.map(async id=>({sellerId:id,addresses:await api.user.get(`/sellers/${id}/addresses`)})));
  return values;
 },[sellerKey],Boolean(sellerKey));
 useEffect(()=>{const list=addresses.data||[];if(!addressId&&list.length){setAddressId((list.find(a=>a.defaultShipping)||list[0]).id);}},[addresses.data,addressId]);
 const groups=useMemo(()=>{
  const map=new Map();for(const item of cart){const key=`${item.sellerId}:${item.currency}`;if(!map.has(key))map.set(key,{sellerId:item.sellerId,currency:item.currency,items:[]});map.get(key).items.push(item);}return [...map.values()];
 },[cart]);
 const chosenAddress=(addresses.data||[]).find(a=>a.id===addressId);
 const sellerAddressMap=new Map((sellerAddresses.data||[]).map(x=>[x.sellerId,x.addresses||[]]));
 async function placeOrders(){
  setSaving(true);setMessage("");setCreated([]);
  const address=chosenAddress;
  if(!address){setMessage("Hãy chọn địa chỉ nhận hàng.");setSaving(false);return;}
  if(groups.some(g=>g.currency!=="VND")){setMessage("Checkout carrier hiện chỉ hỗ trợ VND.");setSaving(false);return;}
  let attempt=window.localStorage.getItem("nnl-marketplace.checkout-attempt");
  if(!attempt){attempt=crypto.randomUUID();window.localStorage.setItem("nnl-marketplace.checkout-attempt",attempt);}
  const successful=[];
  const failures=[];
  for(const group of groups){
   const warehouse=(sellerAddressMap.get(group.sellerId)||[]).find(a=>a.addressType==="WAREHOUSE"||a.addressType==="BUSINESS");
   if(!warehouse){failures.push({sellerId:group.sellerId,error:"Nhà bán chưa khai báo địa chỉ kho/kinh doanh."});continue;}
   const subtotal=group.items.reduce((sum,i)=>sum+Number(i.price)*i.quantity,0);
   const pickupProvince=warehouse.city||warehouse.region;
   const destinationProvince=address.city||address.region;
   if(!pickupProvince||!warehouse.district||!warehouse.ward||!destinationProvince||!address.district||!address.addressLine1||!address.ward){failures.push({sellerId:group.sellerId,error:"Địa chỉ kho hoặc địa chỉ nhận hàng thiếu tỉnh/thành, phường/xã hoặc địa chỉ dòng 1."});continue;}
   const body={
    addressId,
    items:group.items.map(i=>({skuId:i.skuId,quantity:i.quantity})),
    shipping:{
     provider:"GHTK",
     pickupProvince,pickupDistrict:warehouse.district||"",pickupWard:warehouse.ward||"",pickupAddress:[warehouse.addressLine1,warehouse.addressLine2].filter(Boolean).join(", "),
     destinationProvince,destinationDistrict:address.district||"",destinationWard:address.ward,destinationAddress:[address.addressLine1,address.addressLine2].filter(Boolean).join(", "),
     weightGrams:Math.max(100,Number(weight)||500)*group.items.reduce((n,i)=>n+i.quantity,0),
     declaredValueVnd:Math.round(subtotal),lengthCm:20,widthCm:15,heightCm:10
    }
   };
   try{
    const order=await api.order.post("/orders",body,{headers:{"Idempotency-Key":`checkout:${attempt}:${group.sellerId}:${group.currency}`}});
    successful.push(order);
   }catch(error){failures.push({sellerId:group.sellerId,error:error.message});}
  }
  setCreated(successful);
  if(successful.length){
   const done=new Set(successful.flatMap(order=>order.items.map(i=>i.skuId)));
   const remaining=cart.filter(i=>!done.has(i.skuId));
   setCart(remaining);window.localStorage.setItem(CART_KEY,JSON.stringify(remaining));
   if(!remaining.length)window.localStorage.removeItem("nnl-marketplace.checkout-attempt");
  }
  setMessage(failures.length? `Đã tạo ${successful.length} đơn; còn ${failures.length} nhóm nhà bán chưa đặt được. Kiểm tra lỗi bên dưới.`:`Đặt hàng thành công: ${successful.length} đơn theo nhà bán.`);
  setSaving(false);
 }
 if(!ready)return <div className="shop-container py-10"><LoadingPanel label="Đang kiểm tra đăng nhập..." rows={2}/></div>;
 if(!session||!hasRole("CUSTOMER"))return <div className="shop-container py-10"><Card className="p-6"><h1 className="text-xl font-bold">Cần tài khoản khách hàng</h1><p className="mt-2 text-sm text-slate-500">Đăng nhập bằng tài khoản CLIENT/CUSTOMER để đặt hàng.</p><Link className="btn btn-primary mt-4" href="/login?next=%2Fcheckout">Đăng nhập</Link></Card></div>;
 if(!cart.length&&!created.length)return <div className="shop-container py-10"><Card className="p-6"><h1 className="text-xl font-bold">Không có sản phẩm để thanh toán</h1><Link href="/cart" className="btn btn-secondary mt-4">Quay lại giỏ hàng</Link></Card></div>;
 return <div className="shop-container py-10">
  <PageHeader eyebrow="Checkout" title="Xác nhận đơn hàng" description="Mỗi nhà bán được tạo thành một đơn riêng để báo giá vận chuyển từ đúng kho xuất hàng."/>
  {message&&<Alert className="mt-5" tone={created.length?"success":"warning"}>{message}</Alert>}
  {addresses.error&&<Alert className="mt-5" tone="danger">{addresses.error.message}</Alert>}
  {sellerAddresses.error&&<Alert className="mt-5" tone="danger">Không đọc được địa chỉ kho của nhà bán: {sellerAddresses.error.message}</Alert>}
  <div className="mt-6 grid gap-5 lg:grid-cols-[1fr_360px]">
   <Card className="space-y-5 p-5">
    <div><h2 className="font-bold">Địa chỉ nhận hàng</h2>{addresses.loading?<LoadingPanel label="Đang tải địa chỉ..." rows={2}/>:<Select className="mt-2" value={addressId} onChange={e=>setAddressId(e.target.value)}><option value="">Chọn địa chỉ</option>{(addresses.data||[]).map(a=><option key={a.id} value={a.id}>{a.recipientName} · {a.city}, {a.district} · {a.addressLine1}{a.defaultShipping?" (Mặc định)":""}</option>)}</Select>}{!addresses.loading&&!addresses.data?.length&&<p className="mt-2 text-sm text-rose-600">Bạn chưa có địa chỉ giao hàng. Hãy thêm tại <Link className="underline" href="/account">Tài khoản</Link>.</p>}</div>
    <div><h2 className="font-bold">Đóng gói</h2><label className="label mt-2">Khối lượng ước tính mỗi sản phẩm (gram)</label><input className="input max-w-xs" type="number" min="100" value={weight} onChange={e=>setWeight(e.target.value)}/><p className="field-help">Kích thước mặc định 20 × 15 × 10 cm. Seller cần cấu hình trọng lượng/kích thước thực tế để có phí vận chuyển chính xác.</p></div>
    <div><h2 className="font-bold">Nhà bán và sản phẩm</h2><div className="mt-3 space-y-3">{groups.map(g=><div key={g.sellerId+g.currency} className="rounded-xl border border-slate-200 p-3"><div className="font-semibold text-slate-900">Seller {g.sellerId.slice(0,8)}</div>{g.items.map(i=><div key={i.skuId} className="mt-2 flex justify-between gap-3 text-sm"><span>{i.productName} · {i.skuLabel} × {i.quantity}</span><span>{formatMoney(Number(i.price)*i.quantity,i.currency)}</span></div>)}<div className="mt-2 text-xs text-slate-500">Nguồn hàng: {(sellerAddressMap.get(g.sellerId)||[]).find(a=>a.addressType==="WAREHOUSE"||a.addressType==="BUSINESS")?"Đã có địa chỉ kho":"Chưa có địa chỉ kho"}</div></div>)}</div></div>
   </Card>
   <Card className="h-fit p-5"><h2 className="font-bold">Tổng thanh toán</h2><div className="mt-3 flex justify-between text-sm text-slate-500"><span>Số đơn dự kiến</span><span>{groups.length}</span></div><div className="mt-3 flex justify-between text-sm text-slate-500"><span>Tạm tính hàng hoá</span><span>{formatMoney(cart.reduce((s,i)=>s+Number(i.price)*i.quantity,0),"VND")}</span></div><p className="mt-3 text-xs leading-5 text-slate-500">Phí vận chuyển được lấy trực tiếp từ GHTK cho từng seller. Hệ thống sẽ tạo từng đơn riêng theo nhà bán; nếu một nhóm thất bại, nhóm còn lại vẫn được giữ trong giỏ.</p><Button className="mt-5 w-full" loading={saving} disabled={!cart.length||addresses.loading||sellerAddresses.loading||!addressId} onClick={placeOrders}>Đặt hàng ngay <Icon name="arrowRight" size={16}/></Button>{created.length>0&&<Link href="/account/orders" className="btn btn-secondary mt-2 w-full">Xem đơn hàng đã tạo</Link>}</Card>
  </div>
  {created.length>0&&<Card className="mt-5 p-5"><h2 className="font-bold">Đơn hàng đã tạo</h2>{created.map(o=><div key={o.id} className="mt-2 flex justify-between text-sm"><span className="font-mono">{o.id}</span><span>{o.status}</span></div>)}</Card>}
 </div>;
}