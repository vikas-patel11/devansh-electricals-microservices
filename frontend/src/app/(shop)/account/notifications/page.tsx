"use client";

import { useQuery } from "@tanstack/react-query";
import { Bell } from "lucide-react";
import { useState } from "react";
import { Pagination } from "@/components/common/pagination";
import { PageTitle } from "@/components/common/section-heading";
import { EmptyState, ErrorState } from "@/components/common/states";
import { StatusBadge } from "@/components/common/status-badge";
import { Skeleton } from "@/components/ui/skeleton";
import { notificationApi } from "@/lib/api/endpoints";
import { formatDate } from "@/lib/utils/format";

const TONE = { SENT: "success", PENDING: "info", FAILED: "warning", ABANDONED: "danger" } as const;
const LABEL = { SENT: "Sent", PENDING: "Queued", FAILED: "Retrying", ABANDONED: "Not delivered" } as const;

export default function NotificationsPage() {
  const [page, setPage] = useState(0);
  const { data, isLoading, isError } = useQuery({
    queryKey: ["my-notifications", page],
    queryFn: () => notificationApi.mine(page, 20),
    placeholderData: (prev) => prev,
  });

  return (
    <div className="space-y-6">
      <PageTitle title="Notifications" description="Emails we've sent you about your orders." />
      {isLoading ? (
        <Skeleton className="h-64 rounded-xl" />
      ) : isError ? (
        <ErrorState description="Notifications couldn't be loaded." />
      ) : !data || data.content.length === 0 ? (
        <EmptyState icon={Bell} title="No notifications yet" description="Order and delivery updates will show up here." />
      ) : (
        <>
          <ul className="divide-y divide-line rounded-xl border border-line bg-white">
            {data.content.map((n) => (
              <li key={n.id} className="flex flex-wrap items-center justify-between gap-3 p-4">
                <div className="min-w-0">
                  <p className="font-medium text-ink">{n.subject ?? n.templateKey.replaceAll("_", " ").toLowerCase()}</p>
                  <p className="text-xs text-subtle">
                    {n.channel} · {formatDate(n.sentAt ?? n.createdAt, true)}
                  </p>
                </div>
                <StatusBadge label={LABEL[n.status]} tone={TONE[n.status]} />
              </li>
            ))}
          </ul>
          <Pagination page={data.pageNo} totalPages={data.totalPages} onPageChange={setPage} />
        </>
      )}
    </div>
  );
}
