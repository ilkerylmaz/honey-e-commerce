import type { RouteObject } from 'react-router';

/**
 * Catalog management under /admin (spec F2 §9), each page loaded on demand. src/app nests them in
 * the admin layout behind the `catalog:write` permission.
 */
export const adminCatalogRoutes: RouteObject[] = [
  {
    path: 'urunler',
    lazy: async () => ({ Component: (await import('./pages/ProductListPage')).ProductListPage }),
  },
  {
    path: 'urunler/yeni',
    lazy: async () => ({ Component: (await import('./pages/ProductFormPage')).ProductFormPage }),
  },
  {
    path: 'urunler/:productId',
    lazy: async () => ({ Component: (await import('./pages/ProductFormPage')).ProductFormPage }),
  },
  {
    path: 'kategoriler',
    lazy: async () => ({ Component: (await import('./pages/CategoriesPage')).CategoriesPage }),
  },
];
