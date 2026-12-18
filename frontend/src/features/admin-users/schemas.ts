import { z } from 'zod';
import { adminReason } from '@/shared/forms/schemas';

export const banSchema = z.object({ reason: adminReason });

export type BanForm = z.infer<typeof banSchema>;
