"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useCallback, useEffect, useMemo, useState } from "react";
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

const CHECKOUT_ATTEMPT_KEY = "nnl-marketplace.checkout-attempt";
const CHECKOUT_ID_KEY = "nnl-marketplace.checkout-id";
const CHECKOUT_SKUS_KEY = "nnl-marketplace.checkout-skus";

export default function CheckoutPage() {
  const router = useRouter();
  const { session, ready, hasRole } = useAuth();
  const [addressId, setAddressId] = useState("");
  const [weight, setWeight] = useState(500);
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState("");
  const [checkout, setCheckout] = useState(null);
  const [checkoutSkuIds, setCheckoutSkuIds] = useState([]);
  const [cancelBusy, setCancelBusy] = useState(false);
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
      const key = String(item.sellerId) + ":" + String(item.currency);
      if (!map.has(key)) map.set(key, {
        key, sellerId: item.sellerId, currency: item.currency,
        warehouseAddressIds: new Set(), items: [],
      });
      const group = map.get(key);
      if (item.warehouseAddressId) group.warehouseAddressIds.add(item.warehouseAddressId);
      group.items.push(item);
    }
    return [...map.values()].map((group) => ({
      ...group,
      warehouseAddressIds: [...group.warehouseAddressIds],
      warehouseAddressId: [...group.warehouseAddressIds][0] || null,
    }));
  }, [cart]);

  const groupSignature = JSON.stringify(groups.map((group) => ({
    key: group.key,
    warehouseAddressIds: group.warehouseAddressIds,
    items: group.items.map((item) => ({
      skuId: item.skuId,
      quantity: item.quantity,
      flashSaleLineId: item.flashSaleLineId || null,
      price: item.price,
    })),
  })));
  const quoteKey = JSON.stringify({ addressId, weight, groupSignature });
  const pickupAddressQuery = useAsync(
    async () => Promise.all(groups.map(async (group) => {
      if (group.warehouseAddressIds.length !== 1) return { groupKey: group.key, address: null, error: group.warehouseAddressIds.length > 1 ? "Seller có SKU từ nhiều kho; hãy tách checkout theo kho." : "SKU chưa được gán địa chỉ kho." };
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
  const isProcessing = checkout?.status === "PROCESSING";
  const isCancellationPending = checkout?.status === "CANCELLATION_PENDING";
  const isCheckoutActive = isProcessing || isCancellationPending;
  const isAccepted = checkout?.status === "PENDING";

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
    const invalidFlashLine = cart.find((item) => item.flashSaleLineId &&
      (!item.flashSaleActive || item.quantity > Number(item.availableQuantity || 0)));
    if (invalidFlashLine) {
      setQuoteState({ key: quoteKey, results: [], failures: [{
        error: `${invalidFlashLine.productName}: Flash Sale đã kết thúc hoặc không còn đủ số lượng. Hãy chỉnh giỏ hàng.`,
      }] });
      setQuoteBusy(false);
      return;
    }
    if (cart.length > 50) {
      setQuoteState({ key: quoteKey, results: [], failures: [{ error: "Một checkout tối đa 50 SKU." }] });
      setQuoteBusy(false);
      return;
    }
    const invalidWarehouse = groups.find((group) => group.warehouseAddressIds.length !== 1);
    if (invalidWarehouse) {
      setQuoteState({ key: quoteKey, results: [], failures: [{
        groupKey: invalidWarehouse.key, sellerId: invalidWarehouse.sellerId,
        error: invalidWarehouse.warehouseAddressIds.length > 1 ? "Một seller order không thể lấy hàng từ nhiều kho." : "SKU chưa được gán kho.",
      }] });
      setQuoteBusy(false);
      return;
    }
    const oversized = groups.find((group) => group.items.reduce((total, item) => total + item.quantity, 0) > 60);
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

  const clearPersistedCheckout = useCallback(() => {
    window.localStorage.removeItem(CHECKOUT_ATTEMPT_KEY);
    window.localStorage.removeItem(CHECKOUT_ID_KEY);
    window.localStorage.removeItem(CHECKOUT_SKUS_KEY);
  }, []);

  const removeCheckedOutItems = useCallback(async (skuIds) => {
    try {
      await Promise.all(skuIds.map((skuId) => api.order.delete("/cart/items/" + skuId)));
      await cartQuery.reload();
    } catch {
      // The checkout is durable; cart cleanup is best-effort.
    }
  }, [cartQuery.reload]);

  useEffect(() => {
    if (!session?.userId || cartQuery.loading || checkout) return undefined;
    const checkoutId = window.localStorage.getItem(CHECKOUT_ID_KEY);
    if (!checkoutId) return undefined;
    let savedSkus = [];
    try {
      savedSkus = JSON.parse(window.localStorage.getItem(CHECKOUT_SKUS_KEY) || "[]");
    } catch {
      savedSkus = [];
    }
    setCheckoutSkuIds(savedSkus);
    router.replace("/checkout/processing/" + encodeURIComponent(checkoutId));
  }, [session?.userId, cartQuery.loading, checkout, router]);

  async function placeCheckout() {
    setSaving(true);
    setMessage("");
    const currentQuotes = quoteState?.key === quoteKey ? quoteState.results : [];
    const quoteFailures = quoteState?.key === quoteKey ? quoteState.failures : [];
    if (quoteFailures.length || currentQuotes.length !== groups.length) {
      setMessage("Hãy lấy báo giá vận chuyển thành công cho tất cả seller trước khi đặt checkout.");
      setSaving(false);
      return;
    }
    const expired = currentQuotes.some((entry) => !entry.quote.expiresAt || new Date(entry.quote.expiresAt).getTime() <= Date.now());
    if (expired) {
      setQuoteState(null);
      setMessage("Báo giá đã hết hạn. Hãy lấy báo giá mới trước khi đặt checkout.");
      setSaving(false);
      return;
    }
    if (!chosenAddress) {
      setMessage("Hãy chọn địa chỉ nhận hàng.");
      setSaving(false);
      return;
    }
    let attempt = window.localStorage.getItem("nnl-marketplace.checkout-attempt");
    if (!attempt) {
      attempt = crypto.randomUUID();
      window.localStorage.setItem("nnl-marketplace.checkout-attempt", attempt);
    }
    const invalidFlashLine = cart.find((item) => item.flashSaleLineId &&
      (!item.flashSaleActive || item.quantity > Number(item.availableQuantity || 0)));
    if (invalidFlashLine) {
      setMessage(`${invalidFlashLine.productName}: Flash Sale đã kết thúc hoặc không còn đủ số lượng.`);
      setSaving(false);
      return;
    }
    const skuIds = [...new Set(cart.map((item) => item.skuId))];
    setCheckoutSkuIds(skuIds);
    window.localStorage.setItem(CHECKOUT_SKUS_KEY, JSON.stringify(skuIds));
    try {
      const response = await api.order.post("/checkouts", {
        addressId,
        items: cart.map((item) => ({
          skuId: item.skuId,
          quantity: item.quantity,
          ...(item.flashSaleLineId ? { flashSaleLineId: item.flashSaleLineId } : {}),
        })),
        sellerShippingQuotes: currentQuotes.map((entry) => ({
          sellerId: entry.sellerId,
          shippingQuoteId: entry.quote.id,
        })),
      }, { headers: { "Idempotency-Key": "checkout:" + attempt } });
      setCheckout(response);
      if (response.id) window.localStorage.setItem(CHECKOUT_ID_KEY, response.id);
      if (response.status === "PROCESSING" && response.id) {
        router.push("/checkout/processing/" + encodeURIComponent(response.id));
        return;
      }
      setMessage("Checkout đã được tiếp nhận. Hệ thống đang giữ tồn kho cho tất cả seller.");
      if (response.status === "PENDING") {
        await removeCheckedOutItems(skuIds);
        clearPersistedCheckout();
      } else if (response.status === "FAILED" || response.status === "CANCELLED") {
        clearPersistedCheckout();
      }
    } catch (error) {
      setMessage(error.message || "Không thể khởi tạo checkout.");
    } finally {
      setSaving(false);
    }
  }

  useEffect(() => {
    if (!checkout?.id || !["PROCESSING", "CANCELLATION_PENDING"].includes(checkout.status)) return undefined;
    let stopped = false;
    let timer;
    const poll = async () => {
      try {
        const latest = await api.order.get("/checkouts/" + checkout.id);
        if (stopped) return;
        setCheckout(latest);
        if (["PROCESSING", "CANCELLATION_PENDING"].includes(latest.status)) {
          timer = window.setTimeout(poll, 2500);
        } else if (latest.status === "PENDING") {
          await removeCheckedOutItems(checkoutSkuIds);
          clearPersistedCheckout();
          setMessage("Checkout thành công. Tất cả seller orders đã được xác nhận tồn kho và đang chờ seller xử lý.");
        } else {
          clearPersistedCheckout();
          setMessage("Checkout kết thúc với trạng thái " + latest.status + ". Giỏ hàng vẫn được giữ để thử lại.");
        }
      } catch {
        if (!stopped) timer = window.setTimeout(poll, 4000);
      }
    };
    poll();
    return () => {
      stopped = true;
      if (timer) window.clearTimeout(timer);
    };
  }, [checkout?.id, checkout?.status, checkoutSkuIds, removeCheckedOutItems, clearPersistedCheckout]);

  async function cancelCheckout() {
    if (!checkout?.id || !isProcessing) return;
    setCancelBusy(true);
    try {
      const result = await api.order.post("/checkouts/" + checkout.id + "/cancel", {});
      setCheckout(result);
      if (result.status === "CANCELLED" || result.status === "FAILED") clearPersistedCheckout();
      setMessage("Đã gửi yêu cầu hủy checkout; hệ thống đang hoàn tác các reservation đã thành công.");
    } catch (error) {
      setMessage(error.message || "Không thể hủy checkout.");
    } finally {
      setCancelBusy(false);
    }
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
  if (!cart.length && !checkout && !cartQuery.loading) {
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
        eyebrow="Checkout Saga"
        title="Xác nhận đơn hàng"
        description="Một checkout có thể gồm nhiều seller. Mỗi seller order chỉ lấy hàng từ một kho; Order Service giữ tồn kho bằng Saga trước khi xác nhận."
      />
      {message && (
        <Alert className="mt-5" tone={checkout?.status === "PENDING" ? "success" : checkout?.status === "FAILED" ? "danger" : "info"}>
          {message}
        </Alert>
      )}
      {addresses.error && <Alert className="mt-5" tone="danger">{addresses.error.message}</Alert>}
      {cartQuery.error && !checkout && <Alert className="mt-5" tone="danger">{cartQuery.error.message}</Alert>}
      {pickupAddressQuery.loading && <Alert className="mt-5" tone="info">Đang tải địa chỉ kho đã gán cho SKU để báo giá.</Alert>}

      <div className="mt-6 grid gap-5 lg:grid-cols-[1fr_360px]">
        <Card className="space-y-5 p-5">
          <div>
            <h2 className="font-bold">Địa chỉ nhận hàng</h2>
            {addresses.loading ? <LoadingPanel label="Đang tải địa chỉ..." rows={2} /> : (
              <Select className="mt-2" value={addressId} disabled={isCheckoutActive || isAccepted}
                onChange={(event) => setAddressId(event.target.value)}>
                <option value="">Chọn địa chỉ</option>
                {(addresses.data || []).map((address) => (
                  <option key={address.id} value={address.id}>
                    {address.recipientName} · {address.city}, {address.district} · {address.addressLine1}
                    {address.defaultShipping ? " (Mặc định)" : ""}
                  </option>
                ))}
              </Select>
            )}
            {!addresses.loading && !addresses.data?.length && (
              <p className="mt-2 text-sm text-rose-600">
                Bạn chưa có địa chỉ giao hàng. Hãy thêm tại <Link className="underline" href="/account">Tài khoản</Link>.
              </p>
            )}
          </div>

          <div>
            <h2 className="font-bold">Đóng gói</h2>
            <label className="label mt-2">Khối lượng ước tính mỗi sản phẩm (gram)</label>
            <input className="input max-w-xs" type="number" min="100" value={weight}
              disabled={isProcessing || isAccepted} onChange={(event) => setWeight(event.target.value)} />
            <p className="field-help">Kích thước mặc định 20 × 15 × 10 cm. Seller cần cấu hình trọng lượng/kích thước thực tế để phí vận chuyển chính xác.</p>
          </div>

          <div>
            <h2 className="font-bold">Seller, kho và sản phẩm</h2>
            <div className="mt-3 space-y-3">
              {groups.map((group) => (
                <div key={group.key} className="rounded-xl border border-slate-200 p-3">
                  <div className="font-semibold text-slate-900">Seller {group.sellerId.slice(0, 8)}</div>
                  {group.items.map((item) => (
                    <div key={item.id} className="mt-2 flex justify-between gap-3 text-sm">
                      <span>{item.productName} · {item.skuLabel}{item.flashSaleLineId ? " · Flash Sale" : ""} × {item.quantity}</span>
                      <span>{formatMoney(Number(item.price) * item.quantity, item.currency)}</span>
                    </div>
                  ))}
                  <div className="mt-2 text-xs text-slate-500">
                    {group.warehouseAddressIds.length === 1
                      ? "Kho xuất hàng: " + group.warehouseAddressId.slice(0, 8)
                      : group.warehouseAddressIds.length > 1
                        ? "Lỗi: seller có SKU thuộc nhiều kho trong cùng checkout."
                        : "SKU chưa được gán kho xuất hàng."}
                  </div>
                  {currentQuoteState?.results.find((entry) => entry.groupKey === group.key) && (
                    <div className="mt-2 rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-800">
                      Phí vận chuyển GHN: <b>{formatMoney(currentQuoteState.results.find((entry) => entry.groupKey === group.key).quote.amount, "VND")}</b>
                    </div>
                  )}
                  {currentQuoteState?.failures.find((entry) => entry.groupKey === group.key)?.error && (
                    <div className="mt-2 text-sm text-rose-700">
                      {currentQuoteState.failures.find((entry) => entry.groupKey === group.key).error}
                    </div>
                  )}
                </div>
              ))}
            </div>
          </div>
        </Card>

        <Card className="h-fit p-5">
          <h2 className="font-bold">Tổng thanh toán</h2>
          <div className="mt-3 flex justify-between text-sm text-slate-500"><span>Số seller orders</span><span>{groups.length}</span></div>
          <div className="mt-3 flex justify-between text-sm text-slate-500">
            <span>Phí vận chuyển</span><span>{shippingTotal == null ? "Chưa báo giá" : formatMoney(shippingTotal, "VND")}</span>
          </div>
          <div className="mt-3 flex justify-between text-sm text-slate-500">
            <span>Tạm tính hàng hoá</span>
            <span>{cartQuery.data?.currency ? formatMoney(cartQuery.data.subtotal, cartQuery.data.currency) : cart.length ? "Nhiều loại tiền tệ" : formatMoney(0, "VND")}</span>
          </div>
          <p className="mt-3 text-xs leading-5 text-slate-500">
            Lấy báo giá GHN riêng cho từng seller. Checkout chỉ được gửi khi mọi seller có báo giá còn hạn.
          </p>
          <Button className="mt-5 w-full" loading={quoteBusy}
            disabled={!cart.length || addresses.loading || cartQuery.loading || pickupAddressQuery.loading ||
              !addressId || saving || isCheckoutActive || isAccepted}
            onClick={requestShippingQuotes}>
            Báo giá vận chuyển <Icon name="arrowRight" size={16} />
          </Button>
          <Button className="mt-2 w-full" variant="primary" loading={saving}
            disabled={!quoteReady || quoteBusy || saving || !cart.length || isCheckoutActive || isAccepted}
            onClick={placeCheckout}>
            Tạo checkout <Icon name="arrowRight" size={16} />
          </Button>
          {isProcessing && (
            <Button className="mt-2 w-full" variant="danger" loading={cancelBusy} onClick={cancelCheckout}>
              Hủy checkout đang xử lý
            </Button>
          )}
          {isCancellationPending && <p className="mt-2 text-center text-xs text-amber-700">Đang hoàn tác reservation. Trang sẽ tự cập nhật khi hoàn tất.</p>}
          {isAccepted && <Link href="/account/orders" className="btn btn-secondary mt-2 w-full">Xem seller orders</Link>}
        </Card>
      </div>

      {checkout && (
        <Card className="mt-5 p-5">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="font-bold">Checkout #{checkout.id.slice(0, 8)}</h2>
              <p className="mt-1 text-xs text-slate-500">Trạng thái Saga: {checkout.status}</p>
            </div>
            {isProcessing && <span className="text-sm text-blue-700">Đang giữ tồn kho...</span>}
            {isCancellationPending && <span className="text-sm text-amber-700">Đang hoàn tác tồn kho...</span>}
          </div>
          <div className="mt-3 flex flex-wrap justify-between gap-3 text-sm">
            <span>Tiền hàng: {formatMoney(checkout.subtotal, checkout.currency || "VND")}</span>
            <span>Vận chuyển: {formatMoney(checkout.shippingTotal, "VND")}</span>
            <b>Tổng: {formatMoney(checkout.totalAmount, checkout.currency || "VND")}</b>
          </div>
          <div className="mt-4 space-y-2">
            {(checkout.sellerOrders || []).map((order) => (
              <div key={order.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-slate-50 p-3 text-sm">
                <span>Seller {order.sellerId?.slice(0, 8)} · #{order.id.slice(0, 8)}</span>
                <b>{order.status}</b>
              </div>
            ))}
          </div>
        </Card>
      )}

      {currentQuoteState?.failures.length > 0 && (
        <Card className="mt-5 p-5">
          <h2 className="font-bold text-rose-700">Không lấy được báo giá</h2>
          {currentQuoteState.failures.map((item, index) => (
            <div key={(item.groupKey || "checkout") + "-" + index} className="mt-2 text-sm text-rose-700">
              {item.sellerId ? "Seller " + item.sellerId.slice(0, 8) + " · " : ""}{item.error}
            </div>
          ))}
        </Card>
      )}
    </div>
  );
}
