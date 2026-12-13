"use client";

import { useParams } from "next/navigation";
import ListingWorkspace from "@/components/catalog/listing-workspace";
import { useSeller } from "@/lib/seller-context";

export default function SellerListingDetailPage() {
  const params = useParams();
  const { seller, role } = useSeller();

  if (!seller) return null;

  return (
    <ListingWorkspace
      listingId={params?.id}
      basePath="/seller"
      scope="seller"
      expectedSellerId={seller.id}
      membershipRole={role}
    />
  );
}
