import ShopFooter from "@/components/shop/shop-footer";
import ShopHeader from "@/components/shop/shop-header";

export default function ShopLayout({ children }) {
  return (
    <div className="flex min-h-screen flex-col">
      <ShopHeader />
      <main className="flex-1">{children}</main>
      <ShopFooter />
    </div>
  );
}
