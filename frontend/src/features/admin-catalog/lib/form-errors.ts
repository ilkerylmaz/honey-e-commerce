import type { FieldError, FieldValues, Path, UseFormSetError } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import tr from '@/i18n/locales/tr.json';
import { ApiError } from '@/shared/api/api-error';
import { fieldErrorKey, fieldViolations } from '@/shared/api/field-errors';

type ErrorCode = keyof typeof tr.errors;

function isErrorCode(code: string | undefined): code is ErrorCode {
  return code !== undefined && Object.hasOwn(tr.errors, code);
}

/**
 * The text of a field error. Its message is a code: a validation code (`Pattern`, from the
 * schema or a 400) or a conflict the backend reported for that field (`PRODUCT_SLUG_TAKEN`,
 * `SKU_TAKEN`), whose message lives under `errors`.
 */
export function useFieldMessage() {
  const { t } = useTranslation();
  return (error: FieldError | undefined) => {
    if (!error) {
      return undefined;
    }
    return isErrorCode(error.message)
      ? t(`errors.${error.message}`)
      : t(fieldErrorKey(error.message));
  };
}

/** `409 CONCURRENT_MODIFICATION`: someone else saved the record after it was read. */
export function isConflict(error: unknown): boolean {
  return error instanceof ApiError && error.code === 'CONCURRENT_MODIFICATION';
}

export function hasCode(error: unknown, code: ErrorCode): boolean {
  return error instanceof ApiError && error.code === code;
}

/**
 * A backend field path in the form's naming: `translations[tr].name` → `name`,
 * `variants[0].price` → `variants.0.price`.
 */
export function formFieldPath(field: string): string {
  return field.replace(/^translations(?:\[tr\]|\.tr)\./, '').replace(/\[(\d+)\]/g, '.$1');
}

/**
 * Puts the field errors of a `400 VALIDATION_FAILED` on the form, after mapping their paths.
 * Returns the fields that took an error, and the codes no field took (e.g. `translations` →
 * LOCALE_UNSUPPORTED) for a form-level message.
 */
export function applyServerFieldErrors<T extends FieldValues>(
  error: unknown,
  isField: (path: string) => path is Path<T>,
  setError: UseFormSetError<T>,
): { fields: Path<T>[]; unmatched: string[] } {
  const fields: Path<T>[] = [];
  const unmatched: string[] = [];
  for (const violation of fieldViolations(error)) {
    const path = formFieldPath(violation.field);
    if (isField(path)) {
      setError(
        path,
        { type: 'server', message: violation.code },
        { shouldFocus: fields.length === 0 },
      );
      fields.push(path);
    } else {
      unmatched.push(violation.code);
    }
  }
  return { fields, unmatched };
}

/** A field-name guard from a list of names. */
export function fieldsIn<T extends FieldValues>(names: readonly string[]) {
  return (path: string): path is Path<T> => names.includes(path);
}
