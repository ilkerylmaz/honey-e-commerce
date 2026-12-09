import type { FieldValues, Path, UseFormSetError } from 'react-hook-form';
import tr from '@/i18n/locales/tr.json';
import { ApiError } from './api-error';

type ValidationCode = keyof typeof tr.validation;

function isKnownCode(code: string): code is ValidationCode {
  return Object.hasOwn(tr.validation, code);
}

/**
 * The i18n key of a field error code: one of the backend's `errors[].code` values (`Email`,
 * `PASSWORD_TOO_SHORT`, ...) or a code the client's own schema reports in the same vocabulary.
 */
export function fieldErrorKey(code: string | undefined): `validation.${ValidationCode}` {
  return code && isKnownCode(code) ? `validation.${code}` : 'validation.INVALID';
}

type FieldViolation = { field: string; code: string };

/** The `errors` array of a `400 VALIDATION_FAILED` ProblemDetail, if the error carries one. */
export function fieldViolations(error: unknown): FieldViolation[] {
  if (!(error instanceof ApiError) || typeof error.body !== 'object' || error.body === null) {
    return [];
  }
  const errors = (error.body as { errors?: unknown }).errors;
  if (!Array.isArray(errors)) {
    return [];
  }
  return errors.filter(
    (entry): entry is FieldViolation =>
      typeof entry === 'object' &&
      entry !== null &&
      typeof (entry as FieldViolation).field === 'string' &&
      typeof (entry as FieldViolation).code === 'string',
  );
}

/**
 * Puts the backend's field errors on the form's fields. The message is the error code; the form
 * shows it through `fieldErrorKey`. Returns true when at least one field got an error, so the
 * caller can skip the general message.
 */
export function applyFieldErrors<T extends FieldValues>(
  error: unknown,
  fields: ReadonlyArray<Path<T>>,
  setError: UseFormSetError<T>,
): boolean {
  let applied = false;
  for (const violation of fieldViolations(error)) {
    const field = fields.find((name) => name === violation.field);
    if (field) {
      setError(field, { type: 'server', message: violation.code }, { shouldFocus: !applied });
      applied = true;
    }
  }
  return applied;
}
