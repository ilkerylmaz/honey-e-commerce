import { useListCategories } from '@/shared/api/generated/endpoints/catalog/catalog';

export type CategoryLink = { to: string; label: string };

/** Store menu entries for the active categories, in their admin-set order. */
export function useCategoryLinks(): CategoryLink[] {
  const { data } = useListCategories({ query: { staleTime: 5 * 60_000 } });
  return (data ?? []).map((category) => ({
    to: categoryPath(category.slug),
    label: category.name,
  }));
}

export function categoryPath(slug: string): string {
  return `/kategori/${encodeURIComponent(slug)}`;
}
