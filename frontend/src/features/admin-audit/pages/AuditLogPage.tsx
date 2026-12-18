import { keepPreviousData } from '@tanstack/react-query';
import { X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { AdminPage } from '@/shared/admin/AdminPage';
import { Pagination } from '@/shared/admin/Pagination';
import { adminHistoryPath } from '@/shared/admin/paths';
import { useAdminListAuditLogs } from '@/shared/api/generated/endpoints/admin-audit-logs/admin-audit-logs';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { Skeleton } from '@/shared/ui/skeleton';
import { AuditFilterBar } from '../components/AuditFilterBar';
import { AuditLogRow, columns } from '../components/AuditLogRow';
import { changed, isFiltered, readFilters, toParams } from '../lib/filters';

/** `/admin/islem-kayitlari` (spec F5 §5.5, §9): newest first, with all filters in the address bar. */
export function AuditLogPage() {
  const { t } = useTranslation();
  const { profile } = useCurrentUser();
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = readFilters(searchParams);
  const logs = useAdminListAuditLogs(toParams(filters), {
    query: { placeholderData: keepPreviousData, refetchOnMount: 'always' },
  });

  const may = (permission: string) => profile?.permissions.includes(permission) ?? false;
  const update = (changes: Record<string, string>) =>
    setSearchParams((previous) => changed(previous, changes));
  const hrefWith = (changes: Record<string, string>) =>
    `?${changed(searchParams, changes).toString()}`;

  // The address bar has only ids; the names are in the logs. While the list of another filter is
  // still on the screen, there may be none of this one.
  const ofAdmin = logs.data?.content.find((log) => log.actorUserId === filters.admin);
  const ofEntity = logs.data?.content.find((log) => log.entityId === filters.entity);

  return (
    <AdminPage title={t('adminAudit.title')} lead={t('adminAudit.lead')}>
      <AuditFilterBar filters={filters} onChange={update} />
      {filters.admin && (
        <ActiveFilter
          text={
            ofAdmin?.actorEmail
              ? t('adminAudit.oneAdminNamed', { email: ofAdmin.actorEmail })
              : t('adminAudit.oneAdmin')
          }
          clear={t('adminAudit.allAdmins')}
          onClear={() => update({ admin: '' })}
        />
      )}
      {filters.entity && (
        <ActiveFilter
          text={
            ofEntity?.entityLabel
              ? t('adminAudit.oneEntityNamed', { name: ofEntity.entityLabel })
              : t('adminAudit.oneEntity')
          }
          clear={t('adminAudit.allEntities')}
          // The type came with the entity.
          onClear={() => update({ entity: '', type: '' })}
        />
      )}

      {logs.isPending ? (
        <div className="flex flex-col gap-2" role="status" aria-label={t('common.loading')}>
          {Array.from({ length: 5 }, (_, index) => (
            <Skeleton key={index} className="h-16 w-full rounded-control" />
          ))}
        </div>
      ) : logs.isError ? (
        <LoadError
          title={t('adminAudit.loadFailed')}
          error={logs.error}
          onRetry={() => void logs.refetch()}
        />
      ) : logs.data.content.length === 0 ? (
        <div className="flex flex-col items-start gap-3 rounded-card border border-dashed border-line bg-paper p-5">
          <p className="text-body text-muted-foreground">
            {isFiltered(filters) ? t('adminAudit.noResults') : t('adminAudit.empty')}
          </p>
          {(isFiltered(filters) || filters.page > 1) && (
            <Button variant="outline" onClick={() => setSearchParams({})}>
              {t('adminAudit.clearFilters')}
            </Button>
          )}
        </div>
      ) : (
        <>
          <p className="-mb-3 text-sm text-muted-foreground" role="status">
            {t('adminAudit.count', { count: logs.data.page.totalElements })}
          </p>
          <div className="xl:overflow-hidden xl:rounded-card xl:border xl:border-line xl:bg-surface">
            {/* Only for the eye: each value says by itself what it is. */}
            <div
              aria-hidden="true"
              className={`hidden gap-4 border-b border-line bg-cream/50 px-4 py-3 text-label font-semibold text-muted-foreground xl:grid ${columns}`}
            >
              <span>{t('adminAudit.column.createdAt')}</span>
              <span>{t('adminAudit.column.actor')}</span>
              <span>{t('adminAudit.column.action')}</span>
              <span>{t('adminAudit.column.entity')}</span>
            </div>
            <ul
              aria-label={t('adminAudit.title')}
              className="flex flex-col gap-3 xl:gap-0 xl:divide-y xl:divide-line"
            >
              {logs.data.content.map((log) => (
                <AuditLogRow
                  key={log.id}
                  log={log}
                  may={may}
                  adminHref={filters.admin ? undefined : hrefWith({ admin: log.actorUserId })}
                  historyHref={
                    filters.entity
                      ? undefined
                      : // Everything that ever happened to it, whatever the list shows now.
                        adminHistoryPath(log.entityType, log.entityId)
                  }
                />
              ))}
            </ul>
          </div>
          <Pagination
            page={filters.page}
            totalPages={logs.data.page.totalPages}
            onPage={(page) => update({ page: page === 1 ? '' : String(page) })}
          />
        </>
      )}
    </AdminPage>
  );
}

type ActiveFilterProps = { text: string; clear: string; onClear: () => void };

/** A filter that was picked in the list and that no field shows. */
function ActiveFilter({ text, clear, onClear }: ActiveFilterProps) {
  return (
    <div className="flex flex-wrap items-center gap-3 text-sm text-ink">
      <p className="min-w-0 break-words">{text}</p>
      <Button variant="outline" onClick={onClear}>
        <X aria-hidden="true" data-icon="inline-start" />
        {clear}
      </Button>
    </div>
  );
}
