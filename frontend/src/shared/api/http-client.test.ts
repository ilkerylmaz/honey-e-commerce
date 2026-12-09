import { delay, http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '@/shared/auth/auth-store';
import { server } from '@/test/server';
import { ApiError } from './api-error';
import { errorMessageKey } from './error-message-key';
import { httpClient } from './http-client';

const URL = 'http://localhost:8080/api/v1/things';

describe('httpClient', () => {
  it('resolves with the response body', async () => {
    server.use(http.get(URL, () => HttpResponse.json({ name: 'bal' })));

    await expect(httpClient('/api/v1/things')).resolves.toEqual({ name: 'bal' });
  });

  it('resolves with undefined for an empty response', async () => {
    server.use(http.delete(URL, () => new HttpResponse(null, { status: 204 })));

    await expect(httpClient('/api/v1/things', { method: 'DELETE' })).resolves.toBeUndefined();
  });

  it('rejects with the ProblemDetail code, which selects the message', async () => {
    server.use(
      http.get(URL, () =>
        HttpResponse.json(
          { status: 409, code: 'CART_ITEM_OUT_OF_STOCK' },
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );

    const error = await httpClient('/api/v1/things').catch((reason: unknown) => reason);

    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status: 409, code: 'CART_ITEM_OUT_OF_STOCK' });
    expect(errorMessageKey(error)).toBe('errors.CART_ITEM_OUT_OF_STOCK');
  });

  it('falls back to the generic message for a body without a known code', async () => {
    server.use(http.get(URL, () => new HttpResponse('Bad Gateway', { status: 502 })));

    const error = await httpClient('/api/v1/things').catch((reason: unknown) => reason);

    expect(error).toMatchObject({ status: 502, code: undefined });
    expect(errorMessageKey(error)).toBe('errors.UNKNOWN');
  });
});

const ME_URL = 'http://localhost:8080/api/v1/me';
const REFRESH_URL = 'http://localhost:8080/api/v1/auth/refresh';

function unauthenticated() {
  return HttpResponse.json(
    { status: 401, code: 'AUTH_UNAUTHENTICATED' },
    { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
  );
}

/** /me accepts only `fresh-token`; refresh hands it out. Counts refresh calls. */
function expiredTokenScenario(
  refreshResponse: () => Response = () =>
    HttpResponse.json({ accessToken: 'fresh-token', expiresIn: 900 }),
) {
  const calls = { refresh: 0, authorizations: [] as (string | null)[] };
  server.use(
    http.get(ME_URL, ({ request }) => {
      const authorization = request.headers.get('Authorization');
      calls.authorizations.push(authorization);
      return authorization === 'Bearer fresh-token'
        ? HttpResponse.json({ email: 'deniz@example.com' })
        : unauthenticated();
    }),
    http.post(REFRESH_URL, async () => {
      calls.refresh += 1;
      await delay(20);
      return refreshResponse();
    }),
  );
  return calls;
}

describe('httpClient and the session', () => {
  beforeEach(() => {
    useAuthStore.getState().setToken('expired-token');
  });

  it('sends the access token as a Bearer header, and no auth headers elsewhere', async () => {
    let seen: Request | undefined;
    server.use(
      http.get(URL, ({ request }) => {
        seen = request;
        return HttpResponse.json({});
      }),
    );

    await httpClient('/api/v1/things');

    expect(seen?.headers.get('Authorization')).toBe('Bearer expired-token');
    expect(seen?.headers.get('X-Requested-With')).toBeNull();
  });

  it('sends the CSRF header and the cookie on /api/v1/auth/** requests', async () => {
    // MSW's copy of the request does not keep `credentials`, so look at what fetch was given.
    const fetchSpy = vi.spyOn(globalThis, 'fetch');
    server.use(
      http.post(
        'http://localhost:8080/api/v1/auth/logout',
        () => new HttpResponse(null, { status: 204 }),
      ),
    );

    await httpClient('/api/v1/auth/logout', { method: 'POST' });

    const init = fetchSpy.mock.calls[0]?.[1];
    expect(new Headers(init?.headers).get('X-Requested-With')).toBe('XMLHttpRequest');
    expect(init?.credentials).toBe('include');
    fetchSpy.mockRestore();
  });

  it('refreshes an expired token once and repeats the request', async () => {
    const calls = expiredTokenScenario();

    await expect(httpClient('/api/v1/me')).resolves.toEqual({ email: 'deniz@example.com' });

    expect(calls.refresh).toBe(1);
    expect(calls.authorizations).toEqual(['Bearer expired-token', 'Bearer fresh-token']);
    expect(useAuthStore.getState()).toMatchObject({
      accessToken: 'fresh-token',
      status: 'authenticated',
    });
  });

  it('shares one refresh between concurrent requests', async () => {
    const calls = expiredTokenScenario();

    const results = await Promise.all([
      httpClient('/api/v1/me'),
      httpClient('/api/v1/me'),
      httpClient('/api/v1/me'),
    ]);

    expect(results).toHaveLength(3);
    expect(calls.refresh).toBe(1);
  });

  it('signs out when the refresh token is rejected', async () => {
    expiredTokenScenario(() =>
      HttpResponse.json(
        { status: 401, code: 'AUTH_REFRESH_INVALID' },
        { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
      ),
    );

    const error = await httpClient('/api/v1/me').catch((reason: unknown) => reason);

    expect(error).toMatchObject({ status: 401, code: 'AUTH_UNAUTHENTICATED' });
    expect(useAuthStore.getState()).toMatchObject({ accessToken: null, status: 'anonymous' });
  });

  it('stays signed in when the refresh is rate limited', async () => {
    expiredTokenScenario(() =>
      HttpResponse.json(
        { status: 429, code: 'RATE_LIMITED' },
        { status: 429, headers: { 'Retry-After': '30' } },
      ),
    );

    await expect(httpClient('/api/v1/me')).rejects.toMatchObject({ status: 401 });

    expect(useAuthStore.getState().status).toBe('authenticated');
  });

  it('fails fast without asking /refresh again while it is rate limited', async () => {
    const calls = expiredTokenScenario(() =>
      HttpResponse.json(
        { status: 429, code: 'RATE_LIMITED' },
        { status: 429, headers: { 'Retry-After': '30' } },
      ),
    );

    await expect(httpClient('/api/v1/me')).rejects.toMatchObject({ status: 401 });
    await expect(httpClient('/api/v1/me')).rejects.toMatchObject({
      status: 401,
      code: 'AUTH_UNAUTHENTICATED',
    });

    expect(calls.refresh).toBe(1);
  });

  it('does not refresh after a login failure', async () => {
    let refreshed = false;
    server.use(
      http.post('http://localhost:8080/api/v1/auth/login', () =>
        HttpResponse.json(
          { status: 401, code: 'AUTH_INVALID_CREDENTIALS' },
          { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
      http.post(REFRESH_URL, () => {
        refreshed = true;
        return HttpResponse.json({ accessToken: 'x' });
      }),
    );

    await expect(
      httpClient('/api/v1/auth/login', { method: 'POST', body: '{}' }),
    ).rejects.toMatchObject({ code: 'AUTH_INVALID_CREDENTIALS' });
    expect(refreshed).toBe(false);
  });

  it('reads Retry-After from a 429 answer', async () => {
    server.use(
      http.post('http://localhost:8080/api/v1/auth/login', () =>
        HttpResponse.json(
          { status: 429, code: 'AUTH_TOO_MANY_ATTEMPTS' },
          { status: 429, headers: { 'Retry-After': '840' } },
        ),
      ),
    );

    await expect(
      httpClient('/api/v1/auth/login', { method: 'POST', body: '{}' }),
    ).rejects.toMatchObject({ retryAfterSeconds: 840 });
  });
});
