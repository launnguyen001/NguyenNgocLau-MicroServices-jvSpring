"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useEffect, useState } from "react";
import Icon from "@/components/icons";
import { Alert, Button, Card, Field, Input, buttonClass } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { useAsync } from "@/lib/hooks";
import { checkHealth } from "@/lib/api";

const DEMO_ACCOUNTS = [
  {
    role: "Quản trị viên",
    email: "admin@example.test",
    password: "demo-admin-123",
    tone: "violet",
    icon: "shield",
    description: "Toàn quyền catalog, listing, inventory và người dùng.",
  },
  {
    role: "Khách hàng",
    email: "customer@example.test",
    password: "demo-customer-123",
    tone: "green",
    icon: "user",
    description: "Duyệt sản phẩm, quản lý hồ sơ và gửi đánh giá.",
  },
  {
    role: "Nhà bán",
    email: "seller@example.test",
    password: "demo-seller-123",
    tone: "amber",
    icon: "store",
    description: "Quản lý listing, SKU, đánh giá và hồ sơ cửa hàng.",
  },
];

function defaultDestination(session) {
  if (!session) return "/";
  if ((session.roles || []).includes("ADMIN")) return "/admin";
  if ((session.roles || []).includes("SELLER")) return "/seller";
  return "/account";
}

function LoginContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const nextPath = searchParams.get("next") || "";
  const { login, session, ready, isAdmin } = useAuth();
  const [identifier, setIdentifier] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const health = useAsync(
    async () => {
      const [userService, productService] = await Promise.all([
        checkHealth("user"),
        checkHealth("product"),
      ]);
      return { userService, productService };
    },
    [],
  );

  useEffect(() => {
    if (ready && session) {
      const target = nextPath || defaultDestination(session);
      router.replace(target);
    }
  }, [ready, session, nextPath, router]);

  const submit = async (event) => {
    event.preventDefault();
    setSubmitting(true);
    setError("");
    try {
      const result = await login(identifier, password);
      const target = nextPath || defaultDestination(result);
      router.replace(target);
    } catch (err) {
      setError(err?.message || "Đăng nhập thất bại.");
    } finally {
      setSubmitting(false);
    }
  };

  const applyDemo = (account) => {
    setIdentifier(account.email);
    setPassword(account.password);
    setError("");
  };

  return (
    <div className="shop-container py-10 lg:py-16">
      <div className="grid overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-xl lg:grid-cols-[0.95fr_1.05fr]">
        <div className="gradient-mesh relative hidden p-10 lg:flex lg:flex-col lg:justify-between">
          <div>
            <Link href="/" className="flex items-center gap-2.5 text-white">
              <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-white/15 backdrop-blur">
                <Icon name="store" size={21} />
              </span>
              <span className="text-lg font-extrabold tracking-tight">
                NguyenNgocLau Market
              </span>
            </Link>
            <h1 className="mt-10 text-3xl font-black leading-tight tracking-tight text-white">
              Một tài khoản,
              <br />
              ba không gian vận hành.
            </h1>
            <p className="mt-4 max-w-sm text-sm leading-7 text-slate-300">
              Đăng nhập để mua sắm với tư cách khách hàng, quản lý catalog và
              người dùng trong trang quản trị, hoặc vận hành cửa hàng trong kênh
              người bán.
            </p>
            <div className="mt-8 space-y-3">
              {[
                ["Tách quyền theo JWT authorities", "shield"],
                ["Product Service :8081", "box"],
                ["User Service :8082", "users"],
              ].map(([label, icon]) => (
                <div
                  key={label}
                  className="flex items-center gap-3 rounded-xl border border-white/10 bg-white/10 px-4 py-3 text-sm text-slate-200 backdrop-blur"
                >
                  <Icon name={icon} size={17} className="text-brand-200" />
                  {label}
                </div>
              ))}
            </div>
          </div>
          <div className="text-xs text-slate-400">
            Demo credentials được seed bởi User Service ở môi trường phát triển.
          </div>
        </div>

        <div className="p-6 sm:p-10">
          <div className="mx-auto max-w-md">
            <div className="lg:hidden">
              <Link href="/" className="inline-flex items-center gap-2 text-slate-900">
                <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-brand-500 to-teal-700 text-white">
                  <Icon name="store" size={19} />
                </span>
                <span className="font-extrabold tracking-tight">NguyenNgocLau Market</span>
              </Link>
            </div>
            <h2 className="mt-8 text-2xl font-bold tracking-tight text-slate-900 lg:mt-0">
              Đăng nhập
            </h2>
            <p className="mt-1.5 text-sm text-slate-500">
              Sử dụng tài khoản demo hoặc tài khoản đã được tạo trong User Service.
            </p>

            <form onSubmit={submit} className="mt-6 space-y-4">
              {error && <Alert tone="danger">{error}</Alert>}
              <Field label="Email hoặc số điện thoại" required>
                <Input
                  type="text"
                  value={identifier}
                  onChange={(event) => setIdentifier(event.target.value)}
                  placeholder="you@example.com hoặc +84901234567"
                  autoComplete="username"
                  required
                />
              </Field>
              <Field label="Mật khẩu" required>
                <Input
                  type="password"
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                  placeholder="••••••••"
                  autoComplete="current-password"
                  required
                />
              </Field>
              <Button type="submit" loading={submitting} className="w-full" size="lg">
                Đăng nhập
              </Button>
            </form>

            <div className="mt-5 flex items-center justify-between text-xs text-slate-500">
              <span>Chưa có tài khoản?</span>
              <span>
                Bạn có thể tự đăng ký tài khoản mới tại{" "}
                <Link href="/register" className="font-semibold text-brand-700">
                  /register
                </Link>
              </span>
            </div>

            <div className="my-7 flex items-center gap-3">
              <span className="h-px flex-1 bg-slate-200" />
              <span className="text-[11px] font-semibold uppercase tracking-widest text-slate-400">
                Tài khoản demo
              </span>
              <span className="h-px flex-1 bg-slate-200" />
            </div>

            <div className="space-y-2">
              {DEMO_ACCOUNTS.map((account) => (
                <button
                  key={account.email}
                  type="button"
                  onClick={() => applyDemo(account)}
                  className="flex w-full items-center gap-3 rounded-xl border border-slate-200 bg-white px-3.5 py-3 text-left transition hover:border-brand-200 hover:bg-brand-50/40"
                >
                  <span
                    className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-lg ${
                      account.tone === "violet"
                        ? "bg-violet-50 text-violet-700"
                        : account.tone === "green"
                          ? "bg-emerald-50 text-emerald-700"
                          : "bg-amber-50 text-amber-700"
                    }`}
                  >
                    <Icon name={account.icon} size={18} />
                  </span>
                  <span className="min-w-0 flex-1">
                    <span className="flex items-center gap-2 text-sm font-semibold text-slate-900">
                      {account.role}
                      <span className="truncate font-normal text-slate-400">
                        {account.email}
                      </span>
                    </span>
                    <span className="mt-0.5 block truncate text-xs text-slate-500">
                      {account.description}
                    </span>
                  </span>
                  <Icon name="arrowRight" size={15} className="text-slate-400" />
                </button>
              ))}
            </div>

            <div className="mt-5 rounded-xl bg-slate-50 px-4 py-3 text-xs leading-5 text-slate-500">
              {health.data && (!health.data.userService || !health.data.productService) ? (
                <span className="flex items-start gap-2 text-amber-700">
                  <Icon name="alert" size={15} className="mt-0.5" />
                  {!health.data.userService && "User Service (:8082) chưa phản hồi. "}
                  {!health.data.productService && "Product Service (:8081) chưa phản hồi. "}
                  Hãy khởi động backend trước khi đăng nhập.
                </span>
              ) : health.loading ? (
                "Đang kiểm tra kết nối backend…"
              ) : (
                <span className="flex items-start gap-2 text-emerald-700">
                  <Icon name="check" size={15} className="mt-0.5" />
                  Cả hai backend đang hoạt động. Request được proxy qua Next.js.
                </span>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}

export default function LoginPage() {
  return (
    <Suspense
      fallback={
        <div className="shop-container py-16">
          <Card className="p-10 text-center text-sm text-slate-500">
            Đang tải trang đăng nhập…
          </Card>
        </div>
      }
    >
      <LoginContent />
    </Suspense>
  );
}
