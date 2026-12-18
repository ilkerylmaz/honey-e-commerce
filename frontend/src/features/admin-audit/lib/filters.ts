import { readDay } from '@/shared/admin/day-param';
import { readPage } from '@/shared/admin/page-param';
import type { AdminListAuditLogsParams } from '@/shared/api/generated/model';
import { isUuid } from '@/shared/lib/uuid';

export const PAGE_SIZE = 20;

/** The filters as the address bar has them; '' is "not set". */
export type AuditFilters = {
  type: string;
  action: string;
  from: string;
  to: string;
  /** Id of an account. */
  admin: string;
  /** Id of a product, an order, ... */
  entity: string;
  page: number;
};

/** What the names of actions and entity types look like; which ones there are, the API decides. */
const NAME = /^[A-Z][A-Z0-9_]*$/;

/** Reads the filters from the address. What the API would refuse anyway is left out. */
export function readFilters(params: URLSearchParams): AuditFilters {
  const name = (key: string, max: number) => {
    const value = params.get(key) ?? '';
    return NAME.test(value) && value.length <= max ? value : '';
  };
  const id = (key: string) => {
    const value = params.get(key);
    return isUuid(value) ? value : '';
  };
  return {
    type: name('type', 40),
    action: name('action', 60),
    from: readDay(params.get('from')),
    to: readDay(params.get('to')),
    admin: id('admin'),
    entity: id('entity'),
    page: readPage(params.get('page')),
  };
}

/** Paging is no filter. */
export const isFiltered = (filters: AuditFilters): boolean =>
  Object.values({ ...filters, page: 0 }).some(Boolean);

export function toParams(filters: AuditFilters): AdminListAuditLogsParams {
  return {
    page: filters.page - 1,
    size: PAGE_SIZE,
    ...(filters.type && { entityType: filters.type }),
    ...(filters.action && { action: filters.action }),
    ...(filters.from && { from: filters.from }),
    ...(filters.to && { to: filters.to }),
    ...(filters.admin && { actorUserId: filters.admin }),
    ...(filters.entity && { entityId: filters.entity }),
  };
}

/** The address bar after a change; '' takes a filter out. Any change but paging starts again from the first page. */
export function changed(params: URLSearchParams, changes: Record<string, string>): URLSearchParams {
  const next = new URLSearchParams(params);
  next.delete('page');
  for (const [name, value] of Object.entries(changes)) {
    if (value === '') {
      next.delete(name);
    } else {
      next.set(name, value);
    }
  }
  return next;
}
