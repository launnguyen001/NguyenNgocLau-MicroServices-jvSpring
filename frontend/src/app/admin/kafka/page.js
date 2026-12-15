"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import Icon from "@/components/icons";
import { AdminKafkaSkeleton, AdminTableSkeleton, NanoReveal } from "@/components/nano-loading";
import { Alert, Badge, Button, Card, EmptyState, PageHeader } from "@/components/ui";
import { useAsync } from "@/lib/hooks";
import { api, qs } from "@/lib/api";
import { formatDateTime, formatNumber } from "@/lib/format";

export default function AdminKafkaPage() {
  const [query, setQuery] = useState("");
  const [peakConsumerLag, setPeakConsumerLag] = useState(0);
  const overview = useAsync(() => api.product.get("/admin/kafka/overview"), []);
  const reload = overview.reload;
  const refresh = useCallback(() => reload().catch(() => {}), [reload]);
  useEffect(() => {
    let active = true;
    let timer;
    const poll = () => {
      refresh().finally(() => {
        if (active) timer = window.setTimeout(poll, 5000);
      });
    };
    timer = window.setTimeout(poll, 5000);
    return () => { active = false; window.clearTimeout(timer); };
  }, [refresh]);
  const data = overview.data;
  useEffect(() => {
    if (data?.status === "CONNECTED") {
      const sampledLag = (data.consumerGroups || []).reduce((sum, group) => sum + Number(group.lag || 0), 0);
      setPeakConsumerLag((peak) => Math.max(peak, sampledLag));
    }
  }, [data]);
  const recentEvents = useAsync(
    () => api.product.get(qs("/admin/kafka/events", { limit: 50 })),
    [],
  );
  const reloadEvents = recentEvents.reload;
  useEffect(() => {
    const timer = window.setInterval(() => reloadEvents().catch(() => {}), 30000);
    return () => window.clearInterval(timer);
  }, [reloadEvents]);
  const refreshAll = useCallback(() => {
    refresh();
    reloadEvents().catch(() => {});
  }, [reloadEvents, refresh]);
  const totalRetainedOffsets = (data?.topics || []).reduce((sum, topic) => sum + Number(topic.retainedOffsetCount || 0), 0);
  const totalConsumerLag = (data?.consumerGroups || []).reduce((sum, group) => sum + Number(group.lag || 0), 0);
  const topics = useMemo(() => (data?.topics || []).filter((topic) => topic.name.toLowerCase().includes(query.toLowerCase())), [data, query]);
  const groups = useMemo(() => (data?.consumerGroups || []).filter((group) => group.groupId.toLowerCase().includes(query.toLowerCase())), [data, query]);

  return <NanoReveal loading={overview.loading && !data} skeleton={<AdminKafkaSkeleton />} label="Đang kết nối Kafka Broker telemetry…">
    {overview.error && !data ? <div className="mx-auto max-w-7xl p-6"><Alert tone="danger" title="Không tải được trạng thái Kafka">{overview.error.message}</Alert></div> : (
    <div className="mx-auto max-w-7xl space-y-6 px-4 py-8 sm:px-6">
    <PageHeader title="Kafka broker" description="Theo dõi kết nối broker, topics, partitions và consumer lag. Lag được tính từ offset đã commit đến offset mới nhất." actions={<Button variant="secondary" onClick={refreshAll} loading={overview.loading || recentEvents.loading}>{!(overview.loading || recentEvents.loading) && <Icon name="refresh" size={16} />} Làm mới</Button>} />
    {overview.error && <Alert tone="warning">Lần làm mới gần nhất lỗi: {overview.error.message}</Alert>}
    {data?.status !== "UNAVAILABLE" && <Card className="overflow-hidden border-brand-200 shadow-sm"><div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 bg-brand-50/60 px-5 py-4"><div><h2 className="text-lg font-extrabold text-slate-900">Tiến trình event trên broker</h2><p className="mt-1 text-sm text-slate-600">Event đã ghi Kafka được đối chiếu với committed offset của các consumer group.</p></div><div className="flex flex-wrap gap-2"><Badge tone="green">{formatNumber(recentEvents.data?.completedCount || 0)} đã xử lý</Badge><Badge tone="amber">{formatNumber(recentEvents.data?.pendingCount || 0)} đang chờ</Badge>{Boolean(recentEvents.data?.failedCount) && <Badge tone="red">{formatNumber(recentEvents.data.failedCount)} lỗi / DLT</Badge>}</div></div>{recentEvents.error ? <Alert tone="danger" className="m-4" title="Không tải được danh sách event">{recentEvents.error.message}</Alert> : recentEvents.loading && !recentEvents.data ? <div className="p-5"><AdminTableSkeleton rows={4} cols={6} compactBanner label="Đang nạp event stream…" /></div> : recentEvents.data?.events?.length ? <div className="overflow-x-auto"><table className="data-table"><thead><tr><th>Trạng thái</th><th>Thời điểm</th><th>Topic / event</th><th>Producer</th><th>Consumer progress</th><th>Partition / offset</th></tr></thead><tbody>{recentEvents.data.events.map((event) => <tr key={`${event.topic}-${event.partition}-${event.offset}`}><td><EventStatus status={event.status} /></td><td className="whitespace-nowrap text-xs">{event.kafkaTimestamp >= 0 ? formatDateTime(new Date(event.kafkaTimestamp).toISOString()) : "—"}</td><td><div className="font-mono text-xs font-semibold">{event.topic}</div><div className="mt-1 text-[11px] text-slate-500">{event.eventType}</div></td><td className="text-xs">{event.producer || "—"}</td><td><div className="flex flex-wrap gap-1">{event.consumerProgress?.length ? event.consumerProgress.map((consumer) => <span key={consumer.groupId} className={`rounded px-1.5 py-1 text-[10px] ${consumer.status === "DONE" ? "bg-emerald-50 text-emerald-700" : "bg-amber-50 text-amber-800"}`} title={`committed offset ${consumer.committedOffset}; lag từ event ${consumer.lag}`}>{consumer.groupId}: {consumer.status === "DONE" ? "xong" : `đợi · lag ${formatNumber(consumer.lag)}`}</span>) : <span className="text-xs text-slate-500">Chưa xác định consumer</span>}</div></td><td className="whitespace-nowrap font-mono text-xs">p{event.partition} · {formatNumber(event.offset)}</td></tr>)}</tbody></table></div> : <EmptyState icon="database" title="Chưa có event trên broker" description="Event sẽ xuất hiện tại đây sau khi publisher ghi vào Kafka." />}<div className="border-t border-slate-100 px-5 py-3 text-[11px] text-slate-500">Hiển thị {formatNumber(recentEvents.data?.returned || 0)} event gần nhất trên mọi topic · snapshot chỉ đọc · cập nhật mỗi 30 giây. Event được coi là xong khi consumer commit offset lớn hơn offset của event.</div></Card>}
    {data?.status === "UNAVAILABLE" ? <Alert tone="danger" title="Broker không khả dụng">{data.error || "Không kết nối được Kafka."}<div className="mt-1 text-xs">Bootstrap servers: {data.bootstrapServers}</div></Alert> : <>
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-6">
        <Card className="p-5"><div className="text-xs font-semibold uppercase tracking-wide text-slate-500">Kết nối</div><div className="mt-2 flex items-center gap-2"><Badge tone="green">CONNECTED</Badge><span className="text-xs text-slate-500">{data?.bootstrapServers}</span></div></Card>
        <Metric label="Broker" value={data?.brokerCount} icon="server" />
        <Metric label="Topic" value={data?.topicCount} icon="layers" />
        <Metric label="Consumer group" value={data?.consumerGroups?.length} icon="users" />
        <Metric label="Offset còn lưu · ước tính" value={totalRetainedOffsets} icon="database" />
        <Metric label="Consumer lag · tổng group" value={totalConsumerLag} icon="clock" />
        <Metric label="Lag cao nhất phiên" value={peakConsumerLag} icon="clock" />
      </div>
      <div className="flex flex-wrap items-center justify-between gap-3"><div><h2 className="text-lg font-bold text-slate-900">Topics & consumer groups</h2><p className="text-sm text-slate-500">Dữ liệu broker lấy lúc {formatDateTime(data?.sampledAt)} · lag tự làm mới mỗi 5 giây · đỉnh lag giữ đến khi tải lại trang</p></div><input className="input w-full sm:max-w-xs" value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Tìm topic hoặc group…" /></div>
      <Card className="overflow-hidden"><div className="border-b border-slate-100 px-5 py-4"><h3 className="font-bold text-slate-900">Consumer groups</h3><p className="mt-1 text-xs text-slate-500">Progress tính từ earliest offset đến committed offset trên các partition đã commit; lag là số offset còn lại.</p></div>{groups.length ? <div className="overflow-x-auto"><table className="data-table"><thead><tr><th>Group</th><th>Trạng thái</th><th>Consumers</th><th>Partitions đã commit</th><th>Progress</th><th className="text-right">Lag</th></tr></thead><tbody>{groups.map((group) => <tr key={group.groupId}><td className="font-mono text-xs font-semibold">{group.groupId}</td><td><Badge tone={group.state === "STABLE" ? "green" : group.state === "EMPTY" ? "amber" : "blue"}>{group.state}</Badge></td><td>{formatNumber(group.members)}</td><td>{formatNumber(group.partitions?.length || 0)}</td><td><Progress value={group.progressPercent} /></td><td className={`text-right font-bold ${group.lag ? "text-amber-700" : "text-emerald-700"}`}>{formatNumber(group.lag)}</td></tr>)}</tbody></table></div> : <EmptyState icon="users" title="Không có consumer group" description="Broker chưa có consumer group phù hợp với bộ lọc." />}</Card>
      <Card className="overflow-hidden"><div className="border-b border-slate-100 px-5 py-4"><h3 className="font-bold text-slate-900">Event streams & tiến trình</h3><p className="mt-1 text-xs text-slate-500">Mỗi topic là một event stream. Có thể có nhiều consumer group đọc độc lập cùng một topic.</p></div>{topics.length ? <div className="overflow-x-auto"><table className="data-table"><thead><tr><th>Topic / producer</th><th>Partitions</th><th>Offset còn lưu (ước tính)</th><th>Consumer progress</th><th>Replica health</th><th>Partition details</th></tr></thead><tbody>{topics.map((topic) => <tr key={topic.name}><td><div className="font-mono text-xs font-semibold">{topic.name}</div><div className="mt-1 text-xs text-slate-500">{topic.producerService}</div></td><td>{formatNumber(topic.partitionCount)}</td><td><div className="font-semibold">{formatNumber(topic.retainedOffsetCount)}</div><div className="text-[10px] text-slate-500">offset span trong broker</div></td><td><div className="font-semibold">{formatNumber(topic.totalConsumerLag || 0)} lag</div>{topic.consumerGroups?.length ? <div className="mt-1 flex flex-wrap gap-1">{topic.consumerGroups.map((group) => <span key={group.groupId} className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] text-slate-600" title={`${group.committedPartitions} partitions có commit offset`}>{group.groupId}: {formatNumber(group.lag)} lag · {Number(group.progressPercent || 0)}%</span>)}</div> : <span className="text-xs text-amber-700">Chưa thấy consumer commit offset</span>}</td><td>{topic.underReplicatedPartitions ? <Badge tone="amber">{topic.underReplicatedPartitions} under-replicated</Badge> : <Badge tone="green">Healthy</Badge>}</td><td><div className="flex flex-wrap gap-1">{topic.partitions.map((partition) => <span key={partition.partition} title={`offset ${partition.firstOffset}–${partition.latestOffset} · leader ${partition.leader} · ISR ${partition.inSyncReplicas}/${partition.replicas}`} className={`rounded-md px-2 py-1 font-mono text-[10px] ${partition.underReplicated ? "bg-amber-50 text-amber-800" : "bg-slate-100 text-slate-600"}`}>p{partition.partition} · {formatNumber(partition.retainedOffsets)} offsets · ISR {partition.inSyncReplicas}/{partition.replicas}</span>)}</div></td></tr>)}</tbody></table></div> : <EmptyState icon="layers" title="Không có topic" description="Không tìm thấy topic theo nội dung tìm kiếm." />}</Card>
      <Card className="p-4 text-xs leading-5 text-slate-500">Offset span là ước lượng số bản ghi còn lưu; Kafka compaction hoặc offset gaps có thể làm lệch số event thực. Consumer lag là số offset chưa commit tính riêng theo từng group; tổng lag có thể đếm cùng một event nhiều lần nếu nhiều group cùng consume.</Card>
    </>}
  </div>)}
  </NanoReveal>;
}

function Metric({ label, value, icon }) {
  return <Card className="p-5"><div className="flex items-center justify-between"><div className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</div><Icon name={icon} size={17} className="text-slate-400" /></div><div className="mt-2 text-2xl font-extrabold text-slate-900">{formatNumber(value || 0)}</div></Card>;
}

function Progress({ value }) {
  const percent = Math.max(0, Math.min(100, Number(value || 0)));
  return <div className="flex min-w-24 items-center gap-2"><div className="h-2 flex-1 overflow-hidden rounded-full bg-slate-100"><div className="h-full rounded-full bg-brand-600" style={{ width: `${percent}%` }} /></div><span className="text-xs font-semibold tabular-nums">{percent}%</span></div>;
}

function EventStatus({ status }) {
  const metadata = {
    DONE: { label: "Đã xử lý", tone: "green" },
    WAITING: { label: "Đang chờ", tone: "amber" },
    FAILED: { label: "Lỗi / DLT", tone: "red" },
    UNTRACKED: { label: "Chưa có consumer", tone: "slate" },
  }[status] || { label: status || "Không rõ", tone: "slate" };
  return <Badge tone={metadata.tone}>{metadata.label}</Badge>;
}
