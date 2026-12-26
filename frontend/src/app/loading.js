import { AuthSessionSkeleton } from "@/components/nano-loading";

export default function RootLoading() {
  return (
    <AuthSessionSkeleton
      title="Đang khởi tạo hệ thống…"
      subtitle="SILKROAD V3 · NANOTECH CORE"
    />
  );
}
