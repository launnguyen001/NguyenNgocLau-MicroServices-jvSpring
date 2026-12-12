"use client";

import { useParams } from "next/navigation";
import ListingWorkspace from "@/components/catalog/listing-workspace";

export default function AdminListingDetailPage() {
  const params = useParams();
  return (
    <ListingWorkspace
      listingId={params?.id}
      basePath="/admin"
      scope="admin"
    />
  );
}
