import type { RouteObject } from 'react-router';

/**
 * The log of what admins changed, under /admin (spec F5 §9), loaded on demand. src/app nests it in
 * the admin layout behind the `audit:read` permission.
 */
export const adminAuditRoutes: RouteObject[] = [
  {
    path: 'islem-kayitlari',
    lazy: async () => ({ Component: (await import('./pages/AuditLogPage')).AuditLogPage }),
  },
];
