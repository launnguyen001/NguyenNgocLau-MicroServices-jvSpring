import { AuthSessionSkeleton } from "@/components/nano-loading";

export default function RootLoading() {
  return (
    <AuthSessionSkeleton
      title="Đang khởi tạo hệ thống…"
      subtitle="NNL MARKET · NANOTECH CORE"
    />
  );
}
