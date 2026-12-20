"use client";

import { KeyRound, User } from "lucide-react";
import Link from "next/link";
import { AdminPageHeader } from "@/components/admin/admin-shell";
import { useSession } from "@/hooks/use-session";

export default function AdminSettingsPage() {
  const { user } = useSession();
  return (
    <>
      <AdminPageHeader title="Profile & settings" crumbs={[{ href: "/admin/settings", label: "Settings" }]} />
      <div className="grid max-w-3xl gap-4 sm:grid-cols-2">
        <div className="rounded-xl border border-line bg-white p-5 sm:col-span-2">
          <p className="text-xs font-bold tracking-wider text-subtle uppercase">Signed in as</p>
          <p className="mt-2 text-lg font-bold text-ink">
            {user?.firstName} {user?.lastName}
          </p>
          <p className="text-sm text-subtle">
            {user?.email} · {user?.role}
          </p>
        </div>
        <Link href="/account" className="flex items-start gap-3 rounded-xl border border-line bg-white p-5 transition hover:border-navy/30">
          <User className="mt-0.5 size-5 text-navy" aria-hidden />
          <span>
            <span className="block font-semibold text-ink">Edit profile</span>
            <span className="text-sm text-subtle">Name and mobile number</span>
          </span>
        </Link>
        <Link href="/account/security" className="flex items-start gap-3 rounded-xl border border-line bg-white p-5 transition hover:border-navy/30">
          <KeyRound className="mt-0.5 size-5 text-navy" aria-hidden />
          <span>
            <span className="block font-semibold text-ink">Change password</span>
            <span className="text-sm text-subtle">Update your sign-in password</span>
          </span>
        </Link>
      </div>
    </>
  );
}
