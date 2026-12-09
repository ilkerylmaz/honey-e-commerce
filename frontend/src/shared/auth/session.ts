import { ApiError } from '@/shared/api/api-error';
import { logout, refresh } from '@/shared/api/generated/endpoints/auth/auth';
import { postAuthMessage, subscribeAuthMessages } from './auth-channel';
import { useAuthStore } from './auth-store';
import { sessionOwner } from './jwt';

/** Web Locks name shared by every tab, so only one refresh token is in use at a time (spec F1 §5). */
const REFRESH_LOCK = 'kovan-refresh';

/**
 * Set in a tab whose sign-out did not reach the server: its refresh cookie may still be valid, so
 * start-up must not restore the session from it. A boolean only, never a token.
 */
const SKIP_RESTORE_KEY = 'kovan-skip-restore';

/** How long to leave /refresh alone after a 5xx or network failure without Retry-After. */
const DEFAULT_REFRESH_PAUSE_SECONDS = 30;

/** Without Web Locks: how long to wait for the token of a tab that announced a refresh. */
const PEER_REFRESH_TIMEOUT_MS = 3000;
const JITTER_MIN_MS = 50;
const JITTER_MAX_MS = 250;

let refreshing: Promise<string | null> | null = null;
/** No refresh before this time (epoch ms): set after a 429, 5xx or network failure. */
let refreshPausedUntil = 0;
/** When another tab last announced a refresh (epoch ms), for the no-Web-Locks fallback. */
let peerRefreshAnnouncedAt = 0;

function sessionStore(): Storage | null {
  try {
    return typeof sessionStorage === 'undefined' ? null : sessionStorage;
  } catch {
    return null;
  }
}

function setSkipRestore(skip: boolean): void {
  const store = sessionStore();
  if (skip) {
    store?.setItem(SKIP_RESTORE_KEY, '1');
  } else {
    store?.removeItem(SKIP_RESTORE_KEY);
  }
}

const shouldSkipRestore = () => sessionStore()?.getItem(SKIP_RESTORE_KEY) === '1';

/** Stores a token this tab obtained (login or refresh) and hands it to the other tabs. */
export function acceptToken(accessToken: string): void {
  useAuthStore.getState().setToken(accessToken);
  postAuthMessage({ type: 'token', accessToken });
}

/** After a successful login: the new cookie is good, so start-up may restore from it again. */
export function signIn(accessToken: string): void {
  setSkipRestore(false);
  refreshPausedUntil = 0;
  acceptToken(accessToken);
}

/** Forgets the session in this tab and every other tab. */
function endSession(skipRestore = false): void {
  useAuthStore.getState().clear();
  postAuthMessage(skipRestore ? { type: 'logout', skipRestore } : { type: 'logout' });
}

const sleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms));

/**
 * Resolves with the next token that differs from `staleToken`, null when the session ends, or
 * undefined when nothing happens within the timeout.
 */
function waitForPeerToken(staleToken: string | null): Promise<string | null | undefined> {
  return new Promise((resolve) => {
    const finish = (value: string | null | undefined) => {
      clearTimeout(timer);
      unsubscribe();
      resolve(value);
    };
    const timer = setTimeout(() => finish(undefined), PEER_REFRESH_TIMEOUT_MS);
    const unsubscribe = useAuthStore.subscribe((state) => {
      if (state.accessToken !== null && state.accessToken !== staleToken) {
        finish(state.accessToken);
      } else if (state.status === 'anonymous') {
        finish(null);
      }
    });
  });
}

const peerIsRefreshing = () => Date.now() - peerRefreshAnnouncedAt < PEER_REFRESH_TIMEOUT_MS;

/**
 * Fallback for browsers without Web Locks: wait a random moment, take a token another tab has
 * produced meanwhile or wait for one it announced, otherwise announce our own refresh and run it.
 */
async function runCoordinated(
  staleToken: string | null,
  task: () => Promise<string | null>,
): Promise<string | null> {
  await sleep(JITTER_MIN_MS + Math.random() * (JITTER_MAX_MS - JITTER_MIN_MS));
  if (peerIsRefreshing()) {
    const peerToken = await waitForPeerToken(staleToken);
    if (peerToken !== undefined) {
      return peerToken;
    }
  }
  const current = useAuthStore.getState().accessToken;
  if (current && current !== staleToken) {
    return current;
  }
  postAuthMessage({ type: 'refreshing', id: crypto.randomUUID() });
  return task();
}

function runExclusive(
  staleToken: string | null,
  task: () => Promise<string | null>,
): Promise<string | null> {
  if (typeof navigator !== 'undefined' && navigator.locks) {
    return navigator.locks.request(REFRESH_LOCK, task);
  }
  return runCoordinated(staleToken, task);
}

