import { z } from '@/shared/forms/zod';
import { normalizePrice, toApiPrice } from '@/shared/lib/price';

/** 0.00–99 999.99 (spec F5 §5.7). */
const AMOUNT_PATTERN = /^\d{1,5}(\.\d{1,2})?$/;

/** An amount typed as text, `49,90` or `49.90`; 0 is fine. The output is ready for the API. */
const amount = z
  .string()
  .trim()
  .min(1, { message: 'NotNull', abort: true })
  .transform(normalizePrice)
  .refine((value) => AMOUNT_PATTERN.test(value), {
    message: 'SHIPPING_AMOUNT_INVALID',
    abort: true,
  })
  .transform(toApiPrice);

export const shippingSchema = z.object({ flatFee: amount, freeThreshold: amount });
