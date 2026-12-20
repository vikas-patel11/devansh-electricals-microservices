"use client";

import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { NativeSelect } from "@/components/common/form-controls";

/** Status filter stored in the URL (?status=…) so filtered views are linkable from the dashboard. */
export function useUrlStatus(): [string | undefined, (s: string) => void] {
  const params = useSearchParams();
  const router = useRouter();
  const pathname = usePathname();
  const status = params.get("status") || undefined;
  const set = (s: string) => {
    const next = new URLSearchParams(params);
    if (s) next.set("status", s);
    else next.delete("status");
    router.replace(`${pathname}${next.toString() ? `?${next}` : ""}`);
  };
  return [status, set];
}

export function StatusFilter({ value, onChange, options }: { value?: string; onChange: (v: string) => void; options: Record<string, { label: string }> }) {
  return (
    <div className="flex items-center gap-2">
      <label htmlFor="status-filter" className="text-sm text-subtle">
        Status
      </label>
      <NativeSelect id="status-filter" className="h-9 w-52 bg-white" value={value ?? ""} onChange={(e) => onChange(e.target.value)}>
        <option value="">All statuses</option>
        {Object.entries(options).map(([k, v]) => (
          <option key={k} value={k}>
            {v.label}
          </option>
        ))}
      </NativeSelect>
    </div>
  );
}
