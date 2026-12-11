import type { TFunction } from 'i18next';
import type { FieldValues, Path, UseFormSetError } from 'react-hook-form';
import { fieldErrorKey } from '@/shared/api/field-errors';
import { applyServerFieldErrors, hasCode, isConflict } from './form-errors';

export type FailureOutcome = { conflict: true } | { conflict: false; message: string | null };

/**
 * What a failed variant or category save shows: `CONCURRENT_MODIFICATION` asks for a reload, a
 * taken SKU or slug sits on its field, `400` field errors on theirs, anything else is a
 * form-level message.
 */
export function describeFailure<T extends FieldValues>(
  error: unknown,
  form: {
    isField: (path: string) => path is Path<T>;
    setError: UseFormSetError<T>;
    /** A conflict code that belongs to one field, e.g. SKU_TAKEN on `sku`. */
    takenCode?: { code: 'SKU_TAKEN' | 'CATEGORY_SLUG_TAKEN' | 'PRODUCT_SLUG_TAKEN'; field: string };
  },
  t: TFunction,
  failureMessage: (error: unknown) => string,
): FailureOutcome {
  if (isConflict(error)) {
    return { conflict: true };
  }
  const taken = form.takenCode;
  if (taken && hasCode(error, taken.code) && form.isField(taken.field)) {
    form.setError(taken.field, { type: 'server', message: taken.code }, { shouldFocus: true });
    return { conflict: false, message: null };
  }
  const { fields, unmatched } = applyServerFieldErrors(error, form.isField, form.setError);
  if (fields.length > 0) {
    return { conflict: false, message: null };
  }
  const [code] = unmatched;
  return { conflict: false, message: code ? t(fieldErrorKey(code)) : failureMessage(error) };
}
