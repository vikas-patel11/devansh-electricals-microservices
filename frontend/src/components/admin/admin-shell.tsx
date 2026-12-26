"use client";

import {
  Bell,
  BookUser,
  Boxes,
  Building2,
  ChartPie,
  ContactRound,
  DoorOpen,
  FileSignature,
  IndianRupee,
  ReceiptIndianRupee,
  Factory,
  FileBadge,
  Calculator,
  ChartColumn,
  CreditCard,
  PackagePlus,
  ReceiptText,
  FolderTree,
  LayoutDashboard,
  LogOut,
  Menu,
  Package,
  ShieldAlert,
  Settings,
  ShoppingBag,
  Store,
  Tags,
  Truck,
  Users,
  type LucideIcon,
} from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { Suspense, useState, type ReactNode } from "react";
import { Logo } from "@/components/common/logo";
import { Sheet, SheetContent, SheetHeader, SheetTitle, SheetTrigger } from "@/components/ui/sheet";
import { Skeleton } from "@/components/ui/skeleton";
import { useLogout, useSession } from "@/hooks/use-session";
import { cn } from "@/lib/utils";
import type { UserRole } from "@/types/api";

interface NavItem {
  href: string;
  label: string;
  icon: LucideIcon;
  /** Mirrors backend authorization: SELLER may manage products/variants, stock and shipments; everything else is ADMIN-only. */
  roles: UserRole[];
}

const BOTH: UserRole[] = ["ADMIN", "SELLER"];
const ADMIN: UserRole[] = ["ADMIN"];

export const ADMIN_NAV: { section: string; items: NavItem[] }[] = [
  { section: "Overview", items: [{ href: "/admin", label: "Dashboard", icon: LayoutDashboard, roles: BOTH }] },
  {
    section: "Catalogue",
    items: [
      { href: "/admin/products", label: "Products & variants", icon: Package, roles: BOTH },
      { href: "/admin/categories", label: "Categories", icon: FolderTree, roles: ADMIN },
      { href: "/admin/brands", label: "Brands", icon: Tags, roles: ADMIN },
      { href: "/admin/inventory", label: "Inventory", icon: Boxes, roles: BOTH },
    ],
  },
  {
    section: "Shop",
    items: [
      { href: "/admin/pos", label: "Counter billing", icon: Calculator, roles: BOTH },
      { href: "/admin/sales", label: "Sales & bills", icon: ReceiptText, roles: BOTH },
      { href: "/admin/daily-cash", label: "Daily cash & sales", icon: IndianRupee, roles: ADMIN },
      { href: "/admin/challans", label: "Delivery challans", icon: Truck, roles: BOTH },
      { href: "/admin/khata", label: "Customer accounts", icon: BookUser, roles: BOTH },
      { href: "/admin/purchases", label: "Purchases", icon: PackagePlus, roles: BOTH },
      { href: "/admin/suppliers", label: "Suppliers", icon: Factory, roles: BOTH },
      { href: "/admin/reports", label: "Sales reports", icon: ChartColumn, roles: ADMIN },
      { href: "/admin/shop-settings", label: "Shop & GST details", icon: FileBadge, roles: ADMIN },
    ],
  },
  {
    section: "Online sales",
    items: [
      { href: "/admin/orders", label: "Orders", icon: ShoppingBag, roles: ADMIN },
      { href: "/admin/payments", label: "Payments", icon: CreditCard, roles: ADMIN },
      { href: "/admin/shipments", label: "Shipments", icon: Truck, roles: BOTH },
    ],
  },
  {
    // Owner's gala/shop rentals (Rental Service). Rental income and tenant KYC are ADMIN-only.
    section: "Rentals",
    items: [
      { href: "/admin/rentals", label: "Rent dashboard", icon: Building2, roles: ADMIN },
      { href: "/admin/rentals/units", label: "Properties & units", icon: DoorOpen, roles: ADMIN },
      { href: "/admin/rentals/tenants", label: "Tenants", icon: ContactRound, roles: ADMIN },
      { href: "/admin/rentals/leases", label: "Leases", icon: FileSignature, roles: ADMIN },
      { href: "/admin/rentals/billing", label: "Rent invoices & payments", icon: ReceiptIndianRupee, roles: ADMIN },
      { href: "/admin/rentals/reports", label: "Rental reports", icon: ChartPie, roles: ADMIN },
    ],
  },
  {
    section: "People",
    items: [
      { href: "/admin/customers", label: "Customers", icon: Users, roles: ADMIN },
      { href: "/admin/notifications", label: "Notifications", icon: Bell, roles: ADMIN },
      { href: "/admin/settings", label: "Profile & settings", icon: Settings, roles: BOTH },
    ],
  },
];

function NavLinks({ pathname, role, onNavigate }: { pathname?: string; role?: UserRole; onNavigate?: () => void }) {
  // Only the most specific match is active, so /admin/rentals/leases doesn't also light up /admin/rentals.
  const activeHref = pathname
    ? ADMIN_NAV.flatMap((g) => g.items.map((i) => i.href))
        .filter((href) => (href === "/admin" ? pathname === href : pathname === href || pathname.startsWith(`${href}/`)))
        .sort((a, b) => b.length - a.length)[0]
    : undefined;
  return (
    <nav aria-label="Admin" className="space-y-6">
      {ADMIN_NAV.map((group) => {
        const items = group.items.filter((i) => role && i.roles.includes(role));
        if (items.length === 0) return null;
        return (
          <div key={group.section}>
            <p className="px-3 pb-2 text-[11px] font-bold tracking-[0.14em] text-white/40 uppercase">{group.section}</p>
            <ul className="space-y-0.5">
              {items.map(({ href, label, icon: Icon }) => {
                const active = href === activeHref;
                return (
                  <li key={href}>
                    <Link
                      href={href}
                      onClick={onNavigate}
                      aria-current={active ? "page" : undefined}
                      className={cn(
                        "flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition",
                        active ? "bg-white/10 text-white" : "text-white/70 hover:bg-white/5 hover:text-white",
                      )}
                    >
                      <Icon className={cn("size-4", active && "text-orange")} aria-hidden /> {label}
                    </Link>
                  </li>
                );
              })}
            </ul>
          </div>
        );
      })}
    </nav>
  );
}

