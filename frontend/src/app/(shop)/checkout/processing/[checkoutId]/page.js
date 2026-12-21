"use client";

import Image from "next/image";
import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { Alert, Button, Card, StatusBadge } from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { api } from "@/lib/api";
import { formatMoney } from "@/lib/format";

const CHECKOUT_ID_KEY = "nnl-marketplace.checkout-id";
const CHECKOUT_SKUS_KEY = "nnl-marketplace.checkout-skus";
const CHECKOUT_ATTEMPT_KEY = "nnl-marketplace.checkout-attempt";

function clearAttempt() {
  window.localStorage.removeItem(CHECKOUT_ID_KEY);
  window.localStorage.removeItem(CHECKOUT_SKUS_KEY);
  window.localStorage.removeItem(CHECKOUT_ATTEMPT_KEY);
}

async function clearPurchasedCartItems() {
  let skuIds = [];
  try {
    skuIds = JSON.parse(window.localStorage.getItem(CHECKOUT_SKUS_KEY) || "[]");
  } catch {
    skuIds = [];
  }
  await Promise.all(skuIds.map((skuId) => api.order.delete("/cart/items/" + skuId).catch(() => null)));
  clearAttempt();
}

export default function CheckoutProcessingPage() {
  const params = useParams();
  const router = useRouter();
  const { session, ready } = useAuth();
  const checkoutId = params.checkoutId;
  const [checkout, setCheckout] = useState(null);
  const [error, setError] = useState("");
  const [cancelBusy, setCancelBusy] = useState(false);
  const [cancelMessage, setCancelMessage] = useState("");
  const [lastCheckedAt, setLastCheckedAt] = useState(null);

  const refreshCheckout = useCallback(async () => {
    const latest = await api.order.get("/checkouts/" + encodeURIComponent(checkoutId));
    setCheckout(latest);
    setError("");
    setLastCheckedAt(new Date());
    if (latest.status === "PENDING") {
      await clearPurchasedCartItems();
    } else if (latest.status === "FAILED" || latest.status === "CANCELLED") {
      clearAttempt();
    }
    return latest;
  }, [checkoutId]);

  useEffect(() => {
    if (!ready) return;
    if (!session?.userId) {
      router.replace("/login?next=" + encodeURIComponent("/checkout/processing/" + checkoutId));
      return;
    }
    let stopped = false;
    let timer;
    const poll = async () => {
      try {
        const latest = await refreshCheckout();
        if (stopped) return;
        if (["PROCESSING", "CANCELLATION_PENDING"].includes(latest.status)) timer = window.setTimeout(poll, 2500);
      } catch (requestError) {
        if (stopped) return;
        setError(requestError?.message || "Chưa thể tải trạng thái checkout.");
        timer = window.setTimeout(poll, 4500);
      }
    };
    poll();
    return () => {
      stopped = true;
      if (timer) window.clearTimeout(timer);
    };
  }, [ready, session?.userId, router, checkoutId, refreshCheckout]);

  async function cancelCheckout() {
    if (!checkoutId || checkout?.status !== "PROCESSING") return;
    setCancelBusy(true);
    setCancelMessage("");
    try {
      const result = await api.order.post("/checkouts/" + checkoutId + "/cancel", {});
      setCheckout(result);
      setCancelMessage("Đã tiếp nhận yêu cầu hủy. Hệ thống đang hoàn tác các reservation đã được giữ.");
      if (result.status === "CANCELLED" || result.status === "FAILED") clearAttempt();
    } catch (requestError) {
      setCancelMessage(requestError?.message || "Không thể gửi yêu cầu hủy checkout.");
    } finally {
      setCancelBusy(false);
    }
  }

  const processing = !checkout || ["PROCESSING", "CANCELLATION_PENDING"].includes(checkout.status);
  const cancellationPending = checkout?.status === "CANCELLATION_PENDING";
  const succeeded = checkout?.status === "PENDING";
  const failed = checkout?.status === "FAILED";
  const cancelled = checkout?.status === "CANCELLED";

  return (
    <main className="shop-container py-8 sm:py-12">
      <div className="mx-auto max-w-4xl">
        <Card className="overflow-hidden">
          <div className="grid items-center gap-5 bg-slate-950 px-5 py-7 text-white sm:grid-cols-[1fr_1.05fr] sm:px-9 sm:py-9">
            <div className="order-2 sm:order-1">
              <div className="text-xs font-bold uppercase tracking-[0.2em] text-cyan-300">Marketplace fulfillment</div>
              <h1 className="mt-3 text-2xl font-bold leading-tight sm:text-3xl">
                {succeeded ? "Đã giữ hàng thành công!" : failed ? "Checkout chưa hoàn tất" : cancelled ? "Đã hủy checkout" : cancellationPending ? "Đang hoàn tác tồn kho" : "Đơn hàng của bạn đang được xử lý"}
              </h1>
              <p className="mt-3 max-w-md text-sm leading-6 text-slate-300">
                {succeeded
                  ? "Tồn kho của các sản phẩm đã được xác nhận. Đơn hàng đang chờ Seller tiếp nhận và chuẩn bị."
                  : failed
                    ? "Một hoặc nhiều sản phẩm không thể được giữ tồn kho. Giỏ hàng của bạn vẫn được giữ để thử lại."
                    : cancelled
                      ? "Checkout đã được hủy và các bước hoàn tác đã hoàn tất."
                      : cancellationPending
                        ? "Yêu cầu hủy đã được ghi nhận. Hệ thống đang giải phóng các reservation; trang sẽ tự cập nhật khi hoàn tất."
                        : "Cánh tay robot đang phối hợp các kiện hàng. Chúng tôi đang xác minh và giữ tồn kho từ từng nhà bán."}
              </p>
              <div className="mt-5 flex flex-wrap items-center gap-2">
                {checkout && <StatusBadge status={checkout.status} />}
                {processing && <span className="inline-flex items-center gap-2 text-xs text-cyan-200"><span className="h-2 w-2 animate-pulse rounded-full bg-cyan-300" /> Saga đang chạy</span>}
              </div>
            </div>
            <div className="order-1 overflow-hidden rounded-2xl border border-white/10 bg-slate-900 sm:order-2">
              <Image
                src="/images/checkout-robot.svg"
                alt="Cánh tay robot đang xếp các thùng hàng trên dây chuyền"
                width={1200}
                height={720}
                priority
                className="h-auto w-full"
              />
            </div>
          </div>

          <div className="p-5 sm:p-8">
            {error && <Alert tone="warning" title="Đang thử kết nối lại" className="mb-4">{error} Saga vẫn tiếp tục xử lý ở backend.</Alert>}
            {cancelMessage && <Alert tone="info" className="mb-4">{cancelMessage}</Alert>}

            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-4">
              <div>
                <div className="text-xs text-slate-500">Mã checkout</div>
                <div className="mt-1 font-mono text-sm font-semibold text-slate-900">{checkoutId}</div>
              </div>
              <div className="text-right">
                <div className="text-xs text-slate-500">Lần kiểm tra gần nhất</div>
                <div className="mt-1 text-sm text-slate-700">{lastCheckedAt ? lastCheckedAt.toLocaleTimeString("vi-VN") : "Đang kết nối..."}</div>
              </div>
            </div>

            {checkout && (
              <>
                <div className="mt-4 grid gap-3 sm:grid-cols-3">
                  <div className="rounded-xl bg-slate-50 p-3"><div className="text-xs text-slate-500">Tiền hàng</div><div className="mt-1 font-semibold">{formatMoney(checkout.subtotal, checkout.currency || "VND")}</div></div>
                  <div className="rounded-xl bg-slate-50 p-3"><div className="text-xs text-slate-500">Vận chuyển</div><div className="mt-1 font-semibold">{formatMoney(checkout.shippingTotal, "VND")}</div></div>
                  <div className="rounded-xl bg-slate-50 p-3"><div className="text-xs text-slate-500">Tổng checkout</div><div className="mt-1 font-semibold">{formatMoney(checkout.totalAmount, checkout.currency || "VND")}</div></div>
                </div>
                {checkout.sellerOrders?.length > 0 && (
                  <div className="mt-5">
                    <h2 className="text-sm font-bold text-slate-900">Tiến trình theo nhà bán</h2>
                    <div className="mt-2 divide-y divide-slate-100 rounded-xl border border-slate-200">
                      {checkout.sellerOrders.map((order) => (
                        <div key={order.id} className="flex flex-wrap items-center justify-between gap-2 px-3 py-3 text-sm">
                          <span>Seller {order.sellerId?.slice(0, 8)} · #{order.id.slice(0, 8)}</span>
                          <StatusBadge status={order.status} />
                        </div>
                      ))}
                    </div>
                  </div>
                )}
              </>
            )}

            <div className="mt-6 flex flex-col-reverse gap-2 sm:flex-row sm:justify-between">
              {checkout?.status === "PROCESSING" ? (
                <Button variant="danger" loading={cancelBusy} onClick={cancelCheckout}>Hủy checkout</Button>
              ) : processing ? (
                <span className="rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">Đang hoàn tất yêu cầu hủy…</span>
              ) : <Link href="/account/orders" className="btn btn-secondary">Theo dõi đơn hàng</Link>}
              <Link href="/" target="_blank" rel="noopener noreferrer" className="btn btn-primary">
                Tiếp tục mua sắm <span aria-hidden="true">↗</span>
              </Link>
            </div>
            <p className="mt-3 text-center text-xs leading-5 text-slate-500">
              Bạn có thể mở cửa hàng ở tab mới; trang này sẽ tiếp tục theo dõi kết quả Saga tự động.
            </p>
          </div>
        </Card>
      </div>
    </main>
  );
}
