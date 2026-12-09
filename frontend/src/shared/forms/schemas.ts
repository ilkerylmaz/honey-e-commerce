import { z } from 'zod';

/*
 * Field rules several features share: the client-side mirror of spec F1-auth §6.2. Every message
 * is an error code in the backend's vocabulary, shown through fieldErrorKey, so client and server
 * errors read the same.
 */

const MIN_PASSWORD_LENGTH = 10;
const MAX_PASSWORD_BYTES = 72;

const utf8Length = (value: string) => new TextEncoder().encode(value).length;

/** A password the policy accepts. The blacklist is checked by the backend only. */
export const newPassword = z
  .string()
  .min(1, 'NotBlank')
  .refine((value) => Array.from(value).length >= MIN_PASSWORD_LENGTH, 'PASSWORD_TOO_SHORT')
  .refine((value) => utf8Length(value) <= MAX_PASSWORD_BYTES, 'PASSWORD_TOO_LONG');

/** The account's current password: compared only, so no policy beyond the backend's size limit. */
export const currentPassword = z.string().min(1, 'NotBlank').max(128, 'Size');

export const personName = z
  .string()
  .trim()
  .min(1, 'NotBlank')
  .max(50, 'Size')
  .regex(/^[\p{L}\p{M} .'-]*$/u, 'NAME_INVALID_CHARACTERS');
