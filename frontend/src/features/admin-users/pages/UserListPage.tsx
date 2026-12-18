import { keepPreviousData } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router';
import { AdminPage } from '@/shared/admin/AdminPage';
import { Pagination } from '@/shared/admin/Pagination';
import { adminUserPath } from '@/shared/admin/paths';
import { useAdminListUsers } from '@/shared/api/generated/endpoints/admin-users/admin-users';
import type { AdminUserSummaryResponse } from '@/shared/api/generated/model';
import { formatDate } from '@/shared/lib/date';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { Skeleton } from '@/shared/ui/skeleton';
import { UserFilterBar } from '../components/UserFilterBar';
import { UserStatusBadge } from '../components/UserStatusBadge';
import { isFiltered, readFilters, toParams } from '../lib/filters';
import { fullName } from '../lib/name';
import { roleName } from '../lib/roles';

/** One row on wide screens, a card below: name, e-mail, role, state, member since. */
const columns = 'xl:grid-cols-[minmax(0,1fr)_minmax(0,1.4fr)_8rem_12rem_9rem]';

/** `/admin/uyeler` (spec F5 §5.4, §9): newest first, with all filters in the address bar. */
export function UserListPage() {
  const { t } = useTranslation();
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = readFilters(searchParams);
  const users = useAdminListUsers(toParams(filters), {
    query: { placeholderData: keepPreviousData, refetchOnMount: 'always' },
  });

  /** Any change but paging starts again from the first page. */
  const update = (changes: Record<string, string>) => {
    setSearchParams((previous) => {
      const next = new URLSearchParams(previous);
      next.delete('page');
      for (const [name, value] of Object.entries(changes)) {
        if (value === '') {
          next.delete(name);
        } else {
          next.set(name, value);
        }
      }
      return next;
    });
  };

  return (
    <AdminPage title={t('adminUsers.list.title')} lead={t('adminUsers.list.lead')}>
      <UserFilterBar filters={filters} onChange={update} />

      {users.isPending ? (
        <div className="flex flex-col gap-2" role="status" aria-label={t('common.loading')}>
          {Array.from({ length: 5 }, (_, index) => (
            <Skeleton key={index} className="h-16 w-full rounded-control" />
          ))}
        </div>
      ) : users.isError ? (
        <LoadError
          title={t('adminUsers.list.loadFailed')}
          error={users.error}
          onRetry={() => void users.refetch()}
        />
      ) : users.data.content.length === 0 ? (
        <div className="flex flex-col items-start gap-3 rounded-card border border-dashed border-line bg-paper p-5">
          <p className="text-body text-muted-foreground">{t('adminUsers.list.noResults')}</p>
          {(isFiltered(filters) || filters.page > 1) && (
            <Button variant="outline" onClick={() => setSearchParams({})}>
              {t('adminUsers.list.clearFilters')}
            </Button>
          )}
        </div>
      ) : (
        <>
          <p className="-mb-3 text-sm text-muted-foreground" role="status">
            {t('adminUsers.list.count', { count: users.data.page.totalElements })}
          </p>
          <div className="xl:overflow-hidden xl:rounded-card xl:border xl:border-line xl:bg-surface">
            {/* Only for the eye: each value says by itself what it is. */}
            <div
              aria-hidden="true"
              className={`hidden gap-4 border-b border-line bg-cream/50 px-4 py-3 text-label font-semibold text-muted-foreground xl:grid ${columns}`}
            >
              <span>{t('adminUsers.list.column.name')}</span>
              <span>{t('adminUsers.list.column.email')}</span>
              <span>{t('adminUsers.list.column.role')}</span>
              <span>{t('adminUsers.list.column.status')}</span>
              <span className="text-right">{t('adminUsers.list.column.createdAt')}</span>
            </div>
            <ul
              aria-label={t('adminUsers.list.title')}
              className="flex flex-col gap-3 xl:gap-0 xl:divide-y xl:divide-line"
            >
              {users.data.content.map((user) => (
                <UserRow key={user.id} user={user} />
              ))}
            </ul>
          </div>
          <Pagination
            page={filters.page}
            totalPages={users.data.page.totalPages}
            onPage={(page) => update({ page: page === 1 ? '' : String(page) })}
          />
        </>
      )}
    </AdminPage>
  );
}

function UserRow({ user }: { user: AdminUserSummaryResponse }) {
  const { t } = useTranslation();

  return (
    <li
      className={`grid grid-cols-1 items-center gap-x-4 gap-y-2 rounded-card border border-line bg-surface p-4 text-sm xl:rounded-none xl:border-0 xl:py-3 ${columns}`}
    >
      <Link className="link-text min-w-0 break-words" to={adminUserPath(user.id)}>
        {fullName(user) || t('adminUsers.noName')}
      </Link>
      <p className="min-w-0 break-all text-ink">{user.email ?? t('adminUsers.noEmail')}</p>
      <p className="text-muted-foreground">
        {user.roles.map((role) => roleName(t, role)).join(', ')}
      </p>
      <UserStatusBadge status={user.status} />
      <p className="text-muted-foreground xl:text-right">{formatDate(user.createdAt)}</p>
    </li>
  );
}
