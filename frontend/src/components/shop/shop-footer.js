import Image from "next/image";
import Link from "next/link";

const COLUMNS = [
  {
    title: "Mua sắm",
    links: [
      { href: "/products", label: "Tất cả sản phẩm" },
      { href: "/sellers", label: "Danh sách nhà bán" },
      { href: "/products?sort=new", label: "Sản phẩm mới" },
      { href: "/account", label: "Tài khoản" },
    ],
  },
  {
    title: "Nhà bán",
    links: [
      { href: "/login", label: "Đăng nhập nhà bán" },
      { href: "/admin/listings", label: "Quản lý listing" },
      { href: "/admin/inventory", label: "Quản lý tồn kho" },
    ],
  },
  {
    title: "Hệ thống",
    links: [
      { href: "/admin", label: "Bảng điều khiển" },
      { href: "/admin/users", label: "Người dùng" },
      { href: "/admin/reviews", label: "Kiểm duyệt đánh giá" },
    ],
  },
];

export default function ShopFooter() {
  return (
    <footer className="mt-20 border-t border-slate-200 bg-white">
      <div className="shop-container py-12">
        <div className="grid gap-10 md:grid-cols-[1.4fr_repeat(3,1fr)]">
          <div>
            <Link href="/" aria-label="SilkRoad V3 - Trang chủ" className="inline-block w-[170px]">
              <Image
                src="/images/silkroad-v3-logo.svg"
                alt="SilkRoad V3"
                width={520}
                height={190}
                className="block h-auto w-full"
              />
            </Link>
            <p className="mt-4 max-w-sm text-sm leading-6 text-slate-500">
              Marketplace đa nhà bán kết nối người mua với các nhà bán đã xác
              minh. Giao diện được xây dựng trên các API hiện có của Product
              Service và User Service.
            </p>
            <div className="mt-4 flex flex-wrap gap-2 text-xs text-slate-500">
              <span className="rounded-full bg-slate-100 px-2.5 py-1">Next.js</span>
              <span className="rounded-full bg-slate-100 px-2.5 py-1">Tailwind CSS</span>
              <span className="rounded-full bg-slate-100 px-2.5 py-1">Spring Boot APIs</span>
            </div>
          </div>
          {COLUMNS.map((column) => (
            <div key={column.title}>
              <h3 className="text-sm font-bold text-slate-900">{column.title}</h3>
              <ul className="mt-3 space-y-2.5">
                {column.links.map((link) => (
                  <li key={link.href + link.label}>
                    <Link
                      href={link.href}
                      className="text-sm text-slate-500 transition hover:text-brand-700"
                    >
                      {link.label}
                    </Link>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>
        <div className="mt-10 flex flex-col gap-2 border-t border-slate-100 pt-6 text-xs text-slate-500 sm:flex-row sm:items-center sm:justify-between">
          <p>© {new Date().getFullYear()} NguyenNgocLau Microservices. Dự án học tập.</p>
          <p>Product Service :8081 · User Service :8082</p>
        </div>
      </div>
    </footer>
  );
}
