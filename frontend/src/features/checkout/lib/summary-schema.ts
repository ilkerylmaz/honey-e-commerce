import { z } from '@/shared/forms/zod';

export const MAX_NOTE = 500;

/** Spec F4 §5.8. Messages are error codes, shown through fieldErrorKey. */
export const summarySchema = z.object({
  customerNote: z
    .string()
    // The order keeps one line; the box on the page wraps, and people press Enter in it.
    .transform((note) => note.replace(/\s+/g, ' ').trim())
    .pipe(
      z
        .string()
        .max(MAX_NOTE, 'Size')
        .regex(/^[^\p{Cc}\p{Cf}]*$/u, 'NOTE_INVALID_CHARACTERS'),
    ),
  preInformationAccepted: z.boolean().refine((accepted) => accepted, 'AssertTrue'),
  distanceSalesAccepted: z.boolean().refine((accepted) => accepted, 'AssertTrue'),
});

export type SummaryInput = z.input<typeof summarySchema>;
export type SummaryValues = z.output<typeof summarySchema>;