async function refreshUnlessDone(staleToken: string | null): Promise<string | null> {
  // While this tab waited for the lock, another tab may have refreshed and sent its token here.
  const current = useAuthStore.getState().accessToken;
  if (current && current !== staleToken) {
    return current;
  }
  try {
    const { accessToken } = await refresh();
    if (!accessToken) {
      throw new ApiError(401, undefined);
    }
    acceptToken(accessToken);
    return accessToken;
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) {
      // The refresh token is gone or revoked; the backend has already deleted the cookie.
      endSession();
      return null;
    }
    // 429, a server error or no network: the cookie may still be good, so keep it, and leave
    // /refresh alone for a while instead of asking again on every failing request.
    const seconds =
      error instanceof ApiError && error.retryAfterSeconds !== undefined
        ? error.retryAfterSeconds
        : DEFAULT_REFRESH_PAUSE_SECONDS;
    refreshPausedUntil = Date.now() + seconds * 1000;
    if (useAuthStore.getState().status === 'unknown') {
      // At start-up: carry on as a guest in this tab. The next start-up tries again.
      useAuthStore.getState().clear();
    }
    return null;
  }
}

/**
 * Gets a new access token with the refresh cookie. Single flight: concurrent callers in this tab
 * share one request, and the Web Lock (or its fallback) queues the tabs. Resolves with null when
 * there is no session, or while /refresh is paused after a failure.
 *
 * @param staleToken the token that was rejected; if the store already holds another one, that one
 *   is returned without a new refresh
 */
export function refreshSession(staleToken: string | null): Promise<string | null> {
  if (Date.now() < refreshPausedUntil) {
    return Promise.resolve(null);
  }
  refreshing ??= runExclusive(staleToken, () => refreshUnlessDone(staleToken)).finally(() => {
    refreshing = null;
  });
  return refreshing;
}

/** Restores the session at start-up, once. Protected pages wait while the status is `unknown`. */
export function bootstrapSession(): Promise<unknown> {
  if (useAuthStore.getState().status !== 'unknown') {
    return Promise.resolve();
  }
  if (shouldSkipRestore()) {
    useAuthStore.getState().clear();
    return Promise.resolve();
  }
  return refreshSession(null);
}

/**
 * Signs out here and in every other tab. Also used after the account is deleted.
 *
 * The local session always ends. If the server did not confirm (network error, 5xx, 429), the
 * refresh cookie may still be valid: the tabs stop restoring from it, the store's
 * `signOutFailed` asks the user to retry, and the error is rethrown for the caller.
 * A 401 means there was no server session left, which counts as success.
 */
export async function signOut(): Promise<void> {
  let failure: unknown = null;
  try {
    await logout();
  } catch (error) {
    if (!(error instanceof ApiError && error.status === 401)) {
      failure = error;
    }
  }
  setSkipRestore(failure !== null || shouldSkipRestore());
  useAuthStore.getState().setSignOutFailed(failure !== null);
  endSession(failure !== null);
  if (failure !== null) {
    throw failure;
  }
}

/**
 * Ends the session here and in every other tab after the server has already ended it and deleted
 * the cookie, as `POST /auth/logout-all` does. No further request is needed.
 */
export function forgetSession(): void {
  useAuthStore.getState().setSignOutFailed(false);
  endSession();
}

/** Follows the other tabs: their new tokens and their sign-outs. Returns the unsubscribe function. */
export function syncSessionAcrossTabs(): () => void {
  return subscribeAuthMessages((message) => {
    switch (message.type) {
      case 'token':
        // Another tab signed in or refreshed, so the cookie is good again.
        setSkipRestore(false);
        useAuthStore.getState().setToken(message.accessToken);
        break;
      case 'logout':
        if (message.skipRestore) {
          setSkipRestore(true);
        }
        useAuthStore.getState().clear();
        break;
      case 'refreshing':
        peerRefreshAnnouncedAt = Date.now();
        break;
    }
  });
}

/**
 * Calls `onChange` whenever the signed-in user changes: sign-out (A → none) or a different
 * account (A → B), also when the new token came from another tab. Refreshes for the same user and
 * signing in from a guest state do not count.
 */
export function watchSessionOwner(onChange: () => void): () => void {
  return useAuthStore.subscribe((state, previous) => {
    if (state.accessToken === previous.accessToken) {
      return;
    }
    const before = sessionOwner(previous.accessToken);
    if (before !== null && before !== sessionOwner(state.accessToken)) {
      onChange();
    }
  });
}

/** Module state is per page load; tests share one module, so they reset it. */
export function resetSessionForTests(): void {
  refreshing = null;
  refreshPausedUntil = 0;
  peerRefreshAnnouncedAt = 0;
  setSkipRestore(false);
}
