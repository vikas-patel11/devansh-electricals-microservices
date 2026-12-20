"use client";

import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { NativeSelect } from "@/components/common/form-controls";

/** The two sort orders Product Service's search supports: newest (createdAt desc) and name (A–Z). */
export function SortSelect() {
  const router = useRouter();
  const pathname = usePathname();
  const params = useSearchParams();

  return (
    <div className="flex items-center gap-2">
      <label htmlFor="sort" className="text-sm whitespace-nowrap text-subtle">
        Sort by
      </label>
      <NativeSelect
        id="sort"
        className="h-9 w-40"
        value={params.get("sort") ?? "newest"}
        onChange={(e) => {
          const next = new URLSearchParams(params);
          next.set("sort", e.target.value);
          next.delete("page");
          router.push(`${pathname}?${next.toString()}`);
        }}
      >
        <option value="newest">Newest first</option>
        <option value="name">Name (A–Z)</option>
      </NativeSelect>
    </div>
  );
}
