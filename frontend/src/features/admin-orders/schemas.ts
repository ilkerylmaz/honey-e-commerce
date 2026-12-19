import { z } from '@/shared/forms/zod';
import { adminReason, PLAIN_TEXT } from '@/shared/forms/schemas';

const shipmentText = z
  .string()
  .trim()
  .max(60, 'Size')
  .regex(PLAIN_TEXT, 'SHIPMENT_INVALID_CHARACTERS');

/** Both may stay empty (spec F5 §5.2). */
export const shipmentSchema = z.object({ carrier: shipmentText, trackingNumber: shipmentText });

export type ShipmentForm = z.infer<typeof shipmentSchema>;

export const refundSchema = z.object({
  reason: adminReason,
  restock: z.boolean(),
});

export type RefundForm = z.infer<typeof refundSchema>;
