import Image from "next/image";
import { Zap } from "lucide-react";
import { cn } from "@/lib/utils";

/**
 * Consistent square product image frame. Uses the backend's real image URL
 * when there is one; otherwise a neutral placeholder — never a stock photo of
 * some other product.
 */
export function ProductImage({
  src,
  alt,
  className,
  sizes = "(min-width: 1024px) 25vw, (min-width: 640px) 33vw, 50vw",
  priority = false,
}: {
  src?: string | null;
  alt: string;
  className?: string;
  sizes?: string;
  priority?: boolean;
}) {
  return (
    <div className={cn("relative aspect-square overflow-hidden rounded-lg bg-surface", className)}>
      {src ? (
        <Image src={src} alt={alt} fill sizes={sizes} priority={priority} className="object-contain p-3" />
      ) : (
        <div className="flex size-full flex-col items-center justify-center gap-2 text-slate-300" aria-label={`${alt} — image coming soon`} role="img">
          <Zap className="size-10" strokeWidth={1.5} aria-hidden />
          <span className="text-[11px] font-medium tracking-wide text-slate-400 uppercase">Image coming soon</span>
        </div>
      )}
    </div>
  );
}
