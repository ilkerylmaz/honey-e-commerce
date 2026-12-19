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

it('adds the texts of the information pages only when one is opened', async () => {
  expect(i18n.exists('info.faq.lead')).toBe(false);

  const { trInfo } = await import('./info');

  expect(i18n.t('info.faq.lead')).toBe(trInfo.info.faq.lead);
  expect(i18n.t('nav.cart')).toBe(tr.nav.cart);
});

it('defines every section in one of the files only', async () => {
  const { trAdmin } = await import('./admin');
  const { trInfo } = await import('./info');
  const sections = [tr, trAdmin, trInfo].flatMap((file) => Object.keys(file));

  expect(sections).toHaveLength(new Set(sections).size);
});
