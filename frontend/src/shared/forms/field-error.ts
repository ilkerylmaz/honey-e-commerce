import type { FieldError } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { fieldErrorKey } from '@/shared/api/field-errors';

/** Turns a form field error, whose message is an error code, into the text to show. */
export function useFieldErrorText() {
  const { t } = useTranslation();
  return (error: FieldError | undefined) => (error ? t(fieldErrorKey(error.message)) : undefined);
}
