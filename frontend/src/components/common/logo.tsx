"use client";

import Image from "next/image";
import Link from "next/link";
import { useState } from "react";
import { cn } from "@/lib/utils";
import { SITE } from "@/lib/site";

export function Logo({ className, inverted = false, href = "/" }: { className?: string; inverted?: boolean; href?: string }) {
  const [missing, setMissing] = useState(false);

  return (
    <Link href={href} aria-label={`${SITE.name} — home`} className={cn("inline-flex items-center gap-2", className)}>
      {!missing && (
        <Image
          src={SITE.logo}
          alt=""
          width={577}
          height={490}
          priority
          className={cn("h-9 w-auto object-contain sm:h-10", inverted && "rounded bg-white p-1")}
          onError={() => setMissing(true)}
        />
      )}
      <span className="flex flex-col leading-none">
        <span className={cn("font-heading text-sm font-extrabold tracking-tight sm:text-base", inverted ? "text-white" : "text-navy")}>
          DEVANSH <span className="text-orange">ELECTRICALS</span>
        </span>
        <span className={cn("mt-1 text-[9px] font-semibold tracking-[0.16em] uppercase", inverted ? "text-white/60" : "text-subtle")}>
          {SITE.tagline}
        </span>
      </span>
    </Link>
  );
}
