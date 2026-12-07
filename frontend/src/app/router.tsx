import { createElement } from 'react';
import type { RouteObject } from 'react-router';
import { LoadingScreen } from './pages/LoadingScreen';
import type { PlaceholderTitleKey } from './pages/PlaceholderPage';
import { RouteErrorPage } from './pages/RouteErrorPage';

function placeholder(titleKey: PlaceholderTitleKey) {
  return async () => {
    const { PlaceholderPage } = await import('./pages/PlaceholderPage');
    return { Component: () => createElement(PlaceholderPage, { titleKey }) };
  };
}

// Auth and permission guards arrive with F1; until then every route is public.
export const routes: RouteObject[] = [
  {
    path: '/',
    ErrorBoundary: RouteErrorPage,
    HydrateFallback: LoadingScreen,
    children: [
      {
        lazy: async () => ({ Component: (await import('./layouts/StoreLayout')).StoreLayout }),
        children: [
          { index: true, lazy: placeholder('pages.home.title') },
          {
            path: 'durum',
            lazy: async () => ({
              Component: (await import('@/features/health/HealthPage')).HealthPage,
            }),
          },
          {
            path: 'hesabim',
            lazy: async () => ({
              Component: (await import('./layouts/AccountLayout')).AccountLayout,
            }),
            children: [{ index: true, lazy: placeholder('pages.account.title') }],
          },
          {
            path: '*',
            lazy: async () => ({
              Component: (await import('./pages/NotFoundPage')).NotFoundPage,
            }),
          },
        ],
      },
      {
        lazy: async () => ({ Component: (await import('./layouts/AuthLayout')).AuthLayout }),
        children: [{ path: 'giris', lazy: placeholder('pages.login.title') }],
      },
      {
        path: 'admin',
        lazy: async () => ({ Component: (await import('./layouts/AdminLayout')).AdminLayout }),
        children: [{ index: true, lazy: placeholder('pages.admin.title') }],
      },
    ],
  },
];
