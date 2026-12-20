"use client";

import { NamedEntityAdmin } from "@/components/admin/named-entity-admin";
import { adminApi, catalogApi } from "@/lib/api/endpoints";
import type { Brand } from "@/types/api";

export default function AdminBrandsPage() {
  return (
    <NamedEntityAdmin<Brand>
      noun="Brand"
      plural="Brands"
      queryKey="admin-brands"
      list={catalogApi.brands}
      imageOf={(b) => b.logoUrl}
      imageLabel="Logo URL"
      create={(v) => adminApi.createBrand({ name: v.name, description: v.description, logoUrl: v.image })}
      update={(id, v) => adminApi.updateBrand(id, { name: v.name, description: v.description, logoUrl: v.image })}
      deactivate={adminApi.deactivateBrand}
    />
  );
}
