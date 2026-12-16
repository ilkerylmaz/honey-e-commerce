import { http, HttpResponse } from 'msw';
import type { AddressResponse, OrderResponse } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API, profile } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { checkoutRoutes } from './routes';

export const NUMBER = 'KV-20261216-ABCD23';

export const home: AddressResponse = {
  id: 'a1',
  title: 'Ev',
  fullName: 'Deniz Kaya',
  phone: '+905321234567',
  districtId: 3401,
  districtName: 'Kadıköy',
  cityId: 34,
  cityName: 'İstanbul',
  addressLine: 'Moda Mah. Örnek Sok. No: 12, D: 5',
  isDefault: true,
};

export const work: AddressResponse = {
  ...home,
  id: 'a2',
  title: 'İş',
  districtId: 3402,
  districtName: 'Şişli',
  addressLine: 'Merkez Mah. Örnek Cad. No: 8, Kat: 2',
  isDefault: false,
};

const minutesFromNow = (minutes: number) => new Date(Date.now() + minutes * 60_000).toISOString();

/** An order that waits for its payment, for another ten minutes. */
export function order(overrides: Partial<OrderResponse> = {}): OrderResponse {
  return {
    number: NUMBER,
    status: 'PENDING_PAYMENT',
    placedAt: minutesFromNow(-5),
    reservedUntil: minutesFromNow(10),
    items: [
      {
        productName: 'Kestane Balı',
        productSlug: 'kestane-bali',
        weightGrams: 450,
        originRegion: 'Zonguldak',
        unitPrice: '300.00',
        quantity: 1,
        lineTotal: '300.00',
      },
    ],
    subtotal: '300.00',
    shippingFee: '49.00',
    taxTotal: '11.14',
    grandTotal: '349.00',
    shippingAddress: home,
    billingAddress: home,
    payment: { state: 'AWAITING' },
    ...overrides,
  };
}

/** Answers `GET /orders/{number}` with what `current` holds at that moment; counts the calls. */
export function orderApi(current: OrderResponse) {
  const api = { current, calls: 0 };
  server.use(
    http.get(`${API}/orders/:number`, () => {
      api.calls++;
      return HttpResponse.json(api.current);
    }),
  );
  return api;
}

export function customerApi(addresses: AddressResponse[], emailVerified = true) {
  const api = { addresses, emailVerified };
  server.use(
    http.get(`${API}/me`, () => HttpResponse.json(profile({ emailVerified: api.emailVerified }))),
    http.get(`${API}/me/addresses`, () => HttpResponse.json(api.addresses)),
  );
  return api;
}

/** The checkout of a signed-in customer, with a stand-in for the pages it leads to. */
export function renderCheckout(path: string) {
  useAuthStore.getState().setToken('token');
  return renderRoutes(
    [{ path: '/', children: [...checkoutRoutes, { path: 'sepet', element: 'SEPET' }] }],
    path,
  );
}
