import type { RouteObject } from 'react-router';

/** The cart page, loaded on demand. src/app nests it in the store layout. */
export const cartRoutes: RouteObject[] = [
  {
    path: 'sepet',
    lazy: async () => ({ Component: (await import('./pages/CartPage')).CartPage }),
  },
];
