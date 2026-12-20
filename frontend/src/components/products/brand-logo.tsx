import Image from "next/image";
import { cn } from "@/lib/utils";

/** A brand's logo when it has one, otherwise its name set in type — never a substitute mark. */
export function BrandLogo({
  name,
  logoUrl,
  className,
  sizes = "120px",
  align = "center",
}: {
  name: string;
  logoUrl: string | null | undefined;
  /** Sets the box; the logo is contained within it. */
  className?: string;
  sizes?: string;
  align?: "center" | "left";
}) {
  if (!logoUrl) {
    return (
      <span className={cn("inline-flex items-center font-heading font-extrabold tracking-tight text-navy", align === "left" ? "justify-start" : "justify-center", className)}>
        {name}
      </span>
    );
  }
  return (
    <span className={cn("relative inline-block", className)}>
      <Image src={logoUrl} alt={name} fill sizes={sizes} className={cn("object-contain", align === "left" && "object-left")} />
    </span>
  );
}
