import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import Markdown, { type Components } from 'react-markdown';

function ExternalLink({
  href,
  title,
  children,
}: {
  href?: string;
  title?: string;
  children?: ReactNode;
}) {
  const { t } = useTranslation();
  return (
    <a href={href} title={title} target="_blank" rel="noopener noreferrer" className="link-text">
      {children}
      <span className="sr-only"> {t('catalog.product.opensInNewTab')}</span>
    </a>
  );
}

/** Markdown images would load whatever URL the text names. */
const DISALLOWED = ['img'];

/**
 * Headings start one level below the page's own (h2 "Ürün hakkında"), so the description cannot
 * add a second h1.
 */
const components: Components = {
  h1: ({ children }) => <h3 className="font-sans text-lg font-semibold">{children}</h3>,
  h2: ({ children }) => <h3 className="font-sans text-lg font-semibold">{children}</h3>,
  h3: ({ children }) => <h4 className="font-semibold">{children}</h4>,
  h4: ({ children }) => <h4 className="font-semibold">{children}</h4>,
  h5: ({ children }) => <h4 className="font-semibold">{children}</h4>,
  h6: ({ children }) => <h4 className="font-semibold">{children}</h4>,
  a: ({ href, title, children }) => (
    <ExternalLink href={href} title={title}>
      {children}
    </ExternalLink>
  ),
  ul: ({ children }) => <ul className="list-disc pl-6">{children}</ul>,
  ol: ({ children }) => <ol className="list-decimal pl-6">{children}</ol>,
};

/**
 * The product description, written by the admin in markdown. Raw HTML is never rendered
 * (`skipHtml`, no rehype-raw; spec F2 §6.1 "Markdown") and react-markdown drops unsafe link
 * protocols such as `javascript:`. Images are dropped too, so the text cannot load third-party
 * pictures (tracking pixels); product photos belong in the gallery.
 */
export function ProductDescription({ source }: { source: string }) {
  return (
    <div className="flex max-w-3xl flex-col gap-4 text-body text-ink">
      <Markdown skipHtml disallowedElements={DISALLOWED} unwrapDisallowed components={components}>
        {source}
      </Markdown>
    </div>
  );
}
