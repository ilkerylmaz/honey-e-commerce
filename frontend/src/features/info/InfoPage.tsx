import type { ReactNode } from 'react';
import { Trans, useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { trInfo } from '@/i18n/info';

export type InfoPageName = keyof typeof trInfo.info;

/** Texts no lawyer has seen yet; they say so, like the sales contract. */
const DRAFTS: readonly InfoPageName[] = ['returns', 'privacyNotice'];

/** `children` comes from `Trans`. */
function TextLink({ to, children }: { to: string; children?: ReactNode }) {
  return (
    <Link className="link-text" to={to}>
      {children}
    </Link>
  );
}

/** The tags a text may use. */
const TAGS = {
  contact: <TextLink to="/iletisim" />,
  faq: <TextLink to="/sss" />,
  returns: <TextLink to="/iade-kosullari" />,
  sale: <TextLink to="/mesafeli-satis" />,
  orders: <TextLink to="/hesabim/siparisler" />,
  profile: <TextLink to="/hesabim" />,
  security: <TextLink to="/hesabim/guvenlik" />,
  // Not a mailto link: the address is made up and nobody would get the mail.
  address: <strong className="font-semibold break-words text-ink" />,
};

/** One information page: its title, a lead and the sections, in the order of tr-info.json. */
export function InfoPage({ name }: { name: InfoPageName }) {
  const { t } = useTranslation();

  return (
    <article className="flex max-w-3xl flex-col gap-8">
      <title>{`${t(`pages.${name}.title`)} · ${t('app.name')}`}</title>
      <div className="flex flex-col gap-3">
        <h1 className="text-section text-ink lg:text-page">{t(`pages.${name}.title`)}</h1>
        <p className="text-body text-muted-foreground">{t(`info.${name}.lead`)}</p>
      </div>
      {DRAFTS.includes(name) && (
        <p className="rounded-control bg-cream px-4 py-3 text-sm font-semibold text-ink">
          {t('legal.draft')}
        </p>
      )}
      {Object.keys(trInfo.info[name].sections).map((section) => {
        // Every page has its own sections; TypeScript cannot see that this one belongs to `name`.
        const key = `info.${name}.sections.${section}` as 'info.about.sections.shop';
        return (
          <section key={section} className="flex flex-col gap-2">
            <h2 className="font-sans text-lg font-semibold text-ink">{t(`${key}.title`)}</h2>
            <p className="text-body text-muted-foreground">
              <Trans t={t} i18nKey={`${key}.text`} components={TAGS} />
            </p>
          </section>
        );
      })}
    </article>
  );
}
