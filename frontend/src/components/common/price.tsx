import { cn } from "@/lib/utils";
import { discountPercent, formatPrice } from "@/lib/utils/format";

/** Shows exactly what the backend returned: the effective price, plus the struck-through MRP only when a real discount exists. */
export function Price({
  price,
  discountPrice,
  size = "md",
  className,
}: {
  price: number;
  discountPrice?: number | null;
  size?: "sm" | "md" | "lg";
  className?: string;
}) {
  const pct = discountPercent(price, discountPrice);
  const effective = pct ? (discountPrice as number) : price;
  return (
    <div className={cn("flex flex-wrap items-baseline gap-x-2 gap-y-1", className)}>
      <span
        className={cn(
          "font-heading font-bold text-ink tabular-nums",
          size === "sm" && "text-base",
          size === "md" && "text-lg",
          size === "lg" && "text-3xl",
        )}
      >
        {formatPrice(effective)}
      </span>
      {pct && (
        <>
          <span className={cn("text-subtle line-through tabular-nums", size === "lg" ? "text-base" : "text-sm")}>
            {formatPrice(price)}
          </span>
          <span className="rounded bg-orange/10 px-1.5 py-0.5 text-xs font-bold text-orange-dark">{pct}% off</span>
        </>
      )}
    </div>
  );
}