function ActiveNav({ role, onNavigate }: { role?: UserRole; onNavigate?: () => void }) {
  return <NavLinks pathname={usePathname()} role={role} onNavigate={onNavigate} />;
}

function SidebarBody({ onNavigate }: { onNavigate?: () => void }) {
  const { user } = useSession();
  const logout = useLogout();
  return (
    <div className="flex h-full flex-col">
      <div className="border-b border-white/10 px-5 py-5">
        <Logo inverted href="/admin" />
        <p className="mt-3 text-xs font-semibold tracking-wider text-orange uppercase">{user?.role === "SELLER" ? "Seller console" : "Admin console"}</p>
      </div>
      <div className="flex-1 overflow-y-auto px-3 py-5">
        <Suspense fallback={<NavLinks role={user?.role} />}>
          <ActiveNav role={user?.role} onNavigate={onNavigate} />
        </Suspense>
      </div>
      <div className="space-y-1 border-t border-white/10 p-3">
        <Link href="/" className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-white/70 hover:bg-white/5 hover:text-white">
          <Store className="size-4" aria-hidden /> View storefront
        </Link>
        <button
          type="button"
          onClick={() => logout.mutate()}
          className="flex w-full items-center gap-3 rounded-lg px-3 py-2 text-sm text-white/70 hover:bg-white/5 hover:text-white"
        >
          <LogOut className="size-4" aria-hidden /> Sign out
        </button>
      </div>
    </div>
  );
}

export function AdminShell({ children }: { children: ReactNode }) {
  const [open, setOpen] = useState(false);
  const { user } = useSession();

  return (
    <div className="flex min-h-screen bg-surface">
      <aside className="sticky top-0 hidden h-screen w-64 shrink-0 bg-navy-deep text-white lg:block">
        <SidebarBody />
      </aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-16 items-center gap-3 border-b border-line bg-white px-4 sm:px-6">
          <Sheet open={open} onOpenChange={setOpen}>
            <SheetTrigger className="inline-flex size-10 items-center justify-center rounded-lg hover:bg-surface lg:hidden" aria-label="Open navigation">
              <Menu className="size-5" />
            </SheetTrigger>
            <SheetContent side="left" className="w-72 bg-navy-deep p-0 text-white">
              <SheetHeader className="sr-only">
                <SheetTitle>Navigation</SheetTitle>
              </SheetHeader>
              <SidebarBody onNavigate={() => setOpen(false)} />
            </SheetContent>
          </Sheet>
          <div className="ml-auto flex items-center gap-3">
            <div className="text-right leading-tight">
              <p className="text-sm font-semibold text-ink">
                {user?.firstName} {user?.lastName}
              </p>
              <p className="text-xs text-subtle">{user?.role}</p>
            </div>
            <span className="flex size-9 items-center justify-center rounded-full bg-navy text-sm font-bold text-white" aria-hidden>
              {user?.firstName?.[0]?.toUpperCase() ?? "A"}
            </span>
          </div>
        </header>
        <main id="main" className="flex-1 p-4 sm:p-6 lg:p-8">
          {children}
        </main>
      </div>
    </div>
  );
}

/**
 * Page-level role gate. Purely presentational — the backend still rejects
 * any call this role isn't allowed to make; this just avoids rendering a
 * page full of requests that would all come back 403.
 */
export function RequireRole({ roles, children }: { roles: UserRole[]; children: ReactNode }) {
  const { user, isLoading } = useSession();
  if (isLoading) return <Skeleton className="h-96 rounded-xl" />;
  if (!user || !roles.includes(user.role)) {
    return (
      <div className="flex flex-col items-center rounded-xl border border-line bg-white px-6 py-16 text-center">
        <ShieldAlert className="size-8 text-orange" aria-hidden />
        <h1 className="mt-4 text-lg font-bold text-navy">This area is for administrators</h1>
        <p className="mt-1 text-sm text-subtle">Your account doesn&apos;t have permission to manage this section.</p>
      </div>
    );
  }
  return <>{children}</>;
}

export function AdminPageHeader({
  title,
  description,
  crumbs = [],
  actions,
}: {
  title: string;
  description?: string;
  crumbs?: { href: string; label: string }[];
  actions?: ReactNode;
}) {
  return (
    <div className="mb-6 space-y-3">
      <nav aria-label="Breadcrumb" className="flex flex-wrap items-center gap-1.5 text-xs text-subtle">
        <Link href="/admin" className="hover:text-navy">
          Dashboard
        </Link>
        {crumbs.map((c) => (
          <span key={c.href} className="flex items-center gap-1.5">
            <span aria-hidden>/</span>
            <Link href={c.href} className="hover:text-navy">
              {c.label}
            </Link>
          </span>
        ))}
      </nav>
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-navy">{title}</h1>
          {description && <p className="mt-1 text-sm text-subtle">{description}</p>}
        </div>
        {actions && <div className="flex flex-wrap gap-2">{actions}</div>}
      </div>
    </div>
  );
}
