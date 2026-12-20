import type { Metadata } from "next";
import { Suspense } from "react";
import { AccountNav, AccountNavLinks } from "@/components/account/account-nav";

export const metadata: Metadata = { title: { default: "My account", template: "%s | My account" }, robots: { index: false } };

export default function AccountLayout({ children }: LayoutProps<"/account">) {
  return (
    <div className="container-page grid gap-8 py-10 lg:grid-cols-[14rem_1fr]">
      <aside>
        <p className="mb-3 hidden px-3 text-xs font-bold tracking-wider text-subtle uppercase lg:block">My account</p>
        <Suspense fallback={<AccountNavLinks />}>
          <AccountNav />
        </Suspense>
      </aside>
      <div className="min-w-0">{children}</div>
    </div>
  );
}
