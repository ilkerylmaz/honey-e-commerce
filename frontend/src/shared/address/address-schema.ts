import { z } from '@/shared/forms/zod';
import { toE164Phone } from '@/shared/lib/phone';

/*
 * Client-side mirror of spec F1-auth §6.2 for addresses. Messages are backend error codes, shown
 * through fieldErrorKey. Phones are typed as 05XX... and leave the form as +90XXXXXXXXXX.
 */

/** Spec F1-auth §6.1: at most 10 addresses per user. */
export const MAX_ADDRESSES = 10;

/** Address text: no control (`\p{Cc}`, e.g. line breaks) or format (`\p{Cf}`) characters. */
const SAFE_TEXT = /^[^\p{Cc}\p{Cf}]*$/u;

const addressText = (min: number, max: number) =>
  z
    .string()
    .trim()
    .min(1, 'NotBlank')
    .regex(SAFE_TEXT, 'ADDRESS_INVALID_CHARACTERS')
    .min(min, 'Size')
    .max(max, 'Size');

const requiredPhone = z
  .string()
  .trim()
  .min(1, 'NotBlank')
  .refine((value) => toE164Phone(value) !== null, 'Phone')
  .transform((value) => toE164Phone(value) ?? value);

/** A select's value: the id as a string, '' while nothing is chosen. */
const requiredId = z
  .string()
  .min(1, 'NotNull')
  .transform((value) => Number(value));

export const addressSchema = z.object({
  title: addressText(1, 30),
  fullName: addressText(1, 100),
  cityId: requiredId,
  districtId: requiredId,
  phone: requiredPhone,
  addressLine: addressText(10, 250),
});
