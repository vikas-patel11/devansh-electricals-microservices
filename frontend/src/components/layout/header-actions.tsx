"use client";

import { ChevronDown, LayoutDashboard, LogOut, MapPin, Package, ShoppingCart, User } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { useCartCount } from "@/hooks/use-cart";
import { useLogout, useSession } from "@/hooks/use-session";

export function CartButton() {
  const count = useCartCount();
  return (
    <Link
      href="/cart"
      className="relative inline-flex size-11 items-center justify-center rounded-lg text-ink transition hover:bg-surface"
      aria-label={count > 0 ? `Cart, ${count} item${count === 1 ? "" : "s"}` : "Cart"}
    >
      <ShoppingCart className="size-5" aria-hidden />
      {count > 0 && (
        <span className="absolute top-1 right-1 flex h-5 min-w-5 items-center justify-center rounded-full bg-orange px-1 text-[11px] font-bold text-white tabular-nums">
          {count > 99 ? "99+" : count}
        </span>
      )}
    </Link>
  );
}

export function AccountMenu() {
  const { user, isLoading, isStaff } = useSession();
  const logout = useLogout();
  const router = useRouter();

  if (isLoading) return <div className="h-11 w-24 animate-pulse rounded-lg bg-surface" aria-hidden />;

  if (!user) {
    return (
      <Link
        href="/login"
        className="inline-flex h-11 items-center gap-2 rounded-lg px-3 text-sm font-semibold text-ink transition hover:bg-surface"
      >
        <User className="size-5" aria-hidden />
        <span className="hidden sm:inline">Sign in</span>
      </Link>
    );
  }

  return (
    <DropdownMenu>
      <DropdownMenuTrigger className="inline-flex h-11 items-center gap-2 rounded-lg px-3 text-sm font-semibold text-ink outline-none transition hover:bg-surface focus-visible:ring-3 focus-visible:ring-navy/15">
        <span className="flex size-7 items-center justify-center rounded-full bg-navy text-xs font-bold text-white" aria-hidden>
          {user.firstName?.[0]?.toUpperCase() ?? "U"}
        </span>
        <span className="hidden max-w-28 truncate sm:inline">{user.firstName}</span>
        <ChevronDown className="size-4 text-subtle" aria-hidden />
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-56">
        <DropdownMenuLabel>
          <span className="block truncate text-sm font-semibold text-ink">
            {user.firstName} {user.lastName}
          </span>
          <span className="block truncate text-xs font-normal text-subtle">{user.email}</span>
        </DropdownMenuLabel>
        <DropdownMenuSeparator />
        <DropdownMenuItem onClick={() => router.push("/account")}>
          <User /> My account
        </DropdownMenuItem>
        <DropdownMenuItem onClick={() => router.push("/account/orders")}>
          <Package /> My orders
        </DropdownMenuItem>
        <DropdownMenuItem onClick={() => router.push("/account/addresses")}>
          <MapPin /> Addresses
        </DropdownMenuItem>
        {isStaff && (
          <>
            <DropdownMenuSeparator />
            <DropdownMenuItem onClick={() => router.push("/admin")}>
              <LayoutDashboard /> {user.role === "ADMIN" ? "Admin dashboard" : "Seller dashboard"}
            </DropdownMenuItem>
          </>
        )}
        <DropdownMenuSeparator />
        <DropdownMenuItem variant="destructive" disabled={logout.isPending} onClick={() => logout.mutate()}>
          <LogOut /> {logout.isPending ? "Signing out…" : "Sign out"}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
