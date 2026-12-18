import { ChevronDown } from 'lucide-react';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { adminProductPath, adminUserPath } from '@/shared/admin/paths';
import type { AuditLogResponse } from '@/shared/api/generated/model';
import { formatDateTime } from '@/shared/lib/date';
import { adminOrderPath } from '@/shared/order/paths';
import { Button } from '@/shared/ui/button';
import { actionName, entityTypeName, fieldName, valueText } from '../lib/names';

/** One row on wide screens, a card below: time, admin, action, entity, the button for the details. */
export const columns = 'xl:grid-cols-[11rem_minmax(0,1.1fr)_minmax(0,1.1fr)_minmax(0,1.2fr)_8rem]';

type AuditLogRowProps = {
  log: AuditLogResponse;
  /** Whether this admin has the permission, and so may open the pages behind it. */
  may: (permission: string) => boolean;
  /** Addresses of this list with one more filter; missing if the list has that filter already. */
  adminHref?: string;
  historyHref?: string;
};

export function AuditLogRow({ log, may, adminHref, historyHref }: AuditLogRowProps) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const detailsId = useId();
  const action = actionName(t, log.action);
  const actor = log.actorEmail ?? t('adminAudit.adminDeleted');

  return (
    <li className="rounded-card border border-line bg-surface text-sm xl:rounded-none xl:border-0">
      <div className={`grid grid-cols-1 items-center gap-x-4 gap-y-2 p-4 xl:py-3 ${columns}`}>
        <p className="text-muted-foreground">{formatDateTime(log.createdAt)}</p>
        <p className="min-w-0 break-words text-ink">
          {adminHref ? (
            <Link
              className="link-text"
              to={adminHref}
              aria-label={t('adminAudit.onlyThisAdmin', { email: actor })}
            >
              {actor}
            </Link>
          ) : (
            actor
          )}
        </p>
        <p className="min-w-0 font-semibold break-words text-ink">{action}</p>
        <Entity log={log} may={may} />
        <Button
          variant="outline"
          className="justify-self-start xl:justify-self-end"
          aria-expanded={open}
          aria-controls={detailsId}
          aria-label={t('adminAudit.detailsOf', { action })}
          onClick={() => setOpen(!open)}
        >
          {t('adminAudit.details')}
          <ChevronDown
            aria-hidden="true"
            data-icon="inline-end"
            className={open ? 'rotate-180' : undefined}
          />
        </Button>
      </div>
      <div id={detailsId} hidden={!open}>
        {open && <Details log={log} historyHref={historyHref} />}
      </div>
    </li>
  );
}

/** What was changed, linked to its page if it has one that this admin may open. */
function Entity({ log, may }: Pick<AuditLogRowProps, 'log' | 'may'>) {
  const { t } = useTranslation();
  const link = entityLink(log, may);
  const name =
    log.entityLabel && log.entityType === 'ORDER' ? `#${log.entityLabel}` : log.entityLabel;

  return (
    <p className="min-w-0 break-words text-ink">
      <span className="text-muted-foreground">{entityTypeName(t, log.entityType)}</span>
      {link ? (
        <>
          {' '}
          <Link className="link-text" to={link}>
            {/* The log does not know the name of an account. */}
            {name ?? t('adminAudit.userPage')}
          </Link>
        </>
      ) : (
        name && ` ${name}`
      )}
    </p>
  );
}

function entityLink(log: AuditLogResponse, may: (permission: string) => boolean) {
  switch (log.entityType) {
    case 'ORDER':
      return log.entityLabel && may('order:manage') ? adminOrderPath(log.entityLabel) : null;
    case 'PRODUCT':
      return log.entityLabel && may('catalog:write') ? adminProductPath(log.entityId) : null;
    case 'USER':
      return may('user:manage') ? adminUserPath(log.entityId) : null;
    default:
      return null;
  }
}

function Details({ log, historyHref }: Pick<AuditLogRowProps, 'log' | 'historyHref'>) {
  const { t } = useTranslation();
  const fields = [...new Set([...Object.keys(log.before), ...Object.keys(log.after)])];
  // Nothing was there before a creation and nothing is left after a deletion.
  const sides = [
    { label: t('adminAudit.before'), values: log.before },
    { label: t('adminAudit.after'), values: log.after },
  ].filter((side) => Object.keys(side.values).length > 0);

  return (
    <div className="flex flex-col gap-4 border-t border-line bg-paper p-4 max-xl:rounded-b-card">
      <ul className="flex flex-col divide-y divide-line">
        {fields.map((field) => (
          <li
            key={field}
            className="grid gap-x-4 gap-y-2 py-3 first:pt-0 last:pb-0 sm:grid-cols-[11rem_minmax(0,1fr)]"
          >
            <p className="font-semibold break-words text-ink">{fieldName(t, field)}</p>
            <dl className="grid gap-x-4 gap-y-2 sm:grid-cols-2">
              {sides.map(({ label, values }) => (
                <div key={label} className="min-w-0">
                  <dt className="text-label text-muted-foreground">{label}</dt>
                  <dd className="break-words whitespace-pre-line text-ink">
                    {valueText(
                      t,
                      log.entityType,
                      field,
                      Object.hasOwn(values, field) ? values[field] : undefined,
                    )}
                  </dd>
                </div>
              ))}
            </dl>
          </li>
        ))}
      </ul>
      <p className="flex flex-wrap items-center gap-x-6 gap-y-2 text-muted-foreground">
        {historyHref && (
          <Link className="link-text" to={historyHref}>
            {t('adminAudit.history')}
          </Link>
        )}
        {log.ip && (
          <span className="break-all">
            {t('adminAudit.ip')}: {log.ip}
          </span>
        )}
        <span className="break-all">
          {t('adminAudit.entityId')}: {log.entityId}
        </span>
      </p>
    </div>
  );
}
