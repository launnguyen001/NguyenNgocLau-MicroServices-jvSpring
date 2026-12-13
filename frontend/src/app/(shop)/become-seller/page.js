"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Alert, Button, Card, Field, Input } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { api } from "@/lib/api";

export default function BecomeSellerPage() {
  const router = useRouter();
  const { session, ready, refreshSession } = useAuth();
  const [values, setValues] = useState({ displayName: "", legalName: "", slug: "" });
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const update = key => event => setValues(v => ({ ...v, [key]: event.target.value }));
  async function submit(event) {
    event.preventDefault(); setBusy(true); setError("");
    try {
      await api.user.post("/sellers", {
        slug: values.slug.trim().toLowerCase(),
        displayName: values.displayName.trim(),
        legalName: values.legalName.trim() || null,
      });
      await refreshSession();
      router.replace("/seller");
    } catch (e) { setError(e.message || "Không thể tạo cửa hàng."); }
    finally { setBusy(false); }
  }
  if (!ready) return <div className="shop-container py-16 text-center">Đang kiểm tra tài khoản…</div>;
  if (!session) return <div className="shop-container py-16"><Card className="mx-auto max-w-lg p-8 text-center">
    <h1 className="text-xl font-bold">Đăng nhập để mở cửa hàng</h1>
    <p className="mt-2 text-sm text-slate-500">Cửa hàng sẽ được gắn với tài khoản đang đăng nhập.</p>
    <Link href="/login?next=%2Fbecome-seller" className="btn btn-primary mt-5">Đăng nhập</Link>
  </Card></div>;
  return <div className="shop-container py-12">
    <Card className="mx-auto max-w-2xl p-6 sm:p-9">
      <Link href="/account" className="text-sm font-semibold text-slate-500 hover:text-slate-900">← Tài khoản</Link>
      <h1 className="mt-5 text-2xl font-bold text-slate-900">Đăng ký nhà bán</h1>
      <p className="mt-2 text-sm leading-6 text-slate-500">User Service tạo seller profile và membership OWNER gắn với tài khoản hiện tại. Cửa hàng mới ở trạng thái PENDING/DRAFT, cần Admin xác minh trước khi đăng listing.</p>
      <form onSubmit={submit} className="mt-6 space-y-4">
        {error && <Alert tone="danger">{error}</Alert>}
        <Field label="Tên cửa hàng" required><Input value={values.displayName} onChange={update("displayName")} required maxLength={160} /></Field>
        <Field label="Slug cửa hàng" help="Dùng chữ thường, số và dấu gạch ngang; phải duy nhất." required>
          <Input value={values.slug} onChange={update("slug")} required maxLength={100} pattern="[a-z0-9]+(?:-[a-z0-9]+)*" placeholder="ten-cua-hang" />
        </Field>
        <Field label="Tên pháp lý"><Input value={values.legalName} onChange={update("legalName")} maxLength={200} /></Field>
        <Button type="submit" className="w-full" size="lg" loading={busy}>Tạo cửa hàng</Button>
      </form>
    </Card>
  </div>;
}
