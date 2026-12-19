import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useCategoryLinks } from '@/features/catalog/use-category-links';
import { BrandLogo } from '@/shared/ui/brand-logo';

export function SiteFooter() {
  const { t } = useTranslation();

  const links = [
    ...useCategoryLinks(),
    { to: '/hesabim', label: t('nav.account') },
    { to: '/hakkimizda', label: t('pages.about.title') },
    { to: '/sss', label: t('pages.faq.title') },
    { to: '/iletisim', label: t('pages.contact.title') },
  ];
  const legal = [
    { to: '/iade-kosullari', label: t('pages.returns.title') },
    { to: '/kvkk', label: t('pages.privacyNotice.title') },
    { to: '/mesafeli-satis', label: t('pages.distanceSales.title') },
  ];

  return (
    <footer className="mt-16 bg-night text-paper">
      <div className="mx-auto grid max-w-[1440px] gap-8 px-4 py-10 md:grid-cols-3 md:items-start md:px-8 lg:px-16">
        <div className="flex flex-col gap-4">
          <Link to="/" aria-label={t('app.homeLink')} className="w-fit">
            <BrandLogo markClassName="text-honey" />
          </Link>
          <p className="text-sm">{t('layout.copyright')}</p>
        </div>
        <nav aria-label={t('nav.footer')}>
          <ul className="flex flex-wrap gap-x-10 gap-y-2 md:justify-center">
            {links.map((link) => (
              <li key={link.to}>
                <Link
                  className="inline-flex min-h-10 items-center text-sm font-semibold hover:text-honey"
                  to={link.to}
                >
                  {link.label}
                </Link>
              </li>
            ))}
          </ul>
        </nav>
        <div className="flex flex-col gap-3 md:items-end md:text-right">
          <p className="text-body">{t('layout.footerTagline')}</p>
          <p className="text-sm text-paper/80">{t('layout.footerNote')}</p>
          <nav aria-label={t('nav.legal')}>
            <ul className="flex flex-wrap gap-x-4 md:justify-end">
              {legal.map((link) => (
                <li key={link.to}>
                  <Link
                    className="inline-flex min-h-10 items-center text-sm text-paper/80 underline underline-offset-4 hover:text-honey"
                    to={link.to}
                  >
                    {link.label}
                  </Link>
                </li>
              ))}
            </ul>
          </nav>
        </div>
      </div>
    </footer>
  );
}
