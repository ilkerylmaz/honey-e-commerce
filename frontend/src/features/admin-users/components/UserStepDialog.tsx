import { useTranslation } from 'react-i18next';
import type { ActionNotice } from '@/shared/admin/action';
import { ConfirmDialog } from '@/shared/admin/ConfirmDialog';
import {
  useAdminGrantAdminRole,
  useAdminRevokeAdminRole,
  useAdminUnbanUser,
} from '@/shared/api/generated/endpoints/admin-users/admin-users';
import type { UserAction } from '../lib/actions';
import { useUserAction } from '../lib/use-user-action';

type UserStepDialogProps = {
  id: string;
  step: Exclude<UserAction, 'ban'>;
  onClose: () => void;
  onDone: (notice: ActionNotice) => void;
};

/** Lifts a ban, gives or takes the admin role: nothing to fill in. */
export function UserStepDialog({ id, step, onClose, onDone }: UserStepDialogProps) {
  const { t } = useTranslation();
  const run = useUserAction(id);
  const steps = {
    unban: useAdminUnbanUser(),
    grantAdmin: useAdminGrantAdminRole(),
    revokeAdmin: useAdminRevokeAdminRole(),
  };

  return (
    <ConfirmDialog
      title={t(`adminUsers.${step}.title`)}
      text={t(`adminUsers.${step}.text`)}
      confirm={t(`adminUsers.${step}.confirm`)}
      danger={step === 'revokeAdmin'}
      onConfirm={async () =>
        onDone(await run(() => steps[step].mutateAsync({ id }), t(`adminUsers.${step}.done`)))
      }
      onClose={onClose}
    />
  );
}
