import type { RouteObject } from 'react-router';

/**
 * `/admin` itself (spec F5 §9), loaded on demand. src/app nests it in the admin layout, which
 * already asks for `dashboard:read`.
 */
export const adminDashboardRoutes: RouteObject[] = [
  {
    index: true,
    lazy: async () => ({ Component: (await import('./pages/DashboardPage')).DashboardPage }),
  },
];
