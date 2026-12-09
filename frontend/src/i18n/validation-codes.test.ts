import { describe, expect, it } from 'vitest';
import { fieldErrorKey } from '@/shared/api/field-errors';
import tr from './locales/tr.json';

// errors[].code values the F1 endpoints send (spec F1-auth §6.2, docs/api-conventions.md),
// plus the codes the client's own schemas report.
const F1_FIELD_CODES = [
  'NotBlank',
  'NotNull',
  'Email',
  'Size',
  'AssertTrue',
  'Phone',
  'PASSWORD_TOO_SHORT',
  'PASSWORD_TOO_LONG',
  'PASSWORD_TOO_COMMON',
  'NAME_INVALID_CHARACTERS',
  'PASSWORDS_DO_NOT_MATCH',
  'Pattern',
  'DISTRICT_NOT_FOUND',
  'ADDRESS_INVALID_CHARACTERS',
  'AUTH_CURRENT_PASSWORD_INCORRECT',
];

describe('field error messages', () => {
  it('has a message for every F1 field code', () => {
    expect(Object.keys(tr.validation)).toEqual(expect.arrayContaining(F1_FIELD_CODES));
    for (const code of F1_FIELD_CODES) {
      expect(fieldErrorKey(code)).toBe(`validation.${code}`);
    }
  });

  it('falls back to a generic message for an unknown code', () => {
    expect(fieldErrorKey('SOMETHING_NEW')).toBe('validation.INVALID');
    expect(fieldErrorKey(undefined)).toBe('validation.INVALID');
  });
});
