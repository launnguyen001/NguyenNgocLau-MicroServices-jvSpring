import { AuthProvider } from "@/lib/auth-context";
import "./globals.css";

export const metadata = {
  title: {
    default: "SilkRoad V3 — Marketplace đa nhà bán",
    template: "%s · SilkRoad V3",
  },
  description:
    "SilkRoad V3 - nền tảng thương mại điện tử đa nhà bán.",
  icons: {
    icon: "/images/silkroad-v3-logo.svg",
    shortcut: "/images/silkroad-v3-logo.svg",
    apple: "/images/silkroad-v3-logo.svg",
  },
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
