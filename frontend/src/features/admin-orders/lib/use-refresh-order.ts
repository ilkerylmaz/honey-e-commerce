import { useQueryClient } from '@tanstack/react-query';
import {
  getAdminGetOrderQueryKey,
  getAdminListOrdersQueryKey,
} from '@/shared/api/generated/endpoints/admin-orders/admin-orders';
import { getAdminGetOrderPaymentsQueryKey } from '@/shared/api/generated/endpoints/admin-payments/admin-payments';

/** Reads the order, its payments and the lists again. Never rejects: a failed read shows itself. */
export function useRefreshOrder(number: string) {
  const queryClient = useQueryClient();
  return async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: getAdminGetOrderQueryKey(number) }),
      queryClient.invalidateQueries({ queryKey: getAdminGetOrderPaymentsQueryKey(number) }),
      queryClient.invalidateQueries({ queryKey: getAdminListOrdersQueryKey() }),
    ]);
  };
}
