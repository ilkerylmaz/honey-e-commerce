import { readPage } from '@/shared/admin/page-param';
import { type AdminListUsersParams, UserStatus } from '@/shared/api/generated/model';
import { ROLES, type Role } from './roles';

export const PAGE_SIZE = 20;

/** The filters as the address bar has them; '' is "not set". */
export type UserFilters = { q: string; status: UserStatus | ''; role: Role | ''; page: number };

const STATUSES = Object.values(UserStatus);

/** Reads the filters from the address. What the API would refuse anyway is left out. */
export function readFilters(params: URLSearchParams): UserFilters {
  const q = (params.get('q') ?? '').trim();
  return {
    q: q.length >= 2 ? q.slice(0, 100) : '',
    status: STATUSES.find((status) => status === params.get('status')) ?? '',
    role: ROLES.find((role) => role === params.get('role')) ?? '',
    page: readPage(params.get('page')),
  };
}

/** Paging is no filter. */
export const isFiltered = ({ q, status, role }: UserFilters): boolean =>
  Boolean(q || status || role);

export function toParams({ q, status, role, page }: UserFilters): AdminListUsersParams {
  return {
    page: page - 1,
    size: PAGE_SIZE,
    ...(q && { q }),
    ...(status && { status }),
    ...(role && { role }),
  };
}
