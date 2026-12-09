import { http, HttpResponse } from 'msw';
import type { ProfileResponse } from '@/shared/api/generated/model';

export const API = 'http://localhost:8080/api/v1';

export function problem(status: number, code: string, init?: { headers?: Record<string, string> }) {
  return HttpResponse.json(
    { status, code },
    { status, headers: { 'Content-Type': 'application/problem+json', ...init?.headers } },
  );
}

export function profile(overrides: Partial<ProfileResponse> = {}): ProfileResponse {
  return {
    id: '00000000-0000-0000-0000-000000000001',
    email: 'deniz@example.com',
    firstName: 'Deniz',
    lastName: 'Kaya',
    emailVerified: true,
    commercialMessageConsent: false,
    roles: ['CUSTOMER'],
    permissions: [],
    createdAt: '2026-12-01T10:00:00Z',
    ...overrides,
  };
}

/** Start-up refresh fails: a guest. */
export const guestHandlers = () => [
  http.post(`${API}/auth/refresh`, () => problem(401, 'AUTH_REFRESH_INVALID')),
];

/** Start-up refresh succeeds, and /me answers with the given profile. */
export const signedInHandlers = (overrides: Partial<ProfileResponse> = {}) => [
  http.post(`${API}/auth/refresh`, () =>
    HttpResponse.json({ accessToken: 'restored-token', expiresIn: 900 }),
  ),
  http.get(`${API}/me`, () => HttpResponse.json(profile(overrides))),
];
