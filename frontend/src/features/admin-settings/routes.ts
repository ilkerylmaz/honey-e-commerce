import type { RouteObject } from 'react-router';

/**
 * The store's settings, under /admin (spec F5 §9), loaded on demand. src/app nests it in the admin
 * layout behind the `settings:write` permission.
 */
export const adminSettingsRoutes: RouteObject[] = [
  {
    path: 'ayarlar',
    lazy: async () => ({ Component: (await import('./pages/SettingsPage')).SettingsPage }),
  },
];
