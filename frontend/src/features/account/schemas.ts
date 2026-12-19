import { z } from '@/shared/forms/zod';
import { currentPassword, newPassword, personName } from '@/shared/forms/schemas';
import { toE164Phone } from '@/shared/lib/phone';

/*
 * Client-side mirror of spec F1-auth §6.2 for the account pages. Messages are backend error codes,
 * shown through fieldErrorKey. Phones are typed as 05XX... and leave the form as +90XXXXXXXXXX.
 */

/** Optional on the profile: an empty field sends "", which clears the stored number. */
const optionalPhone = z
  .string()
  .trim()
  .refine((value) => value === '' || toE164Phone(value) !== null, 'Phone')
  .transform((value) => (value === '' ? '' : (toE164Phone(value) ?? value)));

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
