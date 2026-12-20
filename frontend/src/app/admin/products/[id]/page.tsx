import { notFound } from "next/navigation";
import { Suspense } from "react";
import { ProductEditor } from "@/components/admin/product-editor";
import { Skeleton } from "@/components/ui/skeleton";

async function Editor({ params }: { params: PageProps<"/admin/products/[id]">["params"] }) {
  const id = Number((await params).id);
  if (!Number.isInteger(id) || id <= 0) notFound();
  return <ProductEditor productId={id} />;
}

export default function AdminProductPage({ params }: PageProps<"/admin/products/[id]">) {
  return (
    <Suspense fallback={<Skeleton className="h-[30rem] rounded-xl" />}>
      <Editor params={params} />
    </Suspense>
  );
}
