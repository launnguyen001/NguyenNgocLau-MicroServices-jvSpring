"use client";

import Link from "next/link";
import Icon from "@/components/icons";
import {
  Alert,
  Badge,
  Button,
  Card,
  EmptyState,
  LoadingPanel,
  PageHeader,
  StatCard,
  StatusBadge,
  buttonClass,
} from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api } from "@/lib/api";
import { useSeller } from "@/lib/seller-context";
import {
  formatDateTime,
  formatNumber,
  shortId,
  valueOrDash,
} from "@/lib/format";

export default function SellerDashboardPage() {
  const { seller } = useSeller();
  const sellerId = seller?.id;

  const data = useAsync(
    async () => {
      const [listingsPage, productsPage, addressResult, payouts] =
        await Promise.all([
          api.product.get("/listings?size=200&sort=createdAt,desc"),
          api.product.get("/products?size=200&sort=createdAt,desc"),
          api.user.get(`/sellers/${sellerId}/addresses`).then(
            (addresses) => ({ addresses, error: null }),
            (error) => ({ addresses: [], error }),
          ),
          api.user.get(`/sellers/${sellerId}/payout-accounts`).catch(() => []),
        ]);
      const { addresses, error: addressError } = addressResult;
      const listings = (listingsPage?.content || []).filter(
        (item) => item.sellerId === sellerId,
      );
      const products = productsPage?.content || [];
      const productMap = new Map(products.map((item) => [item.id, item]));
      const skuResults = await Promise.allSettled(
        listings
          .slice(0, 25)
          .map((item) => api.product.get(`/listings/${item.id}/skus`)),
      );
      const skus = skuResults.flatMap((result) =>
        result.status === "fulfilled" ? result.value || [] : [],
      );
      return {
        listings,
        products,
        productMap,
        skus,
        addresses,
        addressError,
        payouts,
        truncatedSkus: listings.length > 25,
      };
    },
    [sellerId],
    Boolean(sellerId),
  );

  if (!seller) return null;

  const listings = data.data?.listings || [];
  const skus = data.data?.skus || [];
  const products = data.data?.products || [];
  const approvedProducts = products.filter(
    (item) => item.approvalStatus === "APPROVED",
  );
  const activeListings = listings.filter(
    (item) => item.listingStatus === "ACTIVE",
  );
  const draftListings = listings.filter(
    (item) => item.listingStatus === "DRAFT",
  );
  const listedProductIds = new Set(listings.map((item) => item.productId));

  return (
    <div>
      <PageHeader
        eyebrow="Kênh người bán"
        title={`Xin chào, ${seller.displayName}`}
        description={`${seller.slug} · ${seller.id}`}
        actions={
          <>
            <Link
              href={`/sellers/${seller.id}`}
              className={buttonClass("secondary", "md")}
            >
              <Icon name="external" size={16} />
              Xem gian hàng công khai
            </Link>
            <Button variant="secondary" onClick={() => data.reload()}>
              <Icon name="refresh" size={16} />
              Làm mới
            </Button>
            <Link href="/seller/listings" className={buttonClass("primary", "md")}>
              <Icon name="plus" size={16} />
              Quản lý listing
            </Link>
          </>
        }
      />

      {data.error && (
        <Alert tone="danger" className="mt-5" title="Không tải được dữ liệu">
          {data.error.message}
        </Alert>
      )}

      <div className="mt-5 flex flex-wrap items-center gap-2">
        <StatusBadge status={seller.accountStatus} />
        <StatusBadge status={seller.verificationStatus} />
        <Badge tone="slate">Seller</Badge>
        <span className="text-xs text-slate-500">
          Cập nhật {formatDateTime(seller.updatedAt)}
        </span>
      </div>

      {data.loading ? (
        <div className="mt-6">
          <LoadingPanel label="Đang tải số liệu cửa hàng…" rows={5} />
        </div>
      ) : (
        <>
          <div className="mt-6 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <StatCard
              label="Listing"
              value={formatNumber(listings.length)}
              icon="store"
              tone="brand"
              trend={`${formatNumber(activeListings.length)} đang hoạt động`}
            />
            <StatCard
              label="SKU"
              value={formatNumber(skus.length)}
              icon="layers"
              tone="sky"
              trend={
                data.data?.truncatedSkus
                  ? "Chỉ tính 25 listing gần nhất"
                  : "Trên tất cả listing của bạn"
              }
            />
            <StatCard
              label="Listing nháp"
              value={formatNumber(draftListings.length)}
              icon="edit"
              tone="amber"
              trend="Chờ hoàn thiện media / SKU"
            />
            <StatCard
              label="Sản phẩm có thể bán"
              value={formatNumber(approvedProducts.length)}
              icon="box"
              tone="violet"
              trend={`${formatNumber(products.length)} sản phẩm trong catalog`}
            />
          </div>

          <div className="mt-6 grid gap-5 lg:grid-cols-3">
            <Card className="p-5 lg:col-span-2">
              <div className="flex items-center justify-between gap-3">
                <div>
                  <h2 className="text-base font-bold text-slate-900">
                    Listing gần đây
                  </h2>
                  <p className="mt-0.5 text-xs text-slate-500">
                    Listing mới tạo ở trạng thái DRAFT. Chỉ DRAFT/REJECTED mới
                    sửa nội dung, media, SKU.
                  </p>
                </div>
                <Link
                  href="/seller/listings"
                  className="btn btn-secondary btn-sm shrink-0"
                >
                  Xem tất cả
                  <Icon name="arrowRight" size={14} />
                </Link>
              </div>

              {listings.length ? (
                <div className="mt-4 overflow-x-auto">
                  <table className="data-table">
                    <thead>
                      <tr>
                        <th>Listing</th>
                        <th>Sản phẩm</th>
                        <th>Trạng thái</th>
                        <th>Cập nhật</th>
                      </tr>
                    </thead>
                    <tbody>
                      {listings.slice(0, 6).map((listing) => (
                        <tr key={listing.id}>
                          <td>
                            <Link
                              href={`/seller/listings/${listing.id}`}
                              className="font-semibold text-slate-900 hover:text-brand-700"
                            >
                              {listing.title || `Listing ${shortId(listing.id)}`}
                            </Link>
                            <div className="font-mono text-[10px] text-slate-400">
                              {shortId(listing.id, 12)}
                            </div>
                          </td>
                          <td className="text-sm">
                            {data.data?.productMap.get(listing.productId)?.name || (
                              <span className="font-mono text-xs text-slate-400">
                                {shortId(listing.productId, 8)}
                              </span>
                            )}
                          </td>
                          <td>
                            <StatusBadge status={listing.listingStatus} />
                          </td>
                          <td className="text-xs text-slate-500">
                            {formatDateTime(listing.updatedAt)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              ) : (
                <div className="mt-4">
                  <EmptyState
                    icon="store"
                    title="Chưa có listing"
                    description="Chọn một sản phẩm APPROVED trong catalog để tạo listing đầu tiên."
                    action={
                      <Link
                        href="/seller/products"
                        className={buttonClass("primary", "sm")}
                      >
                        <Icon name="plus" size={14} />
                        Chọn sản phẩm
                      </Link>
                    }
                  />
                </div>
              )}
            </Card>

            <div className="space-y-5">
              <Card className="p-5">
                <h2 className="text-base font-bold text-slate-900">Cửa hàng</h2>
                <div className="mt-3 space-y-2.5 text-sm">
                  <div className="flex items-center justify-between gap-3">
                    <span className="text-slate-500">Slug</span>
                    <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-700">
                      {seller.slug}
                    </code>
                  </div>
                  <div className="flex items-center justify-between gap-3">
                    <span className="text-slate-500">Tên pháp lý</span>
                    <span className="truncate text-right font-medium text-slate-800">
                      {valueOrDash(seller.legalName)}
                    </span>
                  </div>
                  <div className="flex items-center justify-between gap-3">
                    <span className="text-slate-500">Địa chỉ</span>
                    {data.data?.addressError ? (
                      <span className="text-right text-xs font-medium text-rose-600">Không tải được</span>
                    ) : (
                      <span className="font-medium text-slate-800">
                        {formatNumber(data.data?.addresses?.length || 0)}
                      </span>
                    )}
                  </div>
                  <div className="flex items-center justify-between gap-3">
                    <span className="text-slate-500">Tài khoản nhận tiền</span>
                    <span className="font-medium text-slate-800">
                      {formatNumber(data.data?.payouts?.length || 0)}
                    </span>
                  </div>
                </div>
                <Link
                  href="/seller/settings"
                  className="btn btn-secondary btn-sm mt-4 w-full"
                >
                  <Icon name="settings" size={14} />
                  Quản lý hồ sơ cửa hàng
                </Link>
              </Card>

              <Card className="p-5">
                <div className="flex items-center gap-2">
                  <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-700">
                    <Icon name="sparkles" size={16} />
                  </span>
                  <h2 className="text-base font-bold text-slate-900">
                    Việc cần làm
                  </h2>
                </div>
                <ul className="mt-3 space-y-2 text-sm text-slate-600">
                  <li className="flex items-start gap-2">
                    <Icon
                      name={data.data?.addresses?.length ? "check" : "alert"}
                      size={16}
                      className={
                        data.data?.addresses?.length
                          ? "mt-0.5 text-brand-600"
                          : "mt-0.5 text-amber-500"
                      }
                    />
                    {data.data?.addressError
                      ? `Không tải được địa chỉ: ${data.data.addressError.message || "hãy thử làm mới."}`
                      : data.data?.addresses?.length
                      ? "Đã có địa chỉ seller."
                      : "Thêm địa chỉ BUSINESS/WAREHOUSE."}
                  </li>
                  <li className="flex items-start gap-2">
                    <Icon
                      name={data.data?.payouts?.length ? "check" : "alert"}
                      size={16}
                      className={
                        data.data?.payouts?.length
                          ? "mt-0.5 text-brand-600"
                          : "mt-0.5 text-amber-500"
                      }
                    />
                    {data.data?.payouts?.length
                      ? "Đã có tài khoản nhận tiền."
                      : "Thêm tài khoản nhận tiền."}
                  </li>
                  <li className="flex items-start gap-2">
                    <Icon
                      name={listings.length ? "check" : "alert"}
                      size={16}
                      className={
                        listings.length
                          ? "mt-0.5 text-brand-600"
                          : "mt-0.5 text-amber-500"
                      }
                    />
                    {listings.length
                      ? `Đang có ${formatNumber(listings.length)} listing.`
                      : "Tạo listing cho sản phẩm đã duyệt."}
                  </li>
                  <li className="flex items-start gap-2">
                    <Icon
                      name={
                        approvedProducts.some(
                          (item) => !listedProductIds.has(item.id),
                        )
                          ? "alert"
                          : "check"
                      }
                      size={16}
                      className={
                        approvedProducts.some(
                          (item) => !listedProductIds.has(item.id),
                        )
                          ? "mt-0.5 text-amber-500"
                          : "mt-0.5 text-brand-600"
                      }
                    />
                    {approvedProducts.some(
                      (item) => !listedProductIds.has(item.id),
                    )
                      ? "Còn sản phẩm APPROVED chưa có listing."
                      : "Mọi sản phẩm đã duyệt đều có listing."}
                  </li>
                </ul>
              </Card>
            </div>
          </div>

          <Alert tone="info" className="mt-6" title="Phạm vi của seller">
            Seller có authority quản lý listing, SKU, media, highlight và
            specifications. Product Service hiện chặn toàn bộ endpoint{" "}
            <code>/inventories</code> và <code>/inventory-reservations</code> cho
            tới khi ownership được kiểm tra đầy đủ, nên kênh người bán chưa có
            màn hình tồn kho. Seller vẫn tạo địa chỉ kho trong Cài đặt và gán
            kho xuất hàng cho từng SKU ở trang chi tiết listing.
          </Alert>
        </>
      )}
    </div>
  );
}
