import type { RouteObject } from 'react-router';

/** The storefront's catalog pages (spec F2 §9), each loaded on demand. src/app nests them in the store layout. */
export const catalogRoutes: RouteObject[] = [
  {
    index: true,
    lazy: async () => ({ Component: (await import('./pages/HomePage')).HomePage }),
  },
  {
    path: 'kategori/:slug',
    lazy: async () => ({ Component: (await import('./pages/CategoryPage')).CategoryPage }),
  },
  {
    path: 'urun/:slug',
    lazy: async () => ({ Component: (await import('./pages/ProductPage')).ProductPage }),
  },
  {
    path: 'arama',
    lazy: async () => ({ Component: (await import('./pages/SearchPage')).SearchPage }),
  },
];
