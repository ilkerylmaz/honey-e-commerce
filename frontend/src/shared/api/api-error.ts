import { readString } from '@/shared/lib/object';

/** A failed API call. `code` is the ProblemDetail code, when the backend sent one. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string | undefined;
  /** The parsed response body, e.g. for the `errors` array of a validation failure. */
  readonly body: unknown;
  /** Seconds from the `Retry-After` header of a 429 or 503 answer, when it had one. */
  readonly retryAfterSeconds: number | undefined;

  constructor(status: number, body: unknown, retryAfterSeconds?: number) {
    const code = readString(body, 'code');
    super(code ?? `HTTP ${status}`);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.body = body;
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

/** Reads `Retry-After` given in seconds; the backend never sends the HTTP-date form. */
export function parseRetryAfter(value: string | null): number | undefined {
  if (value === null || !/^\d+$/.test(value.trim())) {
    return undefined;
  }
  return Number(value.trim());
}
