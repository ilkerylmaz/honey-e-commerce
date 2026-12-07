import { useTranslation } from 'react-i18next';
import { Outlet, ScrollRestoration } from 'react-router';
import { SiteHeader } from './SiteHeader';

export function StoreLayout() {
  const { t } = useTranslation();

  return (
    <>
      <SiteHeader
        title={t('app.name')}
        navLabel={t('nav.main')}
        links={[
          { to: '/', label: t('nav.home') },
          { to: '/hesabim', label: t('nav.account') },
          { to: '/giris', label: t('nav.login') },
          { to: '/durum', label: t('nav.status') },
        ]}
      />
      <main id="content" className="mx-auto max-w-5xl p-6">
        <Outlet />
      </main>
      <ScrollRestoration />
    </>
  );
}
