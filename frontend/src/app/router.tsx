import { type ComponentType, createElement } from 'react';
import type { RouteObject } from 'react-router';
import { accountRoutes } from '@/features/account/routes';
import { adminCatalogRoutes } from '@/features/admin-catalog/routes';
import { catalogRoutes } from '@/features/catalog/routes';
import { GuestOnly, RequireAuth, RequirePermission } from '@/features/auth/guards';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { AppRoot } from './AppRoot';
import type { PlaceholderTitleKey } from './pages/PlaceholderPage';
import { RouteErrorPage } from './pages/RouteErrorPage';

function placeholder(titleKey: PlaceholderTitleKey) {
  return async () => {
    const { PlaceholderPage } = await import('./pages/PlaceholderPage');
    return { Component: () => createElement(PlaceholderPage, { titleKey }) };
  };
}

const authPage =
  <K extends string>(load: () => Promise<Record<K, ComponentType>>, name: K) =>
  async () => ({ Component: (await load())[name] });

export const routes: RouteObject[] = [
  {
    path: '/',
    Component: AppRoot,
    ErrorBoundary: RouteErrorPage,
    HydrateFallback: LoadingScreen,
    children: [
      {
        lazy: async () => ({ Component: (await import('./layouts/StoreLayout')).StoreLayout }),
        children: [
          ...catalogRoutes,
          { path: 'ballar', lazy: placeholder('pages.honeys.title') },
          { path: 'ari-urunleri', lazy: placeholder('pages.beeProducts.title') },
          { path: 'sepet', lazy: placeholder('pages.cart.title') },
          { path: 'kvkk', lazy: placeholder('pages.privacyNotice.title') },
          { path: 'mesafeli-satis', lazy: placeholder('pages.distanceSales.title') },
          {
            path: 'durum',
            lazy: async () => ({
              Component: (await import('@/features/health/HealthPage')).HealthPage,
            }),
          },
          {
            Component: RequireAuth,
            children: [
              {
                path: 'hesabim',
                lazy: async () => ({
                  Component: (await import('./layouts/AccountLayout')).AccountLayout,
                }),
                children: accountRoutes,
              },
            ],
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
        children: [
          {
            Component: GuestOnly,
            children: [
              {
                path: 'giris',
                lazy: authPage(() => import('@/features/auth/pages/LoginPage'), 'LoginPage'),
              },
              {
                path: 'kayit',
                lazy: authPage(() => import('@/features/auth/pages/RegisterPage'), 'RegisterPage'),
              },
            ],
          },
          {
            path: 'eposta-dogrula',
            lazy: authPage(
              () => import('@/features/auth/pages/VerifyEmailPage'),
              'VerifyEmailPage',
            ),
          },
          {
            path: 'sifremi-unuttum',
            lazy: authPage(
              () => import('@/features/auth/pages/ForgotPasswordPage'),
              'ForgotPasswordPage',
            ),
          },
          {
            path: 'sifre-sifirla',
            lazy: authPage(
              () => import('@/features/auth/pages/ResetPasswordPage'),
              'ResetPasswordPage',
            ),
          },
        ],
      },
      {
        path: 'admin',
        Component: RequireAuth,
        children: [
          {
            element: createElement(RequirePermission, { permission: 'dashboard:read' }),
            children: [
              {
                lazy: async () => ({
                  Component: (await import('./layouts/AdminLayout')).AdminLayout,
                }),
                children: [
                  { index: true, lazy: placeholder('pages.admin.title') },
                  {
                    element: createElement(RequirePermission, {
                      permission: 'catalog:write',
                    }),
                    children: adminCatalogRoutes,
                  },
                ],
              },
            ],
          },
        ],
      },
    ],
  },
];
