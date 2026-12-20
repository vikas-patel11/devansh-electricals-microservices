import { BadgeCheck, ReceiptText, ShieldCheck, Truck } from "lucide-react";
import Link from "next/link";
import { Logo } from "@/components/common/logo";
import { SITE } from "@/lib/site";

const COLUMNS = [
  {
    title: "Shop",
    links: [
      { href: "/products", label: "All products" },
      { href: "/categories", label: "Categories" },
      { href: "/products?sort=newest", label: "New arrivals" },
    ],
  },
  {
    title: "My account",
    links: [
      { href: "/account", label: "Profile" },
      { href: "/account/orders", label: "Orders & tracking" },
      { href: "/account/addresses", label: "Addresses" },
      { href: "/cart", label: "Cart" },
    ],
  },
  {
    title: "Help",
    links: [
      { href: "/login", label: "Sign in" },
      { href: "/register", label: "Create an account" },
      { href: "/forgot-password", label: "Reset password" },
    ],
  },
];

const PROMISES = [
  { icon: BadgeCheck, title: "Genuine products", text: "Sourced from trusted brands" },
  { icon: ReceiptText, title: "GST invoice", text: "Tax shown line by line" },
  { icon: Truck, title: "Tracked delivery", text: "Follow every shipment" },
  { icon: ShieldCheck, title: "Secure checkout", text: "Your account stays protected" },
];

export function SiteFooter() {
  return (
    <footer className="mt-auto bg-navy-deep text-white">
      <div className="border-b border-white/10">
        <div className="container-page grid grid-cols-2 gap-6 py-8 lg:grid-cols-4">
          {PROMISES.map(({ icon: Icon, title, text }) => (
            <div key={title} className="flex items-start gap-3">
              <Icon className="mt-0.5 size-5 shrink-0 text-orange" aria-hidden />
              <div>
                <p className="text-sm font-semibold">{title}</p>
                <p className="text-xs text-white/60">{text}</p>
              </div>
            </div>
          ))}
        </div>
      </div>

      <div className="container-page grid gap-10 py-12 md:grid-cols-[1.4fr_repeat(3,1fr)]">
        <div className="space-y-4">
          <Logo inverted />
          <p className="max-w-xs text-sm leading-relaxed text-white/70">{SITE.description}</p>
          <p className="text-xs font-semibold tracking-[0.18em] text-orange uppercase">{SITE.secondaryTagline}</p>
        </div>
        {COLUMNS.map((col) => (
          <div key={col.title}>
            <h2 className="text-sm font-bold tracking-wide">{col.title}</h2>
            <ul className="mt-4 space-y-2.5">
              {col.links.map((l) => (
                <li key={l.href}>
                  <Link href={l.href} className="text-sm text-white/70 transition hover:text-white">
                    {l.label}
                  </Link>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </div>

      <div className="border-t border-white/10">
        <div className="container-page flex flex-col gap-2 py-5 text-xs text-white/50 sm:flex-row sm:items-center sm:justify-between">
          <p>© {SITE.name}. All rights reserved.</p>
          <p className="tracking-[0.18em] uppercase">{SITE.tagline}</p>
        </div>
      </div>
    </footer>
  );
}
