import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useParams } from 'react-router';
import type { ActionNotice } from '@/shared/admin/action';
import { ActionResult } from '@/shared/admin/ActionResult';
import { AdminPage, Panel, PanelTitle } from '@/shared/admin/AdminPage';
import { Facts } from '@/shared/admin/Facts';
import { HistoryLink } from '@/shared/admin/HistoryLink';
import { ADMIN_USERS_PATH } from '@/shared/admin/paths';
import { ApiError } from '@/shared/api/api-error';
import { useAdminGetUser } from '@/shared/api/generated/endpoints/admin-users/admin-users';
import type { AdminUserResponse } from '@/shared/api/generated/model';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { formatDate, formatDateTime } from '@/shared/lib/date';
import { formatPhone } from '@/shared/lib/phone';
import { isUuid } from '@/shared/lib/uuid';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { ErrorNotice } from '@/shared/ui/notice';
import { BanDialog } from '../components/BanDialog';
import { RecentOrders } from '../components/RecentOrders';
import { UserStatusBadge } from '../components/UserStatusBadge';
import { UserStepDialog } from '../components/UserStepDialog';
import { availableActions, type UserAction } from '../lib/actions';
import { fullName } from '../lib/name';
import { roleName } from '../lib/roles';

/** `/admin/uyeler/:id` (spec F5 §5.4, §9). */
export function UserPage() {
  const { t } = useTranslation();
  const { id } = useParams();
  const valid = isUuid(id);
  const user = useAdminGetUser(valid ? id : '', {
    query: { enabled: valid, refetchOnMount: 'always' },
  });
  const missing = !valid || (user.error instanceof ApiError && user.error.status === 404);

  if (user.data && !missing) {
    return <Detail key={user.data.id} user={user.data} />;
  }
  return (
    <AdminPage
      title={t(missing ? 'adminUsers.detail.notFoundTitle' : 'adminUsers.detail.title')}
      back={{ to: ADMIN_USERS_PATH, label: t('adminUsers.list.title') }}
    >
      {missing ? (
        <ErrorNotice>{t('adminUsers.detail.notFound')}</ErrorNotice>
      ) : user.isError ? (
        <LoadError
          title={t('adminUsers.detail.loadFailed')}
          error={user.error}
          onRetry={() => void user.refetch()}
        />
      ) : (
        <LoadingScreen />
      )}
    </AdminPage>
  );
}

function Detail({ user }: { user: AdminUserResponse }) {
  const { t } = useTranslation();
  const { profile } = useCurrentUser();
  const [dialog, setDialog] = useState<UserAction | null>(null);
  const [notice, setNotice] = useState<ActionNotice | null>(null);

  const actions = availableActions(user, profile?.id);
  const name = fullName(user);
  const close = () => setDialog(null);
  const done = (result: ActionNotice) => {
    setDialog(null);
    setNotice(result);
  };

  return (
    <AdminPage
      title={name || t('adminUsers.noName')}
      lead={user.email ?? t('adminUsers.noEmail')}
      back={{ to: ADMIN_USERS_PATH, label: t('adminUsers.list.title') }}
      action={
        <div className="flex flex-wrap items-center gap-4">
          <HistoryLink type="USER" id={user.id} />
          <UserStatusBadge status={user.status} />
        </div>
      }
    >
      <ActionResult notice={notice} />
      {profile?.id === user.id && (
        <p className="text-sm text-muted-foreground">{t('adminUsers.detail.own')}</p>
      )}
      {actions.length > 0 && (
        <div
          role="group"
          aria-label={t('adminUsers.detail.actions')}
          className="flex flex-wrap gap-3"
        >
          {actions.map((action) => (
            <Button
              key={action}
              size="lg"
              variant="outline"
              onClick={() => {
                setNotice(null);
                setDialog(action);
              }}
            >
              {t(`adminUsers.${action}.button`)}
            </Button>
          ))}
        </div>
      )}

      <div className="grid items-start gap-6 xl:grid-cols-2">
        <div className="flex min-w-0 flex-col gap-6">
          {user.ban && (
            <Panel aria-labelledby="user-ban">
              <PanelTitle id="user-ban">{t('adminUsers.detail.ban')}</PanelTitle>
              <Facts
                items={[
                  [t('adminUsers.detail.banReason'), user.ban.reason],
                  [t('adminUsers.detail.bannedAt'), formatDateTime(user.ban.bannedAt)],
                  [
                    t('adminUsers.detail.bannedBy'),
                    user.ban.bannedBy ?? t('adminUsers.detail.adminDeleted'),
                  ],
                ]}
              />
            </Panel>
          )}
          <Panel aria-labelledby="user-account">
            <PanelTitle id="user-account">{t('adminUsers.detail.account')}</PanelTitle>
            <Facts
              items={[
                [t('adminUsers.detail.phone'), formatPhone(user.phone)],
                [
                  t('adminUsers.detail.roles'),
                  user.roles.map((role) => roleName(t, role)).join(', '),
                ],
                [t('adminUsers.detail.createdAt'), formatDate(user.createdAt)],
                [
                  t('adminUsers.detail.emailVerifiedAt'),
                  user.emailVerifiedAt
                    ? formatDateTime(user.emailVerifiedAt)
                    : t('adminUsers.detail.notVerified'),
                ],
                [
                  t('adminUsers.detail.lockedUntil'),
                  user.lockedUntil && formatDateTime(user.lockedUntil),
                ],
                [
                  t('adminUsers.detail.commercialMessages'),
                  t(
                    user.commercialMessageConsent
                      ? 'adminUsers.detail.yes'
                      : 'adminUsers.detail.no',
                  ),
                ],
              ]}
            />
          </Panel>
        </div>
        {profile?.permissions.includes('order:manage') && <RecentOrders userId={user.id} />}
      </div>

      {dialog === 'ban' && <BanDialog id={user.id} onClose={close} onDone={done} />}
      {dialog !== null && dialog !== 'ban' && (
        <UserStepDialog id={user.id} step={dialog} onClose={close} onDone={done} />
      )}
    </AdminPage>
  );
}
