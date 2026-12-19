import { expect, it } from 'vitest';
import i18n from '@/i18n';
import tr from './locales/tr.json';

// Spec F6 §5.3: customers do not download the admin panel's texts.
it('adds the admin texts only when the admin panel asks for them', async () => {
  expect(i18n.exists('adminOrders.nav')).toBe(false);

  const { trAdmin } = await import('./admin');

  expect(i18n.t('adminOrders.nav')).toBe(trAdmin.adminOrders.nav);
  expect(i18n.t('nav.cart')).toBe(tr.nav.cart);
});

it('defines every section in one of the two files only', async () => {
  const { trAdmin } = await import('./admin');

  expect(Object.keys(trAdmin).filter((section) => section in tr)).toEqual([]);
});
