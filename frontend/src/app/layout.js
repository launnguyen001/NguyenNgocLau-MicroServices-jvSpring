import { AuthProvider } from "@/lib/auth-context";
import "./globals.css";

export const metadata = {
  title: {
    default: "NguyenNgocLau Market — Marketplace đa nhà bán",
    template: "%s · NguyenNgocLau Market",
  },
  description:
    "Giao diện khách hàng và quản trị cho nền tảng thương mại điện tử đa nhà bán.",
};

export default function RootLayout({ children }) {
  return (
    <html lang="vi">
      <body>
        <AuthProvider>{children}</AuthProvider>
      </body>
    </html>
  );
}
