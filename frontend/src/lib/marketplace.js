import { formatMoney, shortId } from "@/lib/format";

export async function mapLimit(items, limit, mapper) {
  const results = new Array(items.length);
  for (let index = 0; index < items.length; index += limit) {
    const chunk = items.slice(index, index + limit);
    const settled = await Promise.allSettled(
      chunk.map((item, offset) => mapper(item, index + offset)),
    );
    settled.forEach((result, offset) => {
      results[index + offset] =
        result.status === "fulfilled" ? result.value : null;
    });
  }
  return results;
}

export async function fetchAllPages(
  client,
  path,
  { size = 100, sort = "createdAt,desc", maxPages = 10, requestOptions } = {},
) {
  const separator = path.includes("?") ? "&" : "?";
  const buildUrl = (page) =>
    `${path}${separator}page=${page}&size=${size}${sort ? `&sort=${encodeURIComponent(sort)}` : ""}`;

  const first = await client.get(buildUrl(0), requestOptions);
  const items = [...(first?.content || [])];
  const totalPages = Math.min(first?.totalPages || 1, maxPages);

  if (totalPages > 1) {
    const pages = Array.from({ length: totalPages - 1 }, (_, i) => i + 1);
    const rest = await mapLimit(pages, 4, (page) =>
      client.get(buildUrl(page), requestOptions),
    );
    rest.forEach((pageData) => {
      if (pageData?.content?.length) {
        items.push(...pageData.content);
      }
    });
  }

  return items;
}

export function getSkuPriceStats(skus = []) {
  const valid = (skus || [])
    .map((sku) => ({
      price: Number(sku.price),
      currency: sku.currency || "VND",
    }))
    .filter((item) => !Number.isNaN(item.price));

  if (!valid.length) return null;

  let minItem = valid[0];
  let maxItem = valid[0];
  for (const item of valid) {
    if (item.price < minItem.price) minItem = item;
    if (item.price > maxItem.price) maxItem = item;
  }

  return {
    min: minItem.price,
    max: maxItem.price,
    currency: minItem.currency,
  };
}

export function formatPriceRange(skus = []) {
  const stats = getSkuPriceStats(skus);
  if (!stats) return null;
  return stats.min === stats.max
    ? formatMoney(stats.min, stats.currency)
    : `${formatMoney(stats.min, stats.currency)} – ${formatMoney(stats.max, stats.currency)}`;
}

export function sellerDisplayName(seller, sellerId) {
  if (seller?.displayName) return seller.displayName;
  if (!sellerId) return "Nhà bán";
  return `Nhà bán #${shortId(sellerId, 8)}`;
}

export function isApprovedOrActiveListing(status) {
  return status === "APPROVED" || status === "ACTIVE";
}
