import { useTranslation } from 'react-i18next';
import { Link, Outlet } from 'react-router';

export function AuthLayout() {
  const { t } = useTranslation();

  return (
    <main className="mx-auto flex min-h-svh max-w-sm flex-col justify-center gap-6 p-6">
      <Link className="text-center text-lg font-semibold" to="/">
        {t('app.name')}
      </Link>
      <Outlet />
    </main>
  );
}
