import { useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { type ActionNotice, isConflict } from '@/shared/admin/action';
import { getAdminListOrdersQueryKey } from '@/shared/api/generated/endpoints/admin-orders/admin-orders';
import {
  getAdminGetUserQueryKey,
  getAdminListUsersQueryKey,
} from '@/shared/api/generated/endpoints/admin-users/admin-users';
import { useFailureMessage } from '@/shared/api/use-failure-message';

/**
 * Runs a change of an account and reads everything about it again, the orders too: a ban cancels
 * the unpaid one. Resolves with what the page should say, also if another admin was faster; throws
 * every other failure.
 */
export function useUserAction(id: string) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();

  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: getAdminGetUserQueryKey(id) }),
      queryClient.invalidateQueries({ queryKey: getAdminListUsersQueryKey() }),
      queryClient.invalidateQueries({ queryKey: getAdminListOrdersQueryKey() }),
    ]);

  return async (change: () => Promise<unknown>, done: string): Promise<ActionNotice> => {
    try {
      await change();
    } catch (failure) {
      await refresh();
      if (isConflict(failure)) {
        return { tone: 'error', text: `${failureMessage(failure)} ${t('adminUsers.reloaded')}` };
      }
      throw failure;
    }
    await refresh();
    return { tone: 'success', text: done };
  };
}
