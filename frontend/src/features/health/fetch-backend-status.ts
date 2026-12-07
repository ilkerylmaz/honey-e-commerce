import { apiUrl } from '@/shared/api/api-url';
import { readString } from '@/shared/lib/object';

const TIMEOUT_MS = 5000;

export type BackendStatus = 'up' | 'down';

/**
 * Actuator is not part of the OpenAPI document, so orval generates nothing for it. Rather than
 * declaring the response shape by hand, the body is treated as `unknown` and only `status` is read.
 *
 * Throws when the backend cannot be reached or the answer is not a health document.
 */
export async function fetchBackendStatus(signal: AbortSignal): Promise<BackendStatus> {
  const response = await fetch(apiUrl('/actuator/health'), {
    headers: { Accept: 'application/json' },
    cache: 'no-store',
    signal: AbortSignal.any([signal, AbortSignal.timeout(TIMEOUT_MS)]),
  });
  // An unhealthy backend answers 503 with a health document, so the body is read for any status.
  const status = readString(await response.json(), 'status');

  if (status === undefined) {
    throw new Error(`Not a health response (HTTP ${response.status})`);
  }
  return response.ok && status === 'UP' ? 'up' : 'down';
}
