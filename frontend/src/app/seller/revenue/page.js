"use client";

import RevenueDashboard from "@/components/revenue/revenue-dashboard";
import { useSeller } from "@/lib/seller-context";

export default function SellerRevenuePage() {
  const { seller } = useSeller();
  if (!seller) return null;
  return <RevenueDashboard sellerId={seller.id} sellerName={seller.displayName} />;
}
