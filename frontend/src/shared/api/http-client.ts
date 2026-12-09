import { useAuthStore } from '@/shared/auth/auth-store';
import { refreshSession } from '@/shared/auth/session';
import { ApiError, parseRetryAfter } from './api-error';
import { apiUrl } from './api-url';

/** orval types the `error` of every generated hook with this. */
// eslint-disable-next-line @typescript-eslint/no-unused-vars -- orval passes the body type here
export type ErrorType<_ProblemBody> = ApiError;

const AUTH_PATH_PREFIX = '/api/v1/auth/';
const REFRESH_PATH = '/api/v1/auth/refresh';

function parseBody(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return text;
  }
}

async function send<T>(path: string, options: RequestInit, accessToken: string | null): Promise<T> {
  const headers = new Headers(options.headers);
  if (!headers.has('Accept')) {
    headers.set('Accept', 'application/json, application/problem+json');
  }
  if (accessToken) {
    headers.set('Authorization', `Bearer ${accessToken}`);
  }

  const init: RequestInit = { ...options, headers };
  if (path.startsWith(AUTH_PATH_PREFIX)) {
    // The refresh cookie lives on /api/v1/auth; the header is the backend's CSRF check (spec F1 §5).
    headers.set('X-Requested-With', 'XMLHttpRequest');
    init.credentials = 'include';
  }

  const response = await fetch(apiUrl(path), init);
  const text = await response.text();
  const body = text === '' ? undefined : parseBody(text);

  if (!response.ok) {
    throw new ApiError(response.status, body, parseRetryAfter(response.headers.get('Retry-After')));
  }
  return body as T;
}

/**
 * The only way generated hooks reach the backend (see orval.config.ts).
 * Resolves with the response body and rejects with `ApiError` for non-2xx responses.
 * Network failures reject with the `TypeError` thrown by `fetch`.
 *
 * When the access token has expired (`401 AUTH_UNAUTHENTICATED`) the session is refreshed once,
 * shared by all concurrent calls and tabs, and the call is repeated once with the new token.
 */
export async function httpClient<T>(path: string, options: RequestInit = {}): Promise<T> {
  const { accessToken, status } = useAuthStore.getState();
  try {
    return await send<T>(path, options, accessToken);
  } catch (error) {
    const expired =
      error instanceof ApiError &&
      error.status === 401 &&
      error.code === 'AUTH_UNAUTHENTICATED' &&
      path !== REFRESH_PATH &&
      // A guest has nothing to refresh; while start-up is still deciding, the call joins its refresh.
      (accessToken !== null || status !== 'anonymous');
    if (!expired) {
      throw error;
    }
    const freshToken = await refreshSession(accessToken);
    if (!freshToken) {
      throw error;
    }
    return send<T>(path, options, freshToken);
  }
}
