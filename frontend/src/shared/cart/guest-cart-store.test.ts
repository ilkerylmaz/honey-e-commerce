import { afterEach, describe, expect, it } from 'vitest';
import { V1, V2 } from '@/test/cart';
import { GUEST_CART_KEY, syncGuestCartAcrossTabs, useGuestCartStore } from './guest-cart-store';

const store = () => useGuestCartStore.getState();
const saved = () => JSON.parse(localStorage.getItem(GUEST_CART_KEY) ?? 'null') as unknown;
const save = (state: unknown) =>
  localStorage.setItem(GUEST_CART_KEY, JSON.stringify({ state, version: 0 }));

describe('guest cart store', () => {
  afterEach(() => localStorage.clear());

  it('keeps the items and a merge id made with the first one', () => {
    store().replaceItems([{ variantId: V1, quantity: 2 }]);
    const { mergeId } = store();
    expect(mergeId).toMatch(/^[0-9a-f-]{36}$/);
    expect(saved()).toMatchObject({ state: { mergeId, items: [{ variantId: V1, quantity: 2 }] } });

    store().replaceItems([{ variantId: V2, quantity: 1 }]);
    expect(store().mergeId).toBe(mergeId);
  });

  it('gives the next cart another merge id', () => {
    store().replaceItems([{ variantId: V1, quantity: 1 }]);
    const { mergeId } = store();
    store().replaceItems([]);
    expect(store().mergeId).toBeNull();

    store().replaceItems([{ variantId: V1, quantity: 1 }]);
    expect(store().mergeId).not.toBe(mergeId);
  });

  it.each([
    ['nothing', null],
    ['another shape', { items: 'x' }],
    ['an item that is no object', { mergeId: V1, items: [null] }],
    ['a merge id that is no uuid', { mergeId: 'x', items: [{ variantId: V1, quantity: 1 }] }],
    ['a missing merge id', { items: [{ variantId: V1, quantity: 1 }] }],
    ['a quantity of zero', { mergeId: V1, items: [{ variantId: V1, quantity: 0 }] }],
    ['a part of a piece', { mergeId: V1, items: [{ variantId: V1, quantity: 1.5 }] }],
    ['a quantity that is text', { mergeId: V1, items: [{ variantId: V1, quantity: '2' }] }],
    ['a quantity above the limit', { mergeId: V1, items: [{ variantId: V1, quantity: 11 }] }],
    ['an id that is no uuid', { mergeId: V1, items: [{ variantId: 'x', quantity: 1 }] }],
    [
      'too many lines',
      { mergeId: V1, items: Array.from({ length: 31 }, () => ({ variantId: V1, quantity: 1 })) },
    ],
  ])('ignores %s in localStorage', async (_, state) => {
    save(state);
    await useGuestCartStore.persist.rehydrate();
    expect(store().items).toEqual([]);
  });

  it('drops fields it does not know', async () => {
    save({ mergeId: V1, items: [{ variantId: V2, quantity: 3, price: '1.00' }], admin: true });
    await useGuestCartStore.persist.rehydrate();
    expect(store().items).toEqual([{ variantId: V2, quantity: 3 }]);
    expect(store()).not.toHaveProperty('admin');
  });

  it('follows a change made in another tab', () => {
    const stop = syncGuestCartAcrossTabs();
    save({ mergeId: V1, items: [{ variantId: V2, quantity: 3 }] });
    window.dispatchEvent(new StorageEvent('storage', { key: GUEST_CART_KEY }));
    expect(store().items).toEqual([{ variantId: V2, quantity: 3 }]);
    stop();
  });
});
