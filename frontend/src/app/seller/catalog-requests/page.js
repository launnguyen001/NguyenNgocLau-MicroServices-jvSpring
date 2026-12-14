"use client";

import { useCallback, useEffect, useState } from "react";
import Icon from "@/components/icons";
import { Alert, Badge, Button, Card, PageHeader, StatusBadge } from "@/components/ui";
import { api } from "@/lib/api";
import { useSeller } from "@/lib/seller-context";
import { formatDateTime } from "@/lib/format";

function slugify(value) {
  return value.normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLowerCase()
    .replace(/đ/g,"d").replace(/[^a-z0-9]+/g,"-").replace(/^-|-$/g,"");
}

export default function SellerCatalogRequestsPage() {
  const { seller, role } = useSeller();
  const canSubmit = role === "OWNER" || role === "MANAGER";
  const [tab,setTab]=useState("brand");
  const [brand,setBrand]=useState({name:"",slug:"",description:""});
  const [category,setCategory]=useState({name:"",slug:"",description:"",parentCategoryId:""});
  const [categories,setCategories]=useState([]);
  const [submissions,setSubmissions]=useState([]);
  const [loading,setLoading]=useState(true);
  const [saving,setSaving]=useState(false);
  const [error,setError]=useState("");
  const [notice,setNotice]=useState("");

  const load=useCallback(async()=>{
    if(!seller?.id||!canSubmit){setLoading(false);return;}
    setLoading(true);
    try{
      const [mine,allCategories]=await Promise.all([
        api.product.get("/catalog-submissions/mine"),
        api.product.get("/categories?size=200&sort=name,asc"),
      ]);
      setSubmissions(Array.isArray(mine)?mine:[]);
      setCategories((allCategories?.content||[]).filter(x=>x.approvalStatus==="APPROVED"&&(x.active??x.isActive)!==false));
    }catch(e){setError(e.message);}
    finally{setLoading(false);}
  },[seller?.id,canSubmit]);
  useEffect(()=>{load();},[load]);

  async function submitBrand(event){
    event.preventDefault();setSaving(true);setError("");setNotice("");
    try{
      await api.product.post("/catalog-submissions/brands",{sellerId:seller.id,...brand});
      setBrand({name:"",slug:"",description:""});setNotice("Đã gửi đề xuất thương hiệu. Admin sẽ kiểm duyệt trước khi đưa vào catalog.");
      await load();
    }catch(e){setError(e.message);}finally{setSaving(false);}
  }
  async function submitCategory(event){
    event.preventDefault();setSaving(true);setError("");setNotice("");
    try{
      await api.product.post("/catalog-submissions/categories",{
        sellerId:seller.id,...category,parentCategoryId:category.parentCategoryId||null,displayOrder:0,
      });
      setCategory({name:"",slug:"",description:"",parentCategoryId:""});setNotice("Đã gửi đề xuất danh mục. Admin sẽ kiểm duyệt trước khi đưa vào catalog.");
      await load();
    }catch(e){setError(e.message);}finally{setSaving(false);}
  }

  if(!canSubmit)return <div className="mx-auto max-w-4xl p-8"><Alert tone="warning">Chỉ OWNER hoặc MANAGER có quyền gửi đề xuất catalog.</Alert></div>;
  return <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6">
    <PageHeader eyebrow="Seller catalog" title="Đề xuất thương hiệu & danh mục" description="Seller có thể đề xuất Brand và Category mới. Các đề xuất chỉ trở thành catalog dùng chung sau khi Admin phê duyệt." actions={<Button variant="secondary" onClick={load}><Icon name="refresh" size={15}/> Làm mới</Button>}/>
    {error&&<Alert tone="danger" className="mt-5" onClose={()=>setError("")}>{error}</Alert>}
    {notice&&<Alert tone="success" className="mt-5" onClose={()=>setNotice("")}>{notice}</Alert>}
    <div className="mt-6 grid gap-5 lg:grid-cols-2">
      <Card className="p-5">
        <div className="mb-4 flex items-center justify-between"><h2 className="font-bold text-slate-900">Đề xuất thương hiệu</h2><Badge tone="blue">Brand</Badge></div>
        <form onSubmit={submitBrand} className="space-y-3">
          <label className="block text-sm font-medium text-slate-700">Tên thương hiệu<input required maxLength={160} className="input mt-1" value={brand.name} onChange={e=>setBrand(v=>({...v,name:e.target.value,slug:v.slug||slugify(e.target.value)}))}/></label>
          <label className="block text-sm font-medium text-slate-700">Slug<input required maxLength={180} className="input mt-1" value={brand.slug} onChange={e=>setBrand(v=>({...v,slug:e.target.value}))}/></label>
          <label className="block text-sm font-medium text-slate-700">Mô tả<textarea rows={3} maxLength={4000} className="textarea mt-1" value={brand.description} onChange={e=>setBrand(v=>({...v,description:e.target.value}))}/></label>
          <Button type="submit" loading={saving} disabled={!brand.name.trim()||!brand.slug.trim()}><Icon name="send" size={15}/> Gửi đề xuất Brand</Button>
        </form>
      </Card>
      <Card className="p-5">
        <div className="mb-4 flex items-center justify-between"><h2 className="font-bold text-slate-900">Đề xuất danh mục</h2><Badge tone="blue">Category</Badge></div>
        <form onSubmit={submitCategory} className="space-y-3">
          <label className="block text-sm font-medium text-slate-700">Tên danh mục<input required maxLength={160} className="input mt-1" value={category.name} onChange={e=>setCategory(v=>({...v,name:e.target.value,slug:v.slug||slugify(e.target.value)}))}/></label>
          <label className="block text-sm font-medium text-slate-700">Slug<input required maxLength={180} className="input mt-1" value={category.slug} onChange={e=>setCategory(v=>({...v,slug:e.target.value}))}/></label>
          <label className="block text-sm font-medium text-slate-700">Danh mục cha<select className="input mt-1" value={category.parentCategoryId} onChange={e=>setCategory(v=>({...v,parentCategoryId:e.target.value}))}><option value="">Danh mục gốc</option>{categories.map(x=><option key={x.id} value={x.id}>{x.name}</option>)}</select></label>
          <label className="block text-sm font-medium text-slate-700">Mô tả<textarea rows={3} maxLength={4000} className="textarea mt-1" value={category.description} onChange={e=>setCategory(v=>({...v,description:e.target.value}))}/></label>
          <Button type="submit" loading={saving} disabled={!category.name.trim()||!category.slug.trim()}><Icon name="send" size={15}/> Gửi đề xuất Category</Button>
        </form>
      </Card>
    </div>
    <Card className="mt-6 overflow-hidden p-0">
      <div className="border-b border-slate-100 px-5 py-4"><h2 className="font-bold text-slate-900">Lịch sử đề xuất</h2><p className="mt-1 text-xs text-slate-500">Các yêu cầu đã gửi từ các cửa hàng mà tài khoản có quyền product:submit.</p></div>
      {loading?<div className="p-5">Đang tải...</div>:submissions.length?<div className="overflow-x-auto"><table className="data-table"><thead><tr><th>Loại</th><th>Tên</th><th>Trạng thái</th><th>Ngày gửi</th><th>Lý do từ chối</th></tr></thead><tbody>{submissions.map(item=><tr key={item.id}><td><Badge tone="slate">{item.resourceType}</Badge></td><td><div className="font-semibold text-slate-800">{item.name}</div><code className="text-xs text-slate-400">{item.slug}</code></td><td><StatusBadge status={item.status}/></td><td className="text-xs text-slate-500">{formatDateTime(item.submittedAt)}</td><td className="max-w-xs text-xs text-rose-600">{item.rejectionReason||"—"}</td></tr>)}</tbody></table></div>:<div className="p-8 text-center text-sm text-slate-500">Chưa có đề xuất nào.</div>}
    </Card>
  </div>;
}
