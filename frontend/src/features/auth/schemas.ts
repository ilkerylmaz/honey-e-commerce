import { z } from '@/shared/forms/zod';
import { currentPassword, newPassword, personName } from '@/shared/forms/schemas';

/*
 * Client-side mirror of spec F1-auth §6.2; the shared field rules live in src/shared/forms.
 */

const email = z.string().trim().min(1, 'NotBlank').max(254, 'Size').pipe(z.email('Email'));

export const loginSchema = z.object({
  email,
  password: z.string().min(1, 'NotBlank').max(1024, 'Size'),
});

export const registerSchema = z.object({
  firstName: personName,
  lastName: personName,
  email,
  password: newPassword,
  acceptMembershipAgreement: z.boolean().refine(Boolean, 'AssertTrue'),
  acceptPrivacyNotice: z.boolean().refine(Boolean, 'AssertTrue'),
  commercialMessageConsent: z.boolean(),
});

/** The account's current password: compared only, so no policy beyond the backend's size limit. */
export const verifyEmailSchema = z.object({ password: currentPassword });

export const forgotPasswordSchema = z.object({ email });

export const resetPasswordSchema = z
  .object({
    newPassword,
    confirmPassword: z.string().min(1, 'NotBlank'),
  })
  .refine((values) => values.newPassword === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'PASSWORDS_DO_NOT_MATCH',
  });
