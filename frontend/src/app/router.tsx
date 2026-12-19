import { type ComponentType, createElement } from 'react';
import type { RouteObject } from 'react-router';
import { accountRoutes } from '@/features/account/routes';
import { adminAuditRoutes } from '@/features/admin-audit/routes';
import { adminCatalogRoutes } from '@/features/admin-catalog/routes';
import { adminDashboardRoutes } from '@/features/admin-dashboard/routes';
import { adminOrderRoutes } from '@/features/admin-orders/routes';
import { adminSettingsRoutes } from '@/features/admin-settings/routes';
import { adminUserRoutes } from '@/features/admin-users/routes';
import { cartRoutes } from '@/features/cart/routes';
import { catalogRoutes } from '@/features/catalog/routes';
import { checkoutRoutes, legalRoutes } from '@/features/checkout/routes';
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
          ...cartRoutes,
          { path: 'kvkk', lazy: placeholder('pages.privacyNotice.title') },
          ...legalRoutes,
          {
            path: 'durum',
            lazy: async () => ({
              Component: (await import('@/features/health/HealthPage')).HealthPage,
            }),
          },
          {
            Component: RequireAuth,
            children: [
              ...checkoutRoutes,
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
                  ...adminDashboardRoutes,
                  {
                    element: createElement(RequirePermission, {
                      permission: 'order:manage',
                    }),
                    children: adminOrderRoutes,
                  },
                  {
                    element: createElement(RequirePermission, {
                      permission: 'user:manage',
                    }),
                    children: adminUserRoutes,
                  },
                  {
                    element: createElement(RequirePermission, {
                      permission: 'audit:read',
                    }),
                    children: adminAuditRoutes,
                  },
                  {
                    element: createElement(RequirePermission, {
                      permission: 'settings:write',
                    }),
                    children: adminSettingsRoutes,
                  },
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
