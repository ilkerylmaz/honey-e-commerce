import { useTranslation } from 'react-i18next';
import { Link, Outlet } from 'react-router';
import { SiteHeader } from './SiteHeader';

export function AdminLayout() {
  const { t } = useTranslation();

  return (
    <>
      <SiteHeader
        title={t('nav.admin')}
        navLabel={t('nav.adminMenu')}
        links={[{ to: '/admin', label: t('pages.admin.title') }]}
      >
        <Link className="text-muted-foreground" to="/">
          {t('nav.store')}
        </Link>
      </SiteHeader>
      <main id="content" className="mx-auto max-w-5xl p-6">
        <Outlet />
      </main>
    </>
  );
}
