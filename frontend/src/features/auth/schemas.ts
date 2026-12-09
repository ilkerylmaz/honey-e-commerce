import { z } from 'zod';

/*
 * Client-side mirror of spec F1-auth §6.2. Every message is an error code in the backend's
 * vocabulary, shown through fieldErrorKey, so client and server errors read the same.
 */

const MIN_PASSWORD_LENGTH = 10;
const MAX_PASSWORD_BYTES = 72;

const utf8Length = (value: string) => new TextEncoder().encode(value).length;

const email = z.string().trim().min(1, 'NotBlank').max(254, 'Size').pipe(z.email('Email'));

/** A password the policy accepts. The blacklist is checked by the backend only. */
const newPassword = z
  .string()
  .min(1, 'NotBlank')
  .refine((value) => Array.from(value).length >= MIN_PASSWORD_LENGTH, 'PASSWORD_TOO_SHORT')
  .refine((value) => utf8Length(value) <= MAX_PASSWORD_BYTES, 'PASSWORD_TOO_LONG');

const personName = z
  .string()
  .trim()
  .min(1, 'NotBlank')
  .max(50, 'Size')
  .regex(/^[\p{L}\p{M} .'-]*$/u, 'NAME_INVALID_CHARACTERS');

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
export const verifyEmailSchema = z.object({
  password: z.string().min(1, 'NotBlank').max(128, 'Size'),
});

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
