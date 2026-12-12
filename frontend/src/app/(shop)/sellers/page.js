"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import Icon from "@/components/icons";
import {
  Alert,
  Avatar,
  Badge,
  Card,
  EmptyState,
  LoadingPanel,
  StatusBadge,
  buttonClass,
} from "@/components/ui";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth-context";
import { formatDate, formatNumber, shortId } from "@/lib/format";
import { useAsync } from "@/lib/hooks";
import {
  fetchAllPages,
  isApprovedOrActiveListing,
  sellerDisplayName,
} from "@/lib/marketplace";

export default function SellersDirectoryPage() {
  const { session, ready } = useAuth();
  const [search, setSearch] = useState("");

  const listings = useAsync(
    () =>
      fetchAllPages(api.product, "/listings", {
        size: 100,
        sort: "createdAt,desc",
      }),
    [],
  );

  const sellers = useAsync(
    () =>
      fetchAllPages(api.user, "/sellers", {
        size: 200,
        sort: "displayName,asc",
      }),
    [Boolean(session)],
    ready && Boolean(session),
  );

  const listingStatsBySeller = useMemo(() => {
    const map = new Map();
    (listings.data || []).forEach((listing) => {
      const current = map.get(listing.sellerId) || {
        total: 0,
        approved: 0,
      };
      current.total += 1;
      if (isApprovedOrActiveListing(listing.listingStatus)) {
        current.approved += 1;
      }
      map.set(listing.sellerId, current);
    });
    return map;
  }, [listings.data]);

  const cards = useMemo(() => {
    const sellerMap = new Map();
    (sellers.data || []).forEach((seller) => sellerMap.set(seller.id, seller));

    const ids = new Set([
      ...sellerMap.keys(),
      ...listingStatsBySeller.keys(),
    ]);

    const needle = search.trim().toLowerCase();
    return Array.from(ids)
      .map((sellerId) => {
        const seller = sellerMap.get(sellerId) || null;
        const stats = listingStatsBySeller.get(sellerId) || {
          total: 0,
          approved: 0,
        };
        const displayName = sellerDisplayName(seller, sellerId);
        return {
          sellerId,
          seller,
          displayName,
          stats,
        };
      })
      .filter((item) => {
        if (!needle) return true;
        return `${item.displayName} ${item.seller?.slug || ""} ${
          item.seller?.legalName || ""
        } ${item.sellerId}`
          .toLowerCase()
          .includes(needle);
      })
      .sort((a, b) => b.stats.total - a.stats.total);
  }, [sellers.data, listingStatsBySeller, search]);

  const loading = listings.loading || (Boolean(session) && sellers.loading);

  return (
    <div className="shop-container py-10">
      <div className="flex flex-col gap-6 lg:flex-row lg:items-end lg:justify-between">
        <div>
          <div className="text-xs font-bold uppercase tracking-[0.16em] text-brand-700">
            Gian hàng
          </div>
          <h1 className="mt-1 text-3xl font-bold tracking-tight text-slate-900">
            Nhà bán trên sàn
          </h1>
          <p className="mt-2 text-sm text-slate-500">
            Chọn một nhà bán để xem tường gian hàng và toàn bộ sản phẩm đang
            phân phối.
          </p>
        </div>

        <div className="relative w-full max-w-md">
          <Icon
            name="search"
            size={17}
            className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400"
          />
          <input
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            className="input pl-10"
            placeholder="Tìm theo tên shop hoặc slug…"
            aria-label="Tìm kiếm nhà bán"
          />
        </div>
      </div>

      {!session && ready && (
        <Alert tone="info" className="mt-6">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span>
              Đăng nhập để hiển thị đầy đủ tên gian hàng, slug và trạng thái xác
              minh từ User Service.
            </span>
            <Link
              href={`/login?next=${encodeURIComponent("/sellers")}`}
              className={buttonClass("dark", "sm")}
            >
              Đăng nhập
            </Link>
          </div>
        </Alert>
      )}

      {listings.error && (
        <Alert tone="danger" className="mt-6">
          {listings.error.message}
        </Alert>
      )}

      <div className="mt-8">
        {loading ? (
          <LoadingPanel label="Đang tải danh sách nhà bán…" rows={4} />
        ) : cards.length ? (
          <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {cards.map(({ sellerId, seller, displayName, stats }) => (
              <Link
                key={sellerId}
                href={`/sellers/${sellerId}`}
                className="card card-hover flex flex-col p-5"
              >
                <div className="flex items-start gap-3.5">
                  <Avatar
                    name={displayName}
                    size={52}
                    className="rounded-2xl text-base"
                  />
                  <div className="min-w-0 flex-1">
                    <h2 className="truncate text-base font-bold text-slate-900">
                      {displayName}
                    </h2>
                    <div className="mt-0.5 truncate text-xs text-slate-500">
                      {seller?.slug
                        ? `@${seller.slug}`
                        : `Mã gian hàng #${shortId(sellerId, 8)}`}
                    </div>
                    <div className="mt-2 flex flex-wrap gap-1.5">
                      {seller?.verificationStatus === "VERIFIED" ? (
                        <Badge tone="green">
                          <Icon name="shield" size={12} />
                          Đã xác minh
                        </Badge>
                      ) : (
                        seller?.verificationStatus && (
                          <StatusBadge status={seller.verificationStatus} />
                        )
                      )}
                      {seller?.accountStatus &&
                        seller.accountStatus !== "ACTIVE" && (
                          <StatusBadge status={seller.accountStatus} />
                        )}
                    </div>
                  </div>
                </div>

                <div className="mt-5 grid grid-cols-2 gap-2 rounded-xl bg-slate-50 p-3 text-center">
                  <div>
                    <div className="text-base font-extrabold text-slate-900">
                      {formatNumber(stats.total)}
                    </div>
                    <div className="text-[11px] text-slate-500">
                      Sản phẩm niêm yết
                    </div>
                  </div>
                  <div>
                    <div className="text-base font-extrabold text-brand-700">
                      {formatNumber(stats.approved)}
                    </div>
                    <div className="text-[11px] text-slate-500">
                      Đã duyệt bán
                    </div>
                  </div>
                </div>

                <div className="mt-4 flex items-center justify-between text-xs text-slate-500">
                  <span>
                    {seller?.createdAt
                      ? `Từ ${formatDate(seller.createdAt)}`
                      : "Xem tường gian hàng"}
                  </span>
                  <span className="inline-flex items-center gap-1 font-semibold text-brand-700">
                    Vào shop
                    <Icon name="arrowRight" size={14} />
                  </span>
                </div>
              </Link>
            ))}
          </div>
        ) : (
          <EmptyState
            icon="store"
            title="Chưa tìm thấy nhà bán"
            description="Thử từ khoá khác hoặc quay lại sau khi có thêm listing trên sàn."
          />
        )}
      </div>
    </div>
  );
}
