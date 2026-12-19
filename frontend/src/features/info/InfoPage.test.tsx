import { screen } from '@testing-library/react';
import { beforeAll, describe, expect, it } from 'vitest';
import trInfo from '@/i18n/locales/tr-info.json';
import tr from '@/i18n/locales/tr.json';
import { renderRoutes } from '@/test/render';
import { infoRoutes } from './routes';

const open = (path: string) => renderRoutes([{ path: '/', children: infoRoutes }], path);

describe('InfoPage', () => {
  beforeAll(() => import('./InfoPage'), 30_000);

  it.each([
    ['/hakkimizda', 'about', false],
    ['/sss', 'faq', false],
    ['/iletisim', 'contact', false],
    ['/iade-kosullari', 'returns', true],
    ['/kvkk', 'privacyNotice', true],
  ] as const)('shows %s with its title and every section', async (path, name, draft) => {
    open(path);
    const title = tr.pages[name].title;

    expect(await screen.findByRole('heading', { level: 1, name: title })).toBeInTheDocument();
    expect(document.title).toBe(`${title} · ${tr.app.name}`);
    expect(screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)).toEqual(
      Object.values(trInfo.info[name].sections).map((section) => section.title),
    );
    expect(screen.queryAllByText(tr.legal.draft)).toHaveLength(draft ? 1 : 0);
    // A tag the page does not know would show as text.
    expect(screen.getByRole('article')).not.toHaveTextContent(/[<>]/);
  });

  it('links to the other pages from the text', async () => {
    open('/iade-kosullari');

    const links = await screen.findAllByRole('link');
    expect(new Set(links.map((link) => link.getAttribute('href')))).toEqual(
      new Set(['/iletisim', '/mesafeli-satis']),
    );
  });

  it('grants the same right of withdrawal as the sales contract', () => {
    const { period, exceptions } = trInfo.info.returns.sections;
    const contract = tr.legal.distanceSales.withdrawal.text;

    expect(period.text).toContain('teslim aldığın günden itibaren 14 gün içinde');
    expect(contract).toContain('teslim aldığın günden itibaren 14 gün içinde');
    const exception = exceptions.text.split('. ')[0];
    expect(contract).toContain(exception);
  });
});
