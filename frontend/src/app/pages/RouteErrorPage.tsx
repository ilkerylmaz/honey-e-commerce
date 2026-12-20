import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useRouteError } from 'react-router';
import { BrandLogo } from '@/shared/ui/brand-logo';
import { Button } from '@/shared/ui/button';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { canReloadFor, reloadOnce } from '../stale-chunk';

/**
 * Shown when a page fails to load or render. A page file that is gone since the last deploy gets one
 * reload first. Says nothing about the error itself.
 */
export function RouteErrorPage() {
  const { t } = useTranslation();
  const error = useRouteError();
  const [reloading] = useState(() => canReloadFor(error));

  useEffect(() => {
    if (reloading) {
      reloadOnce();
    }
  }, [reloading]);

  if (reloading) {
    return <LoadingScreen />;
  }

  return (
    <main className="mx-auto flex max-w-[1440px] flex-col items-start gap-8 px-4 py-8 md:px-8 lg:px-16">
      <title>{`${t('pages.error.title')} · ${t('app.name')}`}</title>
      <BrandLogo />
      <div className="flex flex-col gap-2" role="alert">
        <h1 className="text-section text-ink lg:text-page">{t('pages.error.title')}</h1>
        <p className="text-body text-muted-foreground">{t('pages.error.description')}</p>
      </div>
      <div className="flex flex-wrap gap-3">
        <Button size="lg" onClick={() => window.location.reload()}>
          {t('pages.error.reload')}
        </Button>
        <Button asChild size="lg" variant="outline">
          {/* A new document: whatever broke this one is not carried along. */}
          <Link to="/" reloadDocument>
            {t('nav.home')}
          </Link>
        </Button>
      </div>
    </main>
  );
}
