"use client";

import Link from "next/link";
import { useState } from "react";
import Icon from "@/components/icons";
import {
  Alert,
  Card,
  EmptyState,
  LoadingPanel,
  PageHeader,
} from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatMoney } from "@/lib/format";

export default function CartPage() {
  const { session, ready, hasRole } = useAuth();
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState("");
  const cart = useAsync(
    () => api.order.get("/cart"),
    [session?.userId],
    Boolean(session?.userId),
  );
  const items = cart.data?.items || [];

  const update = async (item, quantity) => {
    setBusy(item.id);
    setNotice("");
    try {
      const next = await api.order.put(`/cart/lines/${item.id}`, { quantity });
      cart.setData(next);
    } catch (error) {
      setNotice(error.message);
    } finally {
      setBusy("");
    }
  };

  const remove = async (item) => {
    setBusy(item.id);
    setNotice("");
    try {
      const next = await api.order.delete(`/cart/lines/${item.id}`);
      cart.setData(next);
    } catch (error) {
      setNotice(error.message);
    } finally {
      setBusy("");
    }
  };

  const clear = async () => {
    if (!window.confirm("Xoá toàn bộ sản phẩm khỏi giỏ hàng?")) return;
    setBusy("all");
    setNotice("");
    try {
      const next = await api.order.delete("/cart");
      cart.setData(next);
    } catch (error) {
      setNotice(error.message);
    } finally {
      setBusy("");
    }
  };

  if (!ready) {
    return (
      <div className="shop-container py-10">
        <LoadingPanel label="Đang kiểm tra đăng nhập..." rows={2} />
      </div>
    );
  }

  if (!session || !hasRole("CUSTOMER")) {
    return (
      <div className="shop-container py-10">
        <Card className="p-6">
          <h1 className="text-xl font-bold">Cần tài khoản khách hàng</h1>
          <p className="mt-2 text-sm text-slate-500">
            Giỏ hàng được lưu trên tài khoản. Đăng nhập bằng tài khoản
            CLIENT/CUSTOMER để thêm sản phẩm và đặt hàng.
          </p>
          <Link
            className="btn btn-primary mt-4"
            href="/login?next=%2Fcart"
          >
            Đăng nhập
          </Link>
        </Card>
      </div>
    );
  }

  return (
    <div className="shop-container py-10">
      <PageHeader
        eyebrow="Mua sắm"
        title="Giỏ hàng"
        description="Giỏ hàng được lưu trong cơ sở dữ liệu theo tài khoản; mỗi SKU được nhóm theo nhà bán và kho xuất hàng khi thanh toán."
        actions={
          <div className="flex gap-2">
              <Link href="/flash-sales" className="btn btn-secondary btn-sm">
                Flash Sale
              </Link>
              <Link href="/products" className="btn btn-secondary btn-sm">
            Tiếp tục mua sắm
          </Link>
          </div>
        }
      />

      {notice && (
        <Alert tone="danger" className="mt-5" onClose={() => setNotice("")}>
          {notice}
        </Alert>
      )}
      {cart.error && (
        <Alert tone="danger" className="mt-5">
          {cart.error.message}
        </Alert>
      )}

      {cart.loading ? (
        <div className="mt-6">
          <LoadingPanel label="Đang tải giỏ hàng..." rows={3} />
        </div>
      ) : !items.length ? (
        <Card className="mt-6 p-6">
          <EmptyState
            icon="cart"
            title="Giỏ hàng đang trống"
            description="Chọn một SKU đang hoạt động từ trang chi tiết sản phẩm để bắt đầu."
            action={
              <Link href="/products" className="btn btn-primary btn-sm">
                Khám phá sản phẩm
              </Link>
            }
          />
        </Card>
      ) : (
        <div className="mt-6 grid gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
          <div className="space-y-3">
            {items.map((item) => (
              <Card key={item.id} className="flex flex-wrap items-center gap-4 p-4">
                <div className="min-w-0 flex-1">
                  <div className="font-semibold text-slate-900">
                    {item.productName}
                  </div>
                  <div className="mt-1 text-xs text-slate-500">
                    {item.listingTitle || "Listing"} · {item.skuLabel}
                  </div>
                  {item.flashSaleLineId && (
                    <div className={`mt-2 text-xs font-semibold ${item.flashSaleActive ? "text-rose-700" : "text-rose-500"}`}>
                      {item.flashSaleActive
                        ? `Flash Sale · còn ${item.availableQuantity} suất`
                        : "Flash Sale đã kết thúc hoặc tạm hết hàng"}
                    </div>
                  )}
                  <div className="mt-2 text-sm font-bold text-brand-700">
                    {formatMoney(item.price, item.currency)}
                  </div>
                  <div className="mt-1 text-xs text-slate-500">
                    {item.warehouseAddressId
                      ? "Đã gán kho xuất hàng"
                      : "SKU chưa gán kho — seller cần cấu hình trước khi giao hàng"}
                  </div>
                </div>
                <div className="flex items-center gap-2">
                  <button
                    className="btn btn-secondary btn-sm"
                    onClick={() => update(item, item.quantity - 1)}
                    disabled={item.quantity <= 1 || busy === item.id}
                  >
                    −
                  </button>
                  <span className="w-7 text-center text-sm font-semibold">
                    {item.quantity}
                  </span>
                  <button
                    className="btn btn-secondary btn-sm"
                    onClick={() => update(item, item.quantity + 1)}
                    disabled={item.quantity >= 99 || busy === item.id ||
                      (item.flashSaleLineId && (!item.flashSaleActive || item.quantity >= item.availableQuantity))}
                  >
                    +
                  </button>
                </div>
                <div className="w-28 text-right text-sm font-bold text-slate-900">
                  {formatMoney(
                    Number(item.price) * item.quantity,
                    item.currency,
                  )}
                </div>
                <button
                  className="btn btn-ghost btn-sm text-rose-600"
                  onClick={() => remove(item)}
                  disabled={busy === item.id}
                  aria-label="Xoá khỏi giỏ"
                >
                  <Icon name="trash" size={15} />
                </button>
              </Card>
            ))}
          </div>
          <Card className="h-fit p-5">
            <h2 className="font-bold text-slate-900">Tóm tắt</h2>
            <div className="mt-4 flex justify-between text-sm text-slate-500">
              <span>{cart.data?.itemCount || items.length} SKU</span>
              <span>{cart.data?.totalQuantity || 0} sản phẩm</span>
            </div>
            <div className="mt-4 flex justify-between border-t border-slate-100 pt-4">
              <span className="font-semibold text-slate-700">Tạm tính</span>
              <span className="font-extrabold text-slate-900">
                {cart.data?.currency
                  ? formatMoney(cart.data.subtotal, cart.data.currency)
                  : "Nhiều loại tiền tệ"}
              </span>
            </div>
            <p className="mt-2 text-xs leading-5 text-slate-500">
              Phí vận chuyển được báo giá theo từng nhà bán và kho xuất hàng tại
              bước thanh toán. Checkout hiện hỗ trợ VND.
            </p>
            <Link href="/checkout" className="btn btn-primary mt-5 w-full">
              Tiến hành đặt hàng <Icon name="arrowRight" size={16} />
            </Link>
            <button
              type="button"
              className="btn btn-ghost btn-sm mt-2 w-full text-slate-500"
              onClick={clear}
              disabled={busy === "all"}
            >
              Xoá toàn bộ giỏ hàng
            </button>
          </Card>
        </div>
      )}
    </div>
  );
}
