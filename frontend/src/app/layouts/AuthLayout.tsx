import { ArrowLeft } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link, Outlet } from 'react-router';
import apiary1146 from '@/assets/brand/apiary-1146.webp';
import apiary660 from '@/assets/brand/apiary-660.webp';
import { BrandLogo } from '@/shared/ui/brand-logo';
import { PageContent } from '@/shared/ui/page-content';

/** Figma "Giriş" frame: a top bar, then one card with the showcase on the left and the form on the right. */
export function AuthLayout() {
  const { t } = useTranslation();

  return (
    <div className="min-h-svh bg-paper">
      <a
        className="sr-only focus:not-sr-only focus:absolute focus:top-2 focus:left-2 focus:z-10 focus:rounded-control focus:bg-surface focus:p-2"
        href="#content"
      >
        {t('common.skipToContent')}
      </a>
      <header className="mx-auto grid max-w-[1440px] grid-cols-[1fr_auto] items-center gap-4 px-4 py-5 md:grid-cols-3 md:px-16">
        <Link to="/" aria-label={t('app.homeLink')} className="w-fit text-ink">
          <BrandLogo />
        </Link>
        <p className="hidden text-center text-label font-semibold tracking-[0.04em] text-muted-foreground uppercase md:block">
          {t('layout.tagline')}
        </p>
        <Link
          to="/"
          className="inline-flex min-h-10 items-center gap-1.5 justify-self-end text-sm font-semibold text-ink hover:text-link"
        >
          <ArrowLeft aria-hidden="true" className="size-4" />
          {t('nav.store')}
        </Link>
      </header>
      <PageContent className="mx-auto max-w-[1440px] px-4 pb-16 md:px-16">
        <div className="grid overflow-hidden rounded-showcase bg-surface lg:min-h-[690px] lg:grid-cols-2">
          <aside className="hidden flex-col bg-forest text-paper lg:flex">
            <img
              src={apiary660}
              srcSet={`${apiary660} 660w, ${apiary1146} 1146w`}
              sizes="(min-width: 1440px) 660px, 50vw"
              width={660}
              height={442}
              alt=""
              // Hidden on narrow screens, which then do not download it.
              loading="lazy"
              className="aspect-[660/442] w-full object-cover"
            />
            <div className="flex flex-1 flex-col gap-3 px-9 py-10">
              <p className="text-label font-semibold tracking-[0.14em] text-honey uppercase">
                {t('layout.showcase.eyebrow')}
              </p>
              <p className="font-heading text-[3.25rem] leading-[1.04] tracking-[-0.02em]">
                {t('layout.showcase.title')}
              </p>
              <p className="text-body text-paper/90">{t('layout.showcase.text')}</p>
            </div>
          </aside>
          <div className="flex items-center justify-center px-6 py-12 sm:px-12 lg:px-16">
            <div className="w-full max-w-[460px]">
              <Outlet />
            </div>
          </div>
        </div>
      </PageContent>
    </div>
  );
}
