import { readPage } from '@/shared/admin/page-param';
import { type AdminListOrdersParams, OrderStatus } from '@/shared/api/generated/model';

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
const DAY = /^[1-9]\d{3}-\d{2}-\d{2}$/;
const UUID = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

/** A whole day such as `2026-12-18`. A year that is still being typed (`0202`) is none. */
export const isDay = (value: string): boolean =>
  DAY.test(value) && !Number.isNaN(Date.parse(value));

/** Reads the filters from the address. What the API would refuse anyway is left out. */
export function readFilters(params: URLSearchParams): OrderFilters {
  const day = (name: string) => {
    const value = params.get(name) ?? '';
    return isDay(value) ? value : '';
  };
  const q = (params.get('q') ?? '').trim();
  const user = params.get('user') ?? '';
  return {
    q: q.length >= 2 ? q.slice(0, 100) : '',
    status: STATUSES.find((status) => status === params.get('status')) ?? '',
    from: day('from'),
    to: day('to'),
    refundOpen: params.get('refund') === 'open',
    user: UUID.test(user) ? user : '',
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
