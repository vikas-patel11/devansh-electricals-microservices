import { BadgeCheck, ShieldCheck, Truck } from "lucide-react";
import Link from "next/link";
import { Logo } from "@/components/common/logo";
import { SITE } from "@/lib/site";

export default function AuthLayout({ children }: LayoutProps<"/">) {
  return (
    <div className="grid min-h-screen lg:grid-cols-[1fr_1.1fr]">
      <aside className="relative hidden overflow-hidden bg-navy-deep p-12 text-white lg:flex lg:flex-col lg:justify-between">
        <div
          aria-hidden
          className="absolute inset-0 opacity-[0.07]"
          style={{
            backgroundImage:
              "linear-gradient(to right, #fff 1px, transparent 1px), linear-gradient(to bottom, #fff 1px, transparent 1px)",
            backgroundSize: "44px 44px",
          }}
        />
        <div aria-hidden className="absolute -bottom-40 -left-24 size-[30rem] rounded-full bg-orange/20 blur-3xl" />
        <Logo inverted className="relative" />
        <div className="relative">
          <p className="eyebrow">{SITE.tagline}</p>
          <h2 className="mt-4 text-4xl leading-tight font-extrabold">
            Everything Electrical.
            <br />
            <span className="text-orange">One Trusted Store.</span>
          </h2>
          <ul className="mt-8 space-y-4 text-sm text-white/80">
            <li className="flex items-center gap-3"><BadgeCheck className="size-5 text-orange" aria-hidden /> Genuine products from trusted brands</li>
            <li className="flex items-center gap-3"><Truck className="size-5 text-orange" aria-hidden /> Every order tracked to your door</li>
            <li className="flex items-center gap-3"><ShieldCheck className="size-5 text-orange" aria-hidden /> Verified, secure accounts</li>
          </ul>
        </div>
        <p className="relative text-xs tracking-[0.18em] text-white/50 uppercase">{SITE.secondaryTagline}</p>
      </aside>
      <main className="flex flex-col px-5 py-8 sm:px-10">
        <div className="flex items-center justify-between lg:justify-end">
          <Logo className="lg:hidden" />
          <Link href="/" className="text-sm font-medium text-subtle hover:text-navy">
            ← Back to store
          </Link>
        </div>
        <div className="mx-auto flex w-full max-w-md flex-1 flex-col justify-center py-10">{children}</div>
      </main>
    </div>
  );
}
