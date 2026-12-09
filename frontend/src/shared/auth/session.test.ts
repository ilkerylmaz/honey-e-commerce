import { http, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { API, problem } from '@/test/auth';
import { fakeJwt } from '@/test/jwt';
import { server } from '@/test/server';
import type { AuthMessage } from './auth-channel';
import { useAuthStore } from './auth-store';
import {
  bootstrapSession,
  refreshSession,
  signIn,
  signOut,
  syncSessionAcrossTabs,
  watchSessionOwner,
} from './session';

/** Another tab, as far as BroadcastChannel is concerned. */
function otherTab() {
  const channel = new BroadcastChannel('kovan-auth');
  const received: AuthMessage[] = [];
  channel.onmessage = (event: MessageEvent<AuthMessage>) => received.push(event.data);
  return { channel, received };
}

const settle = (ms = 20) => new Promise((resolve) => setTimeout(resolve, ms));
const skipRestoreFlag = () => sessionStorage.getItem('kovan-skip-restore');
const withoutAnnouncements = (messages: AuthMessage[]) =>
  messages.filter((message) => message.type !== 'refreshing');

function countRefreshes(response: () => Response) {
  const calls = { count: 0 };
  server.use(
    http.post(`${API}/auth/refresh`, () => {
      calls.count += 1;
      return response();
    }),
  );
  return calls;
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('session start-up', () => {
  it('restores the session and tells the other tabs', async () => {
    const tab = otherTab();
    server.use(http.post(`${API}/auth/refresh`, () => HttpResponse.json({ accessToken: 'abc' })));

    await bootstrapSession();
    await settle();

    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'abc', status: 'authenticated' });
    expect(withoutAnnouncements(tab.received)).toEqual([{ type: 'token', accessToken: 'abc' }]);
    tab.channel.close();
  });

  it('becomes a guest when there is no session', async () => {
    server.use(http.post(`${API}/auth/refresh`, () => problem(401, 'AUTH_REFRESH_INVALID')));

    await bootstrapSession();

    expect(useAuthStore.getState().status).toBe('anonymous');
  });

  it('becomes a guest without signing the other tabs out when rate limited', async () => {
    const tab = otherTab();
    server.use(http.post(`${API}/auth/refresh`, () => problem(429, 'RATE_LIMITED')));

    await bootstrapSession();
    await settle();

    expect(useAuthStore.getState().status).toBe('anonymous');
    expect(withoutAnnouncements(tab.received)).toEqual([]);
    tab.channel.close();
  });

  it('does not restore in a tab whose sign-out did not reach the server', async () => {
    sessionStorage.setItem('kovan-skip-restore', '1');
    const calls = countRefreshes(() => HttpResponse.json({ accessToken: 'abc' }));

    await bootstrapSession();

    expect(useAuthStore.getState().status).toBe('anonymous');
    expect(calls.count).toBe(0);
  });
});

describe('refresh across tabs', () => {
  it('refreshes under the kovan-refresh Web Lock', async () => {
    const request = vi.fn((_name: string, task: () => Promise<unknown>) => task());
    vi.stubGlobal('navigator', { ...navigator, locks: { request } });
    server.use(http.post(`${API}/auth/refresh`, () => HttpResponse.json({ accessToken: 'abc' })));

    await refreshSession(null);

    expect(request).toHaveBeenCalledWith('kovan-refresh', expect.any(Function));
  });

  it('skips the refresh when another tab refreshed while this one waited for the lock', async () => {
    const calls = countRefreshes(() => HttpResponse.json({ accessToken: 'mine' }));
    useAuthStore.getState().setToken('stale');
    // The other tab held the lock, refreshed and sent its token before this tab got the lock.
    const request = (_name: string, task: () => Promise<unknown>) => {
      useAuthStore.getState().setToken('from-other-tab');
      return task();
    };
    vi.stubGlobal('navigator', { ...navigator, locks: { request } });

    await expect(refreshSession('stale')).resolves.toBe('from-other-tab');
    expect(calls.count).toBe(0);
  });

  describe('without Web Locks', () => {
    it('announces its refresh to the other tabs before running it', async () => {
      expect(navigator.locks).toBeUndefined();
      const tab = otherTab();
      server.use(
        http.post(`${API}/auth/refresh`, async () => {
          await settle();
          return HttpResponse.json({ accessToken: 'abc' });
        }),
      );

      await refreshSession(null);
      await settle();

      expect(tab.received[0]).toMatchObject({ type: 'refreshing' });
      expect(tab.received[1]).toEqual({ type: 'token', accessToken: 'abc' });
      tab.channel.close();
    });

    it('waits for the token of a tab that announced a refresh instead of refreshing too', async () => {
      const stop = syncSessionAcrossTabs();
      const tab = otherTab();
      const calls = countRefreshes(() => HttpResponse.json({ accessToken: 'mine' }));
      useAuthStore.getState().setToken('stale');

      tab.channel.postMessage({ type: 'refreshing', id: 'other' });
      await settle();
      const result = refreshSession('stale');
      setTimeout(() => tab.channel.postMessage({ type: 'token', accessToken: 'theirs' }), 300);

      await expect(result).resolves.toBe('theirs');
      expect(calls.count).toBe(0);
      stop();
      tab.channel.close();
    });
  });
});

