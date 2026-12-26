"use client";

import Image from "next/image";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import Icon from "@/components/icons";
import { Alert, Button, Card, Field, Input } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";

export default function RegisterPage() {
  const router = useRouter();
  const { register } = useAuth();
  const [values, setValues] = useState({ displayName: "", email: "", phoneE164: "", password: "", confirmPassword: "" });
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const update = (key) => (event) => setValues(previous => ({ ...previous, [key]: event.target.value }));

  async function submit(event) {
    event.preventDefault(); setError("");
    if (!values.email.trim() && !values.phoneE164.trim()) {
      setError("Vui lòng cung cấp email hoặc số điện thoại."); return;
    }
    if (values.password !== values.confirmPassword) {
      setError("Mật khẩu xác nhận không khớp."); return;
    }
    setBusy(true);
    try {
      await register(values);
      router.replace("/account");
    } catch (e) { setError(e.message || "Không thể tạo tài khoản."); }
    finally { setBusy(false); }
  }

  return (
    <div className="shop-container py-12">
      <Card className="mx-auto max-w-xl p-6 sm:p-9">
        <Link href="/" aria-label="SilkRoad V3 - Trang chủ" className="inline-flex items-center gap-3 text-sm font-semibold text-slate-500 hover:text-slate-900">
          <Icon name="arrowLeft" size={15} />
          <Image src="/images/silkroad-v3-logo.svg" alt="SilkRoad V3" width={520} height={190} className="block h-8 w-auto" />
        </Link>
        <h1 className="mt-6 text-2xl font-bold text-slate-900">Tạo tài khoản</h1>
        <p className="mt-2 text-sm leading-6 text-slate-500">Đăng ký tài khoản CUSTOMER. Sau khi đăng ký, bạn có thể tạo cửa hàng hoặc nhận lời mời tham gia seller.</p>
        <form onSubmit={submit} className="mt-6 space-y-4">
          {error && <Alert tone="danger">{error}</Alert>}
          <Field label="Tên hiển thị" required>
            <Input value={values.displayName} onChange={update("displayName")} required maxLength={120} autoComplete="name" />
          </Field>
          <Field label="Email" help="Có thể để trống nếu đăng ký bằng số điện thoại.">
            <Input type="email" value={values.email} onChange={update("email")} autoComplete="email" placeholder="you@example.com" />
          </Field>
          <Field label="Số điện thoại E.164" help="Ví dụ +84901234567. Có thể để trống nếu dùng email.">
            <Input value={values.phoneE164} onChange={update("phoneE164")} pattern="^\+[1-9][0-9]{7,14}$" placeholder="+84901234567" autoComplete="tel" />
          </Field>
          <Field label="Mật khẩu" help="Từ 10 đến 72 ký tự." required>
            <Input type="password" value={values.password} onChange={update("password")} minLength={10} maxLength={72} required autoComplete="new-password" />
          </Field>
          <Field label="Xác nhận mật khẩu" required>
            <Input type="password" value={values.confirmPassword} onChange={update("confirmPassword")} minLength={10} maxLength={72} required autoComplete="new-password" />
          </Field>
          <Button type="submit" className="w-full" size="lg" loading={busy}>Đăng ký</Button>
        </form>
        <p className="mt-5 text-center text-sm text-slate-500">Đã có tài khoản? <Link href="/login" className="font-semibold text-brand-700">Đăng nhập</Link></p>
      </Card>
    </div>
  );
}
