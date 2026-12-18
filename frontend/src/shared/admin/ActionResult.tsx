import { ErrorNotice, SuccessNotice } from '@/shared/ui/notice';
import type { ActionNotice } from './action';

/** How the last action on this page ended. */
export function ActionResult({ notice }: { notice: ActionNotice | null }) {
  if (!notice) {
    return null;
  }
  return notice.tone === 'success' ? (
    <SuccessNotice>{notice.text}</SuccessNotice>
  ) : (
    <ErrorNotice>{notice.text}</ErrorNotice>
  );
}
