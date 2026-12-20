"use client";

import Image from "next/image";
import Link from "next/link";
import { useState } from "react";
import { cn } from "@/lib/utils";
import { SITE } from "@/lib/site";

/**
 * Renders the official logo from /public/images/devansh-logo.png exactly as
 * supplied. If the file hasn't been placed yet, it falls back to the brand
 * name set in type — never a redrawn or substitute logo mark.
 */
export function Logo({ className, inverted = false, href = "/" }: { className?: string; inverted?: boolean; href?: string }) {
  const [missing, setMissing] = useState(false);

  return (
    <Link href={href} aria-label={`${SITE.name} — home`} className={cn("inline-flex items-center", className)}>
      {missing ? (
        <span className="flex flex-col leading-none">
          <span className={cn("font-heading text-lg font-extrabold tracking-tight", inverted ? "text-white" : "text-navy")}>
            DEVANSH <span className="text-orange">ELECTRICALS</span>
          </span>
          <span className={cn("mt-1 text-[10px] font-semibold tracking-[0.2em] uppercase", inverted ? "text-white/60" : "text-subtle")}>
            {SITE.tagline}
          </span>
        </span>
      ) : (
        <Image
          src={SITE.logo}
          alt={SITE.name}
          width={180}
          height={56}
          priority
          className={cn("h-10 w-auto object-contain sm:h-11", inverted && "rounded bg-white p-1")}
          onError={() => setMissing(true)}
        />
      )}
    </Link>
  );
}
