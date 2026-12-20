"use client";

import { AlertTriangle } from "lucide-react";
import Link from "next/link";
import { Button, buttonVariants } from "@/components/ui/button";

export default function GlobalError({ reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return (
    <main className="flex min-h-[70vh] flex-col items-center justify-center px-6 text-center">
      <span className="flex size-14 items-center justify-center rounded-full bg-red-50 text-error ring-1 ring-red-200">
        <AlertTriangle className="size-7" aria-hidden />
      </span>
      <h1 className="mt-6 text-2xl font-extrabold text-navy">Something went wrong</h1>
      <p className="mt-2 max-w-md text-sm text-subtle">An unexpected error occurred while loading this page. Please try again.</p>
      <div className="mt-8 flex gap-3">
        <Button size="xl" onClick={reset}>
          Try again
        </Button>
        <Link href="/" className={buttonVariants({ variant: "outline", size: "xl" })}>
          Go to homepage
        </Link>
      </div>
    </main>
  );
}