describe('refresh pause after a failure', () => {
  it('leaves /refresh alone for Retry-After seconds after a 429', async () => {
    useAuthStore.getState().setToken('expired');
    const calls = countRefreshes(() =>
      problem(429, 'RATE_LIMITED', { headers: { 'Retry-After': '60' } }),
    );
    const start = Date.now();

    await expect(refreshSession('expired')).resolves.toBeNull();
    await expect(refreshSession('expired')).resolves.toBeNull();
    expect(calls.count).toBe(1);
    expect(useAuthStore.getState().status).toBe('authenticated');

    vi.spyOn(Date, 'now').mockReturnValue(start + 61_000);
    await refreshSession('expired');
    expect(calls.count).toBe(2);
  });

  it('pauses for 30 seconds after a server error', async () => {
    useAuthStore.getState().setToken('expired');
    const calls = countRefreshes(() => problem(503, 'INTERNAL_ERROR'));
    const start = Date.now();

    await refreshSession('expired');
    vi.spyOn(Date, 'now').mockReturnValue(start + 29_000);
    await refreshSession('expired');
    expect(calls.count).toBe(1);

    vi.mocked(Date.now).mockReturnValue(start + 31_000);
    await refreshSession('expired');
    expect(calls.count).toBe(2);
  });
});

describe('signOut', () => {
  it('signs out here and in the other tabs', async () => {
    const tab = otherTab();
    useAuthStore.getState().setToken('abc');
    server.use(http.post(`${API}/auth/logout`, () => new HttpResponse(null, { status: 204 })));

    await signOut();
    await settle();

    expect(useAuthStore.getState()).toMatchObject({
      accessToken: null,
      status: 'anonymous',
      signOutFailed: false,
    });
    expect(tab.received).toEqual([{ type: 'logout' }]);
    expect(skipRestoreFlag()).toBeNull();
    tab.channel.close();
  });

  it('counts a 401 as signed out: there was no server session left', async () => {
    useAuthStore.getState().setToken('abc');
    server.use(http.post(`${API}/auth/logout`, () => problem(401, 'AUTH_REFRESH_INVALID')));

    await expect(signOut()).resolves.toBeUndefined();
    expect(useAuthStore.getState().signOutFailed).toBe(false);
  });

  it.each([
    ['a network error', () => HttpResponse.error()],
    ['a server error', () => problem(500, 'INTERNAL_ERROR')],
    ['rate limiting', () => problem(429, 'RATE_LIMITED')],
  ])('ends the local session but reports %s, and stops restoring', async (_case, response) => {
    const tab = otherTab();
    useAuthStore.getState().setToken('abc');
    server.use(http.post(`${API}/auth/logout`, response));

    await expect(signOut()).rejects.toBeDefined();
    await settle();

    expect(useAuthStore.getState()).toMatchObject({
      accessToken: null,
      status: 'anonymous',
      signOutFailed: true,
    });
    expect(skipRestoreFlag()).toBe('1');
    expect(tab.received).toEqual([{ type: 'logout', skipRestore: true }]);
    tab.channel.close();
  });

  it('allows restoring again after the next login', async () => {
    sessionStorage.setItem('kovan-skip-restore', '1');

    signIn('new-token');

    expect(skipRestoreFlag()).toBeNull();
    expect(useAuthStore.getState()).toMatchObject({
      accessToken: 'new-token',
      signOutFailed: false,
    });
  });
});

describe('syncSessionAcrossTabs', () => {
  it('follows the tokens and sign-outs of the other tabs', async () => {
    const stop = syncSessionAcrossTabs();
    const tab = otherTab();

    tab.channel.postMessage({ type: 'token', accessToken: 'shared' });
    await settle();
    expect(useAuthStore.getState()).toMatchObject({
      accessToken: 'shared',
      status: 'authenticated',
    });

    tab.channel.postMessage({ type: 'logout', skipRestore: true });
    await settle();
    expect(useAuthStore.getState()).toMatchObject({ accessToken: null, status: 'anonymous' });
    expect(skipRestoreFlag()).toBe('1');

    tab.channel.postMessage({ type: 'token', accessToken: 42 });
    await settle();
    expect(useAuthStore.getState().accessToken).toBeNull();

    tab.channel.postMessage({ type: 'token', accessToken: 'again' });
    await settle();
    expect(skipRestoreFlag()).toBeNull();

    stop();
    tab.channel.close();
  });
});

describe('watchSessionOwner', () => {
  it('fires when the user signs out or another user takes over, not on a refresh', () => {
    const onChange = vi.fn();
    const stop = watchSessionOwner(onChange);
    const store = useAuthStore.getState();

    store.setToken(fakeJwt('user-a', { iat: 1 }));
    expect(onChange).not.toHaveBeenCalled();

    store.setToken(fakeJwt('user-a', { iat: 2 }));
    expect(onChange).not.toHaveBeenCalled();

    store.setToken(fakeJwt('user-b'));
    expect(onChange).toHaveBeenCalledTimes(1);

    store.clear();
    expect(onChange).toHaveBeenCalledTimes(2);
    stop();
  });
});
