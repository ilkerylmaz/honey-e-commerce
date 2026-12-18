import type { RouteObject } from 'react-router';

/**
 * The orders under /admin (spec F5 §9), each page loaded on demand. src/app nests them in the
 * admin layout behind the `order:manage` permission.
 */
export const adminOrderRoutes: RouteObject[] = [
  {
    path: 'siparisler',
    lazy: async () => ({ Component: (await import('./pages/OrderListPage')).OrderListPage }),
  },
  {
    path: 'siparisler/:no',
    lazy: async () => ({ Component: (await import('./pages/OrderPage')).OrderPage }),
  },
];
