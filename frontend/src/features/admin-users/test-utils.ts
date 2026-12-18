import { http, HttpResponse } from 'msw';
import type { AdminUserResponse, AdminUserSummaryResponse } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API, signedInHandlers } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { adminUserRoutes } from './routes';

export const USERS_API = `${API}/admin/users`;
export const USER_ID = '11111111-2222-3333-4444-555555555555';
export const PAGE = `/admin/uyeler/${USER_ID}`;

/** The account pages for a signed-in admin, without the app's layout and guards. */
export function renderAdminUsers(
  path: string,
  { id = '99999999-0000-0000-0000-000000000000', permissions = ['order:manage'] } = {},
) {
  server.use(
    ...signedInHandlers({
      id,
      roles: ['ADMIN'],
      permissions: ['dashboard:read', 'user:manage', ...permissions],
    }),
  );
  useAuthStore.setState({ accessToken: 'access-token', status: 'authenticated' });
  return renderRoutes([{ path: '/admin', children: adminUserRoutes }], path);
}

export function summary(
  overrides: Partial<AdminUserSummaryResponse> = {},
): AdminUserSummaryResponse {
  return {
    id: USER_ID,
    firstName: 'Deniz',
    lastName: 'Kaya',
    email: 'deniz@example.com',
    status: 'ACTIVE',
    roles: ['CUSTOMER'],
    createdAt: '2026-12-01T10:00:00Z',
    ...overrides,
  };
}

export function account(overrides: Partial<AdminUserResponse> = {}): AdminUserResponse {
  return {
    ...summary(),
    phone: '+905321234567',
    emailVerifiedAt: '2026-12-01T10:05:00Z',
    commercialMessageConsent: true,
    ...overrides,
  };
}

/** The read of one account answers with `state.user`, which a test changes from its write handlers. */
export function userApi(initial: AdminUserResponse) {
  const state = { user: initial };
  server.use(http.get(`${USERS_API}/${USER_ID}`, () => HttpResponse.json(state.user)));
  return state;
}
