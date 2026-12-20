import type { ReactNode } from "react";
import { cn } from "@/lib/utils";

/** Lightweight admin table: consistent header, row hover, horizontal scroll on small screens. */
export function AdminTable({ head, children, minWidth = "48rem" }: { head: ReactNode[]; children: ReactNode; minWidth?: string }) {
  return (
    <div className="overflow-x-auto rounded-xl border border-line bg-white">
      <table className="w-full text-sm" style={{ minWidth }}>
        <thead className="border-b border-line bg-surface text-left text-xs tracking-wider text-subtle uppercase">
          <tr>
            {head.map((h, i) => (
              <th key={i} scope="col" className="px-4 py-3 font-semibold whitespace-nowrap">
                {h}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-line">{children}</tbody>
      </table>
    </div>
  );
}

export function Td({ children, className }: { children: ReactNode; className?: string }) {
  return <td className={cn("px-4 py-3 align-middle", className)}>{children}</td>;
}

export function TableMessage({ colSpan, children }: { colSpan: number; children: ReactNode }) {
  return (
    <tr>
      <td colSpan={colSpan} className="px-4 py-12 text-center text-sm text-subtle">
        {children}
      </td>
    </tr>
  );
}
