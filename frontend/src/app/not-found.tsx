import Link from "next/link";
import { Zap } from "lucide-react";
import { buttonVariants } from "@/components/ui/button";

export default function NotFound() {
  return (
    <main className="flex min-h-screen flex-col items-center justify-center bg-surface px-6 text-center">
      <span className="flex size-14 items-center justify-center rounded-full bg-white text-orange ring-1 ring-line">
        <Zap className="size-7" aria-hidden />
      </span>
      <p className="eyebrow mt-6">Error 404</p>
      <h1 className="mt-2 text-3xl font-extrabold text-navy">This page isn&apos;t wired up</h1>
      <p className="mt-3 max-w-md text-sm text-subtle">The page you&apos;re looking for doesn&apos;t exist or may have moved.</p>
      <div className="mt-8 flex gap-3">
        <Link href="/" className={buttonVariants({ size: "xl" })}>
          Go to homepage
        </Link>
        <Link href="/products" className={buttonVariants({ variant: "outline", size: "xl" })}>
          Browse products
        </Link>
      </div>
    </main>
  );
}
