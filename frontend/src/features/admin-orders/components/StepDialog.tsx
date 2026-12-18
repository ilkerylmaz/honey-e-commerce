import { useTranslation } from 'react-i18next';
import {
  useAdminDeliverOrder,
  useAdminPrepareOrder,
} from '@/shared/api/generated/endpoints/admin-orders/admin-orders';
import { type ActionNotice, isConflict, useActionMessages } from '../lib/messages';
import { useRefreshOrder } from '../lib/use-refresh-order';
import { ConfirmDialog } from './ConfirmDialog';

type StepDialogProps = {
  number: string;
  step: 'prepare' | 'deliver';
  onClose: () => void;
  onDone: (notice: ActionNotice) => void;
};

/** PAID → PREPARING and SHIPPED → DELIVERED: nothing to fill in. */
export function StepDialog({ number, step, onClose, onDone }: StepDialogProps) {
  const { t } = useTranslation();
  const refresh = useRefreshOrder(number);
  const messages = useActionMessages();
  const prepare = useAdminPrepareOrder();
  const deliver = useAdminDeliverOrder();

  const run = async () => {
    try {
      await (step === 'prepare' ? prepare : deliver).mutateAsync({ number });
    } catch (failure) {
      await refresh();
      if (isConflict(failure)) {
        onDone(messages.conflict(failure));
        return;
      }
      throw failure;
    }
    await refresh();
    onDone({ tone: 'success', text: t(`adminOrders.${step}.done`) });
  };

  return (
    <ConfirmDialog
      title={t(`adminOrders.${step}.title`)}
      text={t(`adminOrders.${step}.text`)}
      confirm={t(`adminOrders.${step}.confirm`)}
      onConfirm={run}
      onClose={onClose}
    />
  );
}
