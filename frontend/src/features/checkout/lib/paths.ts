import { createSearchParams } from 'react-router';

/** The chosen addresses travel in the address bar (spec F4 §9), so they survive a reload. */
export const SHIPPING_PARAM = 'teslimat';
export const BILLING_PARAM = 'fatura';

export const CART_PATH = '/sepet';
export const ADDRESS_PATH = '/odeme/adres';
export const SUMMARY_PATH = '/odeme/ozet';
export const ORDERS_PATH = '/hesabim/siparisler';

export const cardPath = (orderNumber: string) => `/odeme/kart/${encodeURIComponent(orderNumber)}`;

export const resultPath = (orderNumber: string) =>
  `/odeme/sonuc?${createSearchParams({ siparis: orderNumber }).toString()}`;

/** The way back from the card to the summary, kept in the navigation state. */
export const cardState = (summarySearch: string) => ({ summarySearch });

export function readSummarySearch(state: unknown): string {
  if (typeof state === 'object' && state !== null && 'summarySearch' in state) {
    const { summarySearch } = state;
    return typeof summarySearch === 'string' && summarySearch.startsWith('?') ? summarySearch : '';
  }
  return '';
}
