import { http, HttpResponse } from 'msw';
import type {
  AdminOrderPaymentsResponse,
  AdminOrderResponse,
  AdminOrderSummaryResponse,
  RefundResponse,
} from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API, signedInHandlers } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { adminOrderRoutes } from './routes';

export const ORDERS_API = `${API}/admin/orders`;
export const NUMBER = 'KV-2026-000007';
export const PAGE = `/admin/siparisler/${NUMBER}`;
export const ORDER_ID = '66666666-7777-8888-9999-000000000000';
export const CUSTOMER_ID = '11111111-2222-3333-4444-555555555555';

/** The order pages for a signed-in admin, without the app's layout and guards. */
export function renderAdminOrders(path: string, permissions: string[] = []) {
  server.use(
    ...signedInHandlers({
      roles: ['ADMIN'],
      permissions: ['dashboard:read', 'order:manage', ...permissions],
    }),
  );
  useAuthStore.setState({ accessToken: 'access-token', status: 'authenticated' });
  return renderRoutes([{ path: '/admin', children: adminOrderRoutes }], path);
}

const address = {
  fullName: 'Deniz Kaya',
  phone: '+905321234567',
  cityName: 'İstanbul',
  districtName: 'Kadıköy',
  addressLine: 'Moda Mah. Örnek Sok. No: 12',
};

export function summary(
  overrides: Partial<AdminOrderSummaryResponse> = {},
): AdminOrderSummaryResponse {
  return {
    number: NUMBER,
    placedAt: '2026-12-16T11:32:00Z',
    status: 'PAID',
    recipientName: 'Deniz Kaya',
    itemCount: 3,
    grandTotal: '767.00',
    refundOpen: false,
    ...overrides,
  };
}

export function order(overrides: Partial<AdminOrderResponse> = {}): AdminOrderResponse {
  return {
    id: ORDER_ID,
    number: NUMBER,
    status: 'PAID',
    placedAt: '2026-12-16T11:32:00Z',
    paidAt: '2026-12-16T11:33:00Z',
    reservedUntil: '2026-12-16T11:47:00Z',
    items: [
      {
        id: 'item-1',
        sku: 'BAL-KST-450',
        productName: 'Kestane Balı',
        productSlug: 'kestane-bali',
        weightGrams: 450,
        unitPrice: '359.00',
        quantity: 2,
        lineTotal: '718.00',
      },
    ],
    subtotal: '718.00',
    shippingFee: '49.00',
    taxTotal: '15.00',
    grandTotal: '767.00',
    shippingAddress: address,
    billingAddress: address,
    payment: { state: 'PAID', cardLast4: '2187', cardAssociation: 'VISA' },
    refundOpen: false,
    customer: {
      id: CUSTOMER_ID,
      firstName: 'Deniz',
      lastName: 'Kaya',
      email: 'deniz@example.com',
    },
    history: [
      {
        toStatus: 'PENDING_PAYMENT',
        changedAt: '2026-12-16T11:32:00Z',
        changedBy: 'CUSTOMER',
      },
      {
        fromStatus: 'PENDING_PAYMENT',
        toStatus: 'PAID',
        changedAt: '2026-12-16T11:33:00Z',
        changedBy: 'SYSTEM',
      },
    ],
    legalAcceptances: [
      { document: 'PRE_INFO_FORM', version: '1.0', acceptedAt: '2026-12-16T11:32:00Z' },
    ],
    ...overrides,
  };
}

export function refund(overrides: Partial<RefundResponse> = {}): RefundResponse {
  return {
    refundNo: 1,
    purpose: 'CANCELLATION',
    method: 'CANCEL',
    amount: '767.00',
    status: 'SUCCEEDED',
    restock: true,
    reason: 'Müşteri vazgeçti',
    createdBy: 'yonetici@example.com',
    createdAt: '2026-12-16T12:00:00Z',
    lastRequestAt: '2026-12-16T12:00:00Z',
    items: [],
    ...overrides,
  };
}

export function payments(refunds: RefundResponse[] = []): AdminOrderPaymentsResponse {
  return {
    payments: [
      {
        attemptNo: 1,
        status: 'SUCCEEDED',
        amount: '767.00',
        provider: 'IYZICO',
        providerPaymentId: '22416032',
        cardLast4: '2187',
        cardAssociation: 'VISA',
        createdAt: '2026-12-16T11:32:30Z',
        completedAt: '2026-12-16T11:33:00Z',
      },
    ],
    refunds,
  };
}

/**
 * The backend's side of one order: the reads answer with `state`, which a test changes from its
 * write handlers.
 */
export function orderApi(initial: AdminOrderResponse, refunds: RefundResponse[] = []) {
  const state = { order: initial, payments: payments(refunds) };
  server.use(
    http.get(`${ORDERS_API}/${NUMBER}`, () => HttpResponse.json(state.order)),
    http.get(`${ORDERS_API}/${NUMBER}/payments`, () => HttpResponse.json(state.payments)),
  );
  return state;
}
