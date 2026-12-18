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

// errors[].code values the F2 catalog endpoints send (spec F2-catalog §6.1, §6.2).
const F2_FIELD_CODES = [
  'NotEmpty',
  'Min',
  'Max',
  'Positive',
  'DecimalMin',
  'Digits',
  'LOCALE_UNSUPPORTED',
  'COMPARE_AT_PRICE_NOT_GREATER',
  'VARIANT_SIZE_REQUIRED',
  'TAX_RATE_INVALID',
  'CATEGORY_NOT_FOUND',
  'SORT_REQUIRES_QUERY',
  'IMAGE_ORDER_MISMATCH',
];

// errors[].code values the F4 checkout and payment endpoints add (spec F4-checkout-payment §5.8).
const F4_FIELD_CODES = [
  'ADDRESS_NOT_FOUND',
  'NOTE_INVALID_CHARACTERS',
  'CARD_NUMBER_INVALID',
  'CARD_EXPIRED',
  'CARD_CVC_INVALID',
  'CARD_HOLDER_INVALID',
];

// errors[].code values the F5 admin endpoints add (spec F5-admin §7).
const F5_FIELD_CODES = ['SHIPMENT_INVALID_CHARACTERS', 'REASON_INVALID_CHARACTERS'];

describe('field error messages', () => {
  it('has a message for every F1 field code', () => {
    expect(Object.keys(tr.validation)).toEqual(expect.arrayContaining(F1_FIELD_CODES));
    for (const code of F1_FIELD_CODES) {
      expect(fieldErrorKey(code)).toBe(`validation.${code}`);
    }
  });

  it('has a message for every F2 field code', () => {
    expect(Object.keys(tr.validation)).toEqual(expect.arrayContaining(F2_FIELD_CODES));
    for (const code of F2_FIELD_CODES) {
      expect(fieldErrorKey(code)).toBe(`validation.${code}`);
    }
  });

  it('has a message for every F4 field code', () => {
    for (const code of F4_FIELD_CODES) {
      expect(fieldErrorKey(code)).toBe(`validation.${code}`);
    }
  });

  it('has a message for every F5 field code', () => {
    for (const code of F5_FIELD_CODES) {
      expect(fieldErrorKey(code)).toBe(`validation.${code}`);
    }
  });

  it('falls back to a generic message for an unknown code', () => {
    expect(fieldErrorKey('SOMETHING_NEW')).toBe('validation.INVALID');
    expect(fieldErrorKey(undefined)).toBe('validation.INVALID');
  });
});
