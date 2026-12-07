import { readString } from '@/shared/lib/object';

/** A failed API call. `code` is the ProblemDetail code, when the backend sent one. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string | undefined;
  /** The parsed response body, e.g. for the `errors` array of a validation failure. */
  readonly body: unknown;

  constructor(status: number, body: unknown) {
    const code = readString(body, 'code');
    super(code ?? `HTTP ${status}`);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.body = body;
  }
}
