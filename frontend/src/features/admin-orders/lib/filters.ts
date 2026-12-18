import { readDay } from '@/shared/admin/day-param';
import { readPage } from '@/shared/admin/page-param';
import { type AdminListOrdersParams, OrderStatus } from '@/shared/api/generated/model';
import { isUuid } from '@/shared/lib/uuid';

export const PAGE_SIZE = 20;

/** The filters as the address bar has them; '' is "not set". */
export type OrderFilters = {
  q: string;
  status: OrderStatus | '';
  from: string;
  to: string;
  refundOpen: boolean;
  user: string;
  page: number;
};

const STATUSES = Object.values(OrderStatus);

/** Reads the filters from the address. What the API would refuse anyway is left out. */
export function readFilters(params: URLSearchParams): OrderFilters {
  const q = (params.get('q') ?? '').trim();
  const user = params.get('user');
  return {
    q: q.length >= 2 ? q.slice(0, 100) : '',
    status: STATUSES.find((status) => status === params.get('status')) ?? '',
    from: readDay(params.get('from')),
    to: readDay(params.get('to')),
    refundOpen: params.get('refund') === 'open',
    user: isUuid(user) ? user : '',
    page: readPage(params.get('page')),
  };
}

/** Paging is no filter. */
export const isFiltered = (filters: OrderFilters): boolean =>
  Object.values({ ...filters, page: 0 }).some(Boolean);

export function toParams(filters: OrderFilters): AdminListOrdersParams {
  return {
    page: filters.page - 1,
    size: PAGE_SIZE,
    ...(filters.q && { q: filters.q }),
    ...(filters.status && { status: [filters.status] }),
    ...(filters.from && { from: filters.from }),
    ...(filters.to && { to: filters.to }),
    ...(filters.refundOpen && { refundOpen: true }),
    ...(filters.user && { userId: filters.user }),
  };
}
