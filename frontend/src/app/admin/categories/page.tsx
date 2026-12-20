"use client";

import { NamedEntityAdmin } from "@/components/admin/named-entity-admin";
import { adminApi, catalogApi } from "@/lib/api/endpoints";
import type { Category } from "@/types/api";

export default function AdminCategoriesPage() {
  return (
    <NamedEntityAdmin<Category>
      noun="Category"
      plural="Categories"
      queryKey="admin-categories"
      list={catalogApi.categories}
      imageOf={(c) => c.imageUrl}
      imageLabel="Image URL"
      create={(v) => adminApi.createCategory({ name: v.name, description: v.description, imageUrl: v.image })}
      update={(id, v) => adminApi.updateCategory(id, { name: v.name, description: v.description, imageUrl: v.image })}
      deactivate={adminApi.deactivateCategory}
    />
  );
}
