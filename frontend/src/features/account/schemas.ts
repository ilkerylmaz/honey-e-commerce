import { z } from 'zod';
import { currentPassword, newPassword, personName } from '@/shared/forms/schemas';
import { toE164Phone } from '@/shared/lib/phone';

/*
 * Client-side mirror of spec F1-auth §6.2 for the account pages. Messages are backend error codes,
 * shown through fieldErrorKey. Phones are typed as 05XX... and leave the form as +90XXXXXXXXXX.
 */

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

/** Optional on the profile: an empty field sends "", which clears the stored number. */
const optionalPhone = z
  .string()
  .trim()
  .refine((value) => value === '' || toE164Phone(value) !== null, 'Phone')
  .transform((value) => (value === '' ? '' : (toE164Phone(value) ?? value)));

/** A select's value: the id as a string, '' while nothing is chosen. */
const requiredId = z
  .string()
  .min(1, 'NotNull')
  .transform((value) => Number(value));

export const profileSchema = z.object({
  // PATCH /me would accept them missing, but a profile without a name is not offered here.
  firstName: personName,
  lastName: personName,
  phone: optionalPhone,
  commercialMessageConsent: z.boolean(),
});

export const changePasswordSchema = z
  .object({
    currentPassword,
    newPassword,
    confirmPassword: z.string().min(1, 'NotBlank'),
  })
  .refine((values) => values.newPassword === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'PASSWORDS_DO_NOT_MATCH',
  });

export const accountDeletionSchema = z.object({ password: currentPassword });

export const addressSchema = z.object({
  title: addressText(1, 30),
  fullName: addressText(1, 100),
  cityId: requiredId,
  districtId: requiredId,
  phone: requiredPhone,
  addressLine: addressText(10, 250),
});
