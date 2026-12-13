"use client";

import Link from "next/link";
import { useState } from "react";
import Icon from "@/components/icons";
import { Badge, StatusBadge } from "@/components/ui";
import { initials, shortId } from "@/lib/format";

const GRADIENTS = [
  "from-emerald-500 via-teal-600 to-cyan-800",
  "from-sky-500 via-blue-600 to-indigo-800",
  "from-amber-400 via-orange-500 to-rose-700",
  "from-violet-500 via-purple-600 to-fuchsia-800",
  "from-rose-400 via-pink-600 to-rose-800",
  "from-lime-400 via-emerald-600 to-teal-800",
];

export default function ProductCard({
  product,
  brand,
  category,
  index = 0,
  footer,
  imageUrl,
  priceLabel,
  title,
  description,
  specifications = [],
  status,
  href,
}) {
  const [imgFailed, setImgFailed] = useState(false);
  const gradient = GRADIENTS[index % GRADIENTS.length];
  const displayTitle = title || product.name;
  const displayDescription =
    description !== undefined ? description : product.description;
  const displayStatus = status !== undefined ? status : product.approvalStatus;
  const showImage = Boolean(imageUrl) && !imgFailed;

  return (
    <Link
      href={href || `/products/${product.id}`}
      className="group flex flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm transition duration-200 hover:-translate-y-0.5 hover:border-brand-200 hover:shadow-lg hover:shadow-brand-900/5"
    >
      <div
        className={`relative flex aspect-[4/3] items-center justify-center overflow-hidden bg-gradient-to-br ${gradient}`}
      >
        {showImage ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img
            src={imageUrl}
            alt={displayTitle}
            className="h-full w-full object-cover transition duration-300 group-hover:scale-105"
            onError={() => setImgFailed(true)}
          />
        ) : (
          <>
            <div className="absolute inset-0 opacity-20 [background-image:radial-gradient(circle_at_20%_20%,white,transparent_35%),radial-gradient(circle_at_80%_70%,white,transparent_30%)]" />
            <span className="relative text-5xl font-black tracking-tight text-white/90 drop-shadow-sm">
              {initials(displayTitle)}
            </span>
          </>
        )}
        <div className="absolute left-3 top-3">
          <Badge tone="slate" className="bg-white/90 text-slate-700 ring-white/50">
            {category?.name || "Sản phẩm"}
          </Badge>
        </div>
        <div className="absolute bottom-3 right-3 rounded-lg bg-black/25 px-2 py-1 text-[10px] font-semibold uppercase tracking-wide text-white/95 backdrop-blur">
          {brand?.name || "Marketplace"}
        </div>
      </div>
      <div className="flex flex-1 flex-col p-4">
        <div className="mb-1.5 flex items-center justify-between gap-2">
          <span className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
            #{shortId(product.id, 6)}
          </span>
          {displayStatus && <StatusBadge status={displayStatus} />}
        </div>
        <h3 className="line-clamp-2 text-[15px] font-bold leading-snug text-slate-900 transition group-hover:text-brand-700">
          {displayTitle}
        </h3>
        {displayDescription ? (
          <p className="mt-1.5 line-clamp-2 text-xs leading-5 text-slate-500">
            {displayDescription}
          </p>
        ) : (
          <p className="mt-1.5 line-clamp-2 text-xs leading-5 text-slate-400">
            Sản phẩm thuộc danh mục {category?.name || "đang cập nhật"}.
          </p>
        )}
        {specifications.length > 0 && (
          <div className="mt-2 flex flex-wrap gap-1" aria-label="Thông số nổi bật">
            {specifications.slice(0, 3).map((item) => (
              <span key={item.label} className="rounded-md bg-slate-100 px-1.5 py-1 text-[10px] text-slate-600">
                <b>{item.label}:</b> {String(item.value)}
              </span>
            ))}
          </div>
        )}
        <div className="mt-auto flex items-center justify-between gap-2 pt-4">
          {footer ||
            (priceLabel ? (
              <span className="text-sm font-bold text-brand-700">
                {priceLabel}
              </span>
            ) : (
              <span className="text-xs font-medium text-slate-500">
                Xem ưu đãi từ nhà bán
              </span>
            ))}
          <span className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-slate-900 text-white transition group-hover:bg-brand-600">
            <Icon name="arrowRight" size={15} />
          </span>
        </div>
      </div>
    </Link>
  );
}
