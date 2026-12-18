import { ApiError } from '@/shared/api/api-error';

/** What a page says after an action. */
export type ActionNotice = { tone: 'success' | 'error'; text: string };

/** Another admin was faster: what is stored is not what the page showed. */
export const isConflict = (error: unknown): error is ApiError =>
  error instanceof ApiError && error.status === 409;
