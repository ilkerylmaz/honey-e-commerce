import { z } from 'zod';

/** One line: no control and no invisible format characters, as in the backend. */
const PLAIN_TEXT = /^[^\p{Cc}\p{Cf}]*$/u;

const shipmentText = z
  .string()
  .trim()
  .max(60, 'Size')
  .regex(PLAIN_TEXT, 'SHIPMENT_INVALID_CHARACTERS');

/** Both may stay empty (spec F5 §5.2). */
export const shipmentSchema = z.object({ carrier: shipmentText, trackingNumber: shipmentText });

export type ShipmentForm = z.infer<typeof shipmentSchema>;

export const refundSchema = z.object({
  reason: z
    .string()
    .trim()
    .min(1, 'NotBlank')
    .min(3, 'Size')
    .max(500, 'Size')
    .regex(PLAIN_TEXT, 'REASON_INVALID_CHARACTERS'),
  restock: z.boolean(),
});

export type RefundForm = z.infer<typeof refundSchema>;
