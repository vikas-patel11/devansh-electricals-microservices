import { notFound } from "next/navigation";
import { Suspense } from "react";
import { LeaseDetailView } from "@/components/admin/rental/lease-detail";
import { Skeleton } from "@/components/ui/skeleton";

async function Detail({ params }: { params: PageProps<"/admin/rentals/leases/[id]">["params"] }) {
  const id = Number((await params).id);
  if (!Number.isInteger(id) || id <= 0) notFound();
  return <LeaseDetailView id={id} />;
}

export default function RentalLeasePage({ params }: PageProps<"/admin/rentals/leases/[id]">) {
  return (
    <Suspense fallback={<Skeleton className="h-[32rem] rounded-xl" />}>
      <Detail params={params} />
    </Suspense>
  );
}
