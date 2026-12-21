import { ProductGridSkeleton } from "@/components/nano-loading";

export default function ShopRouteLoading() {
  return (
    <div className="shop-container py-10">
      <ProductGridSkeleton count={8} label="Đang nạp không gian cửa hàng…" />
    </div>
  );
}
