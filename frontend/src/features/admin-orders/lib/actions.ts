import type { AdminOrderResponse } from '@/shared/api/generated/model';

export type OrderAction = 'prepare' | 'ship' | 'correctShipment' | 'deliver' | 'cancel' | 'refund';

/** What can be done with the order now (spec F5 §5.2, §5.3). The backend checks it again. */
export function availableActions(
  order: Pick<AdminOrderResponse, 'status' | 'refundOpen'>,
): OrderAction[] {
  if (order.refundOpen) {
    return [];
  }
  switch (order.status) {
    case 'PAID':
      return ['prepare', 'cancel'];
    case 'PREPARING':
      return ['ship', 'cancel'];
    case 'SHIPPED':
      return ['deliver', 'correctShipment'];
    case 'DELIVERED':
      return ['refund'];
    default:
      return [];
  }
}
