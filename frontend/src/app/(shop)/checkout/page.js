"use client";

import Link from "next/link";
import { useEffect, useMemo, useState } from "react";
import Icon from "@/components/icons";
import {
  Alert,
  Button,
  Card,
  LoadingPanel,
  PageHeader,
  Select,
} from "@/components/ui";
import { useAuth } from "@/lib/auth-context";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { formatMoney } from "@/lib/format";

export default function CheckoutPage() {
  const { session, ready, hasRole } = useAuth();
  const [addressId, setAddressId] = useState("");
  const [weight, setWeight] = useState(500);
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState("");
  const [created, setCreated] = useState([]);
  const [failures, setFailures] = useState([]);
  const [quoteState, setQuoteState] = useState(null);
  const [quoteBusy, setQuoteBusy] = useState(false);
  const [clock, setClock] = useState(0);

  useEffect(() => {
    const update = () => setClock(Date.now());
    update();
    const timer = window.setInterval(update, 15000);
    return () => window.clearInterval(timer);
  }, []);

  const cartQuery = useAsync(
    () => api.order.get("/cart"),
    [session?.userId],
    Boolean(session?.userId),
  );
  const cart = useMemo(() => cartQuery.data?.items || [], [cartQuery.data]);
  const addresses = useAsync(
    () => api.user.get("/me/addresses"),
    [session?.userId],
    Boolean(session?.userId),
  );

  useEffect(() => {
    const list = addresses.data || [];
    if (!addressId && list.length) {
      setAddressId((list.find((a) => a.defaultShipping) || list[0]).id);
    }
  }, [addresses.data, addressId]);

  const groups = useMemo(() => {
    const map = new Map();
    for (const item of cart) {
      const warehouseKey = item.warehouseAddressId || "default";
      const key = `${item.sellerId}:${warehouseKey}:${item.currency}`;
      if (!map.has(key)) {
        map.set(key, {
          key,
          sellerId: item.sellerId,
          currency: item.currency,
          warehouseAddressId: item.warehouseAddressId,
          items: [],
        });
      }
      map.get(key).items.push(item);
    }
    return [...map.values()];
  }, [cart]);

  const groupSignature = JSON.stringify(groups.map((group) => ({
    key: group.key,
    items: group.items.map((item) => ({ skuId: item.skuId, quantity: item.quantity })),
  })));
  const quoteKey = JSON.stringify({ addressId, weight, groupSignature });
  const pickupAddressQuery = useAsync(
    async () => Promise.all(groups.map(async (group) => {
      if (!group.warehouseAddressId) return { groupKey: group.key, address: null, error: "SKU chưa được gán địa chỉ kho." };
      try {
        const address = await api.user.get(
          `/sellers/${group.sellerId}/addresses/pickup?addressId=${encodeURIComponent(group.warehouseAddressId)}`,
        );
        return { groupKey: group.key, address, error: null };
      } catch (error) {
        return { groupKey: group.key, address: null, error: error.message };
      }
    })),
    [groupSignature],
    Boolean(groups.length),
  );
  const pickupByGroup = useMemo(
    () => new Map((pickupAddressQuery.data || []).map((entry) => [entry.groupKey, entry])),
    [pickupAddressQuery.data],
  );

  const chosenAddress = (addresses.data || []).find((a) => a.id === addressId);
  const currentQuoteState = quoteState?.key === quoteKey ? quoteState : null;
  const quoteReady = Boolean(
    currentQuoteState &&
    currentQuoteState.failures.length === 0 &&
    currentQuoteState.results.length === groups.length &&
    currentQuoteState.results.every((entry) => new Date(entry.quote.expiresAt).getTime() > clock),
  );
  const shippingTotal = quoteReady
    ? currentQuoteState.results.reduce((total, entry) => total + entry.quote.amount, 0)
    : null;

  function quoteRequestFor(group, pickup) {
    const quantity = group.items.reduce((total, item) => total + item.quantity, 0);
    const subtotal = group.items.reduce((total, item) => total + Number(item.price) * item.quantity, 0);
    const pickupProvince = pickup.city || pickup.region;
    const destinationProvince = chosenAddress?.city || chosenAddress?.region;
    const pickupAddress = [pickup.addressLine1, pickup.addressLine2].filter(Boolean).join(", ");
    const destinationAddress = [chosenAddress?.addressLine1, chosenAddress?.addressLine2].filter(Boolean).join(", ");
    const required = [
      [pickupProvince, "Tỉnh/thành lấy hàng của kho"],
      [pickup.ward, "Phường/xã của kho"],
      [pickupAddress, "Địa chỉ chi tiết của kho"],
      [destinationProvince, "Tỉnh/thành nhận hàng"],
      [chosenAddress?.ward, "Phường/xã nhận hàng"],
      [destinationAddress, "Địa chỉ chi tiết nhận hàng"],
    ];
    const missing = required.find(([value]) => !String(value || "").trim());
    if (missing) throw new Error(`Thiếu ${missing[1]}. Hãy cập nhật địa chỉ trước khi báo giá.`);
    return {
      provider: "GHN",
      pickupProvince,
      pickupDistrict: pickup.district,
      pickupWard: pickup.ward,
      pickupAddress,
      destinationProvince,
      destinationDistrict: chosenAddress.district,
      destinationWard: chosenAddress.ward,
      destinationAddress,
      weightGrams: Math.max(500, Number(weight) || 500) * quantity,
      declaredValueVnd: Math.ceil(subtotal),
      lengthCm: 20,
      widthCm: 15,
      heightCm: 10,
      fromDistrictId: null,
      fromWardCode: null,
      toDistrictId: null,
      toWardCode: null,
    };
  }

  async function requestShippingQuotes() {
    setQuoteBusy(true);
    setQuoteState(null);
    setFailures([]);
    if (!chosenAddress) {
      setQuoteState({ key: quoteKey, results: [], failures: [{ error: "Hãy chọn địa chỉ nhận hàng." }] });
      setQuoteBusy(false);
      return;
    }
    if (groups.some((group) => group.currency !== "VND")) {
      setQuoteState({ key: quoteKey, results: [], failures: [{ error: "Checkout vận chuyển hiện chỉ hỗ trợ VND." }] });
      setQuoteBusy(false);
      return;
    }
    const oversized = groups.find((group) => group.items.length > 50 ||
      group.items.reduce((total, item) => total + item.quantity, 0) > 60);
    if (oversized) {
      setQuoteState({ key: quoteKey, results: [], failures: [{ groupKey: oversized.key, sellerId: oversized.sellerId,
        error: "Mỗi đơn tối đa 50 SKU và 60 sản phẩm. Hãy giảm số lượng rồi báo giá lại." }] });
      setQuoteBusy(false);
      return;
    }
    const results = await Promise.all(groups.map(async (group) => {
      try {
        const pickupEntry = pickupByGroup.get(group.key);
        if (!pickupEntry?.address) throw new Error(pickupEntry?.error || "Không tải được địa chỉ kho của SKU.");
        const request = quoteRequestFor(group, pickupEntry.address);
        const quote = await api.shipping.post("/shipping/quotes", request);
        return { groupKey: group.key, sellerId: group.sellerId, warehouseAddressId: group.warehouseAddressId, request, quote, error: null };
      } catch (error) {
        return { groupKey: group.key, sellerId: group.sellerId, warehouseAddressId: group.warehouseAddressId, error: error.message || "Không lấy được báo giá vận chuyển." };
      }
    }));
    const successful = results.filter((entry) => entry.quote);
    const failed = results.filter((entry) => !entry.quote);
    setQuoteState({ key: quoteKey, results: successful, failures: failed });
    setQuoteBusy(false);
  }

  async function placeOrders() {
    setSaving(true);
    setMessage("");
    setCreated([]);
    setFailures([]);
    const currentQuotes = quoteState?.key === quoteKey ? quoteState.results : [];
    const quoteFailures = quoteState?.key === quoteKey ? quoteState.failures : [];
    if (quoteFailures.length || currentQuotes.length !== groups.length) {
      setMessage("Hãy lấy báo giá vận chuyển thành công cho tất cả nhóm hàng trước khi đặt đơn.");
      setSaving(false);
      return;
    }
    const expired = currentQuotes.some((entry) => !entry.quote.expiresAt || new Date(entry.quote.expiresAt).getTime() <= Date.now());
    if (expired) {
      setQuoteState(null);
      setMessage("Báo giá đã hết hạn. Hãy lấy báo giá mới trước khi đặt đơn.");
      setSaving(false);
      return;
    }
    const address = chosenAddress;
    if (!address) {
      setMessage("Hãy chọn địa chỉ nhận hàng.");
      setSaving(false);
      return;
    }
    let attempt = window.localStorage.getItem(
      "nnl-marketplace.checkout-attempt",
    );
    if (!attempt) {
      attempt = crypto.randomUUID();
      window.localStorage.setItem("nnl-marketplace.checkout-attempt", attempt);
    }
    const successful = [];
    const failed = [];
    for (const group of groups) {
      const quoted = currentQuotes.find((entry) => entry.groupKey === group.key);
      const body = {
        addressId,
        shippingQuoteId: quoted.quote.id,
        items: group.items.map((item) => ({
          skuId: item.skuId,
          quantity: item.quantity,
        })),
        shipping: {
          provider: "GHN",
          weightGrams:
            Math.max(500, Number(weight) || 500) *
            group.items.reduce((total, item) => total + item.quantity, 0),
          lengthCm: 20,
          widthCm: 15,
          heightCm: 10,
        },
      };
      try {
        const order = await api.order.post("/orders", body, {
          headers: {
            "Idempotency-Key": `checkout:${attempt}:${group.sellerId}:${
              group.warehouseAddressId || "default"
            }:${group.currency}`,
          },
        });
        successful.push(order);
      } catch (error) {
        failed.push({
          sellerId: group.sellerId,
          warehouseAddressId: group.warehouseAddressId,
          error: error.message,
        });
      }
    }
    setCreated(successful);
    setFailures(failed);
    if (successful.length) {
      try {
        await cartQuery.reload();
      } catch {
        // Order creation already succeeded; cart refresh is best-effort.
      }
    }
    setMessage(
      failed.length
        ? `Đã tạo ${successful.length} đơn; còn ${failed.length} nhóm nhà bán/kho chưa đặt được. Kiểm tra lỗi bên dưới.`
        : `Đặt hàng thành công: ${successful.length} đơn theo nhà bán và kho xuất hàng.`,
    );
    if (!failed.length) {
      window.localStorage.removeItem("nnl-marketplace.checkout-attempt");
    }
    setSaving(false);
  }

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
            Đăng nhập bằng tài khoản CLIENT/CUSTOMER để đặt hàng.
          </p>
          <Link className="btn btn-primary mt-4" href="/login?next=%2Fcheckout">
            Đăng nhập
          </Link>
        </Card>
      </div>
    );
  }
  if (!cart.length && !created.length && !cartQuery.loading) {
    return (
      <div className="shop-container py-10">
        <Card className="p-6">
          <h1 className="text-xl font-bold">Không có sản phẩm để thanh toán</h1>
          <Link href="/cart" className="btn btn-secondary mt-4">
            Quay lại giỏ hàng
          </Link>
        </Card>
      </div>
    );
  }

  return (
    <div className="shop-container py-10">
      <PageHeader
        eyebrow="Checkout"
        title="Xác nhận đơn hàng"
        description="Mỗi nhà bán và kho xuất hàng được tạo thành một đơn riêng để báo giá vận chuyển từ đúng vị trí SKU."
      />
      {message && (
        <Alert className="mt-5" tone={created.length ? "success" : "warning"}>
          {message}
        </Alert>
      )}
      {addresses.error && (
        <Alert className="mt-5" tone="danger">
          {addresses.error.message}
        </Alert>
      )}
      {cartQuery.error && !created.length && (
        <Alert className="mt-5" tone="danger">
          {cartQuery.error.message}
        </Alert>
      )}
      {pickupAddressQuery.loading && (
        <Alert className="mt-5" tone="info">Đang tải địa chỉ kho đã gán cho SKU để báo giá.</Alert>
      )}

      <div className="mt-6 grid gap-5 lg:grid-cols-[1fr_360px]">
        <Card className="space-y-5 p-5">
          <div>
            <h2 className="font-bold">Địa chỉ nhận hàng</h2>
            {addresses.loading ? (
              <LoadingPanel label="Đang tải địa chỉ..." rows={2} />
            ) : (
              <Select
                className="mt-2"
                value={addressId}
                onChange={(event) => setAddressId(event.target.value)}
              >
                <option value="">Chọn địa chỉ</option>
                {(addresses.data || []).map((address) => (
                  <option key={address.id} value={address.id}>
                    {address.recipientName} · {address.city}, {address.district} ·{" "}
                    {address.addressLine1}
                    {address.defaultShipping ? " (Mặc định)" : ""}
                  </option>
                ))}
              </Select>
            )}
            {!addresses.loading && !addresses.data?.length && (
              <p className="mt-2 text-sm text-rose-600">
                Bạn chưa có địa chỉ giao hàng. Hãy thêm tại{" "}
                <Link className="underline" href="/account">
                  Tài khoản
                </Link>
                .
              </p>
            )}
          </div>

          <div>
            <h2 className="font-bold">Đóng gói</h2>
            <label className="label mt-2">
              Khối lượng ước tính mỗi sản phẩm (gram)
            </label>
            <input
              className="input max-w-xs"
              type="number"
              min="100"
              value={weight}
              onChange={(event) => setWeight(event.target.value)}
            />
            <p className="field-help">
              Kích thước mặc định 20 × 15 × 10 cm. Seller cần cấu hình trọng
              lượng/kích thước thực tế để có phí vận chuyển chính xác.
            </p>
          </div>

          <div>
            <h2 className="font-bold">Nhà bán, kho và sản phẩm</h2>
            <div className="mt-3 space-y-3">
              {groups.map((group) => (
                <div
                  key={group.key}
                  className="rounded-xl border border-slate-200 p-3"
                >
                  <div className="font-semibold text-slate-900">
                    Seller {group.sellerId.slice(0, 8)}
                  </div>
                  {group.items.map((item) => (
                    <div
                      key={item.skuId}
                      className="mt-2 flex justify-between gap-3 text-sm"
                    >
                      <span>
                        {item.productName} · {item.skuLabel} × {item.quantity}
                      </span>
                      <span>
                        {formatMoney(
                          Number(item.price) * item.quantity,
                          item.currency,
                        )}
                      </span>
                    </div>
                  ))}
                  <div className="mt-2 text-xs text-slate-500">
                    {group.warehouseAddressId
                      ? "Nguồn hàng: kho đã gán cho SKU"
                      : "Nguồn hàng: SKU chưa gán kho — dùng địa chỉ WAREHOUSE/BUSINESS mặc định của seller nếu có"}
                  </div>
                  {currentQuoteState?.results.find((entry) => entry.groupKey === group.key) && (
                    <div className="mt-2 rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-800">
                      Phí vận chuyển GHN (dev): <b>{formatMoney(currentQuoteState.results.find((entry) => entry.groupKey === group.key).quote.amount, "VND")}</b>
                    </div>
                  )}
                  {currentQuoteState?.failures.find((entry) => entry.groupKey === group.key)?.error && (
                    <div className="mt-2 text-sm text-rose-700">
                      Chưa báo giá được: {currentQuoteState.failures.find((entry) => entry.groupKey === group.key).error}
                    </div>
                  )}
                </div>
              ))}
            </div>
          </div>
        </Card>

        <Card className="h-fit p-5">
          <h2 className="font-bold">Tổng thanh toán</h2>
          <div className="mt-3 flex justify-between text-sm text-slate-500">
            <span>Số đơn dự kiến</span>
            <span>{groups.length}</span>
          </div>
          <div className="mt-3 flex justify-between text-sm text-slate-500">
            <span>Phí vận chuyển</span>
            <span>{shippingTotal == null ? "Chưa báo giá" : formatMoney(shippingTotal, "VND")}</span>
          </div>
          <div className="mt-3 flex justify-between text-sm text-slate-500">
            <span>Tạm tính hàng hoá</span>
            <span>
              {cartQuery.data?.currency
                ? formatMoney(cartQuery.data.subtotal, cartQuery.data.currency)
                : cart.length
                  ? "Nhiều loại tiền tệ"
                  : formatMoney(0, "VND")}
            </span>
          </div>
          <p className="mt-3 text-xs leading-5 text-slate-500">
            Lấy báo giá trực tiếp từ GHN dev qua Shipping Service trước. Mỗi seller/kho có
            một báo giá riêng; khi báo giá hết hạn hoặc thay đổi địa chỉ, hãy
            báo giá lại trước khi đặt đơn.
          </p>
          <Button
            className="mt-5 w-full"
            loading={quoteBusy}
            disabled={
              !cart.length ||
              addresses.loading ||
              cartQuery.loading ||
              pickupAddressQuery.loading ||
              !addressId ||
              saving
            }
            onClick={requestShippingQuotes}
          >
            Báo giá vận chuyển <Icon name="arrowRight" size={16} />
          </Button>
          <Button
            className="mt-2 w-full"
            variant="primary"
            loading={saving}
            disabled={!quoteReady || quoteBusy || saving || !cart.length}
            onClick={placeOrders}
          >
            Xác nhận đặt hàng <Icon name="arrowRight" size={16} />
          </Button>
          {created.length > 0 && (
            <Link
              href="/account/orders"
              className="btn btn-secondary mt-2 w-full"
            >
              Xem đơn hàng đã tạo
            </Link>
          )}
        </Card>
      </div>

      {created.length > 0 && (
        <Card className="mt-5 p-5">
          <h2 className="font-bold">Đơn hàng đã tạo</h2>
          {created.map((order) => (
            <div
              key={order.id}
              className="mt-2 flex flex-wrap justify-between gap-2 text-sm"
            >
              <span className="font-mono">{order.id}</span>
              <span>
                {order.status} · Phí ship{" "}
                {formatMoney(order.shippingFee, "VND")}
              </span>
            </div>
          ))}
        </Card>
      )}

      {failures.length > 0 && (
        <Card className="mt-5 p-5">
          <h2 className="font-bold text-rose-700">Nhóm chưa đặt được</h2>
          {failures.map((item, index) => (
            <div key={`${item.sellerId}-${index}`} className="mt-2 text-sm">
              <b>
                Seller {item.sellerId.slice(0, 8)}
                {item.warehouseAddressId
                  ? ` · kho ${item.warehouseAddressId.slice(0, 8)}`
                  : ""}
                :
              </b>{" "}
              {item.error}
            </div>
          ))}
        </Card>
      )}
      {currentQuoteState?.failures.length > 0 && (
        <Card className="mt-5 p-5">
          <h2 className="font-bold text-rose-700">Không lấy được báo giá</h2>
          {currentQuoteState.failures.map((item, index) => (
            <div key={`${item.groupKey || "checkout"}-${index}`} className="mt-2 text-sm text-rose-700">
              {item.sellerId ? `Seller ${item.sellerId.slice(0, 8)} · ` : ""}{item.error}
            </div>
          ))}
        </Card>
      )}
    </div>
  );
}
