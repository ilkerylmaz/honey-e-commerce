import tr from '@/i18n/locales/tr.json';
import { ApiError } from './api-error';

type ErrorCode = keyof typeof tr.errors;

function isKnownCode(code: string): code is ErrorCode {
  return Object.hasOwn(tr.errors, code);
}

/** The i18n key describing a failed call, built from the ProblemDetail `code`. */
export function errorMessageKey(error: unknown): `errors.${ErrorCode}` {
  if (error instanceof ApiError && error.code && isKnownCode(error.code)) {
    return `errors.${error.code}`;
  }
  return 'errors.UNKNOWN';
}
