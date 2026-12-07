import { ApiError } from './api-error';
import { apiUrl } from './api-url';

/** orval types the `error` of every generated hook with this. */
// eslint-disable-next-line @typescript-eslint/no-unused-vars -- orval passes the body type here
export type ErrorType<_ProblemBody> = ApiError;

function parseBody(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return text;
  }
}

/**
 * The only way generated hooks reach the backend (see orval.config.ts).
 * Resolves with the response body and rejects with `ApiError` for non-2xx responses.
 * Network failures reject with the `TypeError` thrown by `fetch`.
 */
export async function httpClient<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers);
  if (!headers.has('Accept')) {
    headers.set('Accept', 'application/json, application/problem+json');
  }

  const response = await fetch(apiUrl(path), { ...options, headers });
  const text = await response.text();
  const body = text === '' ? undefined : parseBody(text);

  if (!response.ok) {
    throw new ApiError(response.status, body);
  }
  return body as T;
}
