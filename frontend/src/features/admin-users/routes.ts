import type { RouteObject } from 'react-router';

/**
 * The accounts under /admin (spec F5 §9), each page loaded on demand. src/app nests them in the
 * admin layout behind the `user:manage` permission.
 */
export const adminUserRoutes: RouteObject[] = [
  {
    path: 'uyeler',
    lazy: async () => ({ Component: (await import('./pages/UserListPage')).UserListPage }),
  },
  {
    path: 'uyeler/:id',
    lazy: async () => ({ Component: (await import('./pages/UserPage')).UserPage }),
  },
];
