import { screen } from '@testing-library/react';
import { beforeAll, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { renderRoutes } from '@/test/render';
import { legalRoutes } from '../routes';

describe('DistanceSalesPage', () => {
  beforeAll(() => import('./DistanceSalesPage'), 30_000);

  it('shows both documents of a sale and says that they are drafts', async () => {
    renderRoutes([{ path: '/', children: legalRoutes }], '/mesafeli-satis');

    expect(
      await screen.findByRole('heading', { level: 1, name: tr.pages.distanceSales.title }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 2, name: tr.legal.preInformation.title }),
    ).toBeInTheDocument();
    expect(screen.getAllByText(tr.legal.draft)).toHaveLength(2);
    // Sections that only the contract has.
    expect(screen.getByText(tr.legal.distanceSales.subject.text)).toBeInTheDocument();
    expect(screen.getByText(tr.legal.distanceSales.effect.text)).toBeInTheDocument();
  });
});
