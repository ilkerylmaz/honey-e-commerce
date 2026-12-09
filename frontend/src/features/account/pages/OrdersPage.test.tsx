import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { renderAccount } from '../test-utils';

describe('OrdersPage', () => {
  it('shows the empty state with a way to the shop', async () => {
    renderAccount('/hesabim/siparisler');

    expect(
      await screen.findByRole('heading', { level: 2, name: tr.account.orders.title }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 3, name: tr.account.orders.emptyTitle }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: tr.account.orders.browse })).toHaveAttribute(
      'href',
      '/ballar',
    );
  });
});
