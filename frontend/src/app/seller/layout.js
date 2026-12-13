import SellerShell from "@/components/seller/seller-shell";
import { SellerProvider } from "@/lib/seller-context";

export default function SellerLayout({ children }) {
  return (
    <SellerProvider>
      <SellerShell>{children}</SellerShell>
    </SellerProvider>
  );
}
