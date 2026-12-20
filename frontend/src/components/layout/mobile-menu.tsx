"use client";

import { Menu } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { Sheet, SheetContent, SheetHeader, SheetTitle, SheetTrigger } from "@/components/ui/sheet";
import { useLogout, useSession } from "@/hooks/use-session";
import type { Category } from "@/types/api";

export function MobileMenu({ categories }: { categories: Category[] }) {
  const [open, setOpen] = useState(false);
  const { user, isStaff } = useSession();
  const logout = useLogout();
  const close = () => setOpen(false);

  const link = "block rounded-md px-3 py-2.5 text-sm font-medium text-ink hover:bg-surface";

  return (
    <Sheet open={open} onOpenChange={setOpen}>
      <SheetTrigger className="inline-flex size-11 items-center justify-center rounded-lg text-ink hover:bg-surface lg:hidden" aria-label="Open menu">
        <Menu className="size-5" />
      </SheetTrigger>
      <SheetContent side="left" className="w-80 overflow-y-auto p-0">
        <SheetHeader className="border-b border-line px-5 py-4">
          <SheetTitle className="font-heading text-navy">Menu</SheetTitle>
        </SheetHeader>
        <nav className="space-y-6 px-3 py-4" aria-label="Mobile">
          <div>
            <p className="px-3 pb-1 text-xs font-semibold tracking-wider text-subtle uppercase">Shop</p>
            <Link href="/products" onClick={close} className={link}>
              All products
            </Link>
            <Link href="/categories" onClick={close} className={link}>
              All categories
            </Link>
            {categories.map((c) => (
              <Link key={c.id} href={`/products?categoryId=${c.id}`} onClick={close} className={link}>
                {c.name}
              </Link>
            ))}
          </div>
          <div>
            <p className="px-3 pb-1 text-xs font-semibold tracking-wider text-subtle uppercase">Account</p>
            {user ? (
              <>
                <Link href="/account" onClick={close} className={link}>
                  My account
                </Link>
                <Link href="/account/orders" onClick={close} className={link}>
                  My orders
                </Link>
                <Link href="/cart" onClick={close} className={link}>
                  Cart
                </Link>
                {isStaff && (
                  <Link href="/admin" onClick={close} className={link}>
                    Dashboard
                  </Link>
                )}
                <button type="button" onClick={() => logout.mutate()} className={`${link} w-full text-left text-error`}>
                  Sign out
                </button>
              </>
            ) : (
              <>
                <Link href="/login" onClick={close} className={link}>
                  Sign in
                </Link>
                <Link href="/register" onClick={close} className={link}>
                  Create account
                </Link>
              </>
            )}
          </div>
        </nav>
      </SheetContent>
    </Sheet>
  );
}
