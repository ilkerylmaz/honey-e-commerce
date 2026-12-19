import { ArrowUpRight } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import hero1280 from '@/assets/brand/hero-1280.webp';
import hero640 from '@/assets/brand/hero-640.webp';
import story1100 from '@/assets/brand/story-1100.webp';
import story550 from '@/assets/brand/story-550.webp';
import { useListCategories } from '@/shared/api/generated/endpoints/catalog/catalog';
import type { CategoryResponse } from '@/shared/api/generated/model';
import { useFreeShipping } from '@/shared/shipping/use-free-shipping';
import { Skeleton } from '@/shared/ui/skeleton';
import { FeaturedProducts } from '../components/FeaturedProducts';
import { LoadError } from '@/shared/ui/load-error';
import { categoryImage } from '../lib/category-images';
import { categoryPath } from '../use-category-links';

const FEATURED_ID = 'kovan-seckisi';

/**
 * `/`: the storefront home (Figma "Ana sayfa"): hero, shopping notes, category cards, the
 * featured products by category and the brand story.
 */
export function HomePage() {
  const { t } = useTranslation();
  const categories = useListCategories();

  return (
    <div className="flex flex-col gap-6">
      <title>{`${t('app.name')} · ${t('layout.tagline')}`}</title>
      <Hero />
      <TrustStrip />

      <section aria-labelledby="home-categories" className="flex flex-col gap-5 pt-10">
        <SectionHeading
          id="home-categories"
          eyebrow={t('catalog.home.categories.eyebrow')}
          title={t('catalog.home.categories.title')}
        />
        {categories.isPending ? (
          <div className="grid gap-4 md:grid-cols-2" aria-hidden="true">
            <Skeleton className="h-44 rounded-card" />
            <Skeleton className="h-44 rounded-card" />
          </div>
        ) : categories.isError ? (
          <LoadError
            title={t('catalog.home.categories.loadFailed')}
            error={categories.error}
            onRetry={() => void categories.refetch()}
          />
        ) : (
          <ul className="grid gap-4 md:grid-cols-2">
            {categories.data.map((category, index) => (
              <li key={category.id}>
                <CategoryCard category={category} tone={index % 2 === 0 ? 'cream' : 'sage'} />
              </li>
            ))}
          </ul>
        )}
      </section>

      <section
        id={FEATURED_ID}
        aria-labelledby="home-featured"
        className="flex scroll-mt-6 flex-col gap-5 pt-12 pb-6"
      >
        <SectionHeading
          id="home-featured"
          eyebrow={t('catalog.home.featured.eyebrow')}
          title={t('catalog.home.featured.title')}
        />
        <FeaturedProducts categories={categories.data ?? []} />
      </section>

      <Story />
    </div>
  );
}

function Hero() {
  const { t } = useTranslation();
  return (
    <section className="grid overflow-hidden rounded-showcase bg-honey lg:grid-cols-[minmax(0,1fr)_minmax(0,680px)]">
      <div className="flex flex-col items-start justify-center gap-6 bg-cream p-6 sm:p-10 lg:p-12">
        <p className="eyebrow">{t('catalog.home.hero.eyebrow')}</p>
        <h1 className="text-[3.5rem] leading-[1.04] tracking-[-0.03em] text-ink sm:text-page xl:text-display">
          <span className="block">{t('catalog.home.hero.titleLine1')}</span>{' '}
          <span className="block text-link italic">{t('catalog.home.hero.titleLine2')}</span>
        </h1>
        <p className="max-w-xl text-[1.0625rem] text-muted-foreground">
          {t('catalog.home.hero.text')}
        </p>
        <a
          href={`#${FEATURED_ID}`}
          className="inline-flex min-h-12 items-center gap-2 rounded-control bg-honey px-5 text-control font-semibold text-ink hover:brightness-95"
        >
          {t('catalog.home.hero.cta')}
          <ArrowUpRight aria-hidden="true" className="size-4" />
        </a>
      </div>
      <img
        src={hero640}
        srcSet={`${hero640} 640w, ${hero1280} 1280w`}
        sizes="(min-width: 1024px) 680px, 100vw"
        width={1280}
        height={1024}
        alt=""
        className="aspect-[4/3] size-full object-cover lg:aspect-auto lg:min-h-[526px]"
      />
    </section>
  );
}

function TrustStrip() {
  const { t } = useTranslation();
  const freeShipping = useFreeShipping();
  const items = [
    [t('catalog.home.trust.originTitle'), t('catalog.home.trust.originText')],
    [t('catalog.home.trust.selectionTitle'), t('catalog.home.trust.selectionText')],
    ...(freeShipping.orders ? [[t('catalog.home.trust.shippingTitle'), freeShipping.orders]] : []),
  ];
  return (
    <section aria-label={t('catalog.home.trust.label')}>
      <ol className="grid rounded-[16px] border border-line bg-surface md:auto-cols-fr md:grid-flow-col">
        {items.map(([title, text], index) => (
          <li key={title} className="flex items-center gap-4 p-[18px]">
            <span
              aria-hidden="true"
              className="text-label font-semibold tracking-[0.12em] text-link"
            >
              {String(index + 1).padStart(2, '0')}
            </span>
            <span className="flex flex-col gap-0.5">
              <span className="text-control font-semibold text-ink">{title}</span>
              <span className="text-[0.8125rem] text-muted-foreground">{text}</span>
            </span>
          </li>
        ))}
      </ol>
    </section>
  );
}

function SectionHeading({ id, eyebrow, title }: { id: string; eyebrow: string; title: string }) {
  return (
    <div className="flex flex-col gap-5">
      <p className="eyebrow">{eyebrow}</p>
      <h2
        id={id}
        className="text-[2.5rem] leading-[1.04] tracking-[-0.03em] text-ink md:text-[3.25rem]"
      >
        {title}
      </h2>
    </div>
  );
}

function CategoryCard({ category, tone }: { category: CategoryResponse; tone: 'cream' | 'sage' }) {
  const { t } = useTranslation();
  const image = categoryImage(category.slug);
  return (
    <Link
      to={categoryPath(category.slug)}
      className={`group grid h-full overflow-hidden rounded-card sm:grid-cols-[minmax(0,1fr)_minmax(0,286px)] ${tone === 'cream' ? 'bg-cream' : 'bg-sage'}`}
    >
      <span className="flex flex-col items-start gap-2 p-6 md:p-7">
        <span className="font-heading text-[2.125rem] leading-[1.04] tracking-[-0.03em] text-ink">
          {category.name}
        </span>
        {category.description && (
          <span className="text-control text-muted-foreground">{category.description}</span>
        )}
        <span className="mt-1 inline-flex items-center gap-1.5 text-sm font-semibold text-link group-hover:underline group-hover:underline-offset-4">
          {t('catalog.home.categories.cta')}
          <ArrowUpRight aria-hidden="true" className="size-4" />
        </span>
      </span>
      <img
        src={image.src}
        srcSet={image.srcSet}
        sizes="(min-width: 768px) 286px, 100vw"
        width={image.width}
        height={image.height}
        alt=""
        loading="lazy"
        className="aspect-[5/3] size-full object-cover sm:aspect-auto sm:min-h-[172px]"
      />
    </Link>
  );
}

function Story() {
  const { t } = useTranslation();
  return (
    <section
      aria-labelledby="home-story"
      className="mb-2 grid overflow-hidden rounded-card bg-forest text-surface lg:grid-cols-[minmax(0,1fr)_minmax(0,525px)]"
    >
      <div className="flex flex-col gap-3 p-6 sm:p-9">
        <p className="text-label font-semibold tracking-[0.14em] text-honey uppercase">
          {t('catalog.home.story.eyebrow')}
        </p>
        <h2
          id="home-story"
          className="text-[2rem] leading-[1.04] tracking-[-0.03em] md:text-[2.375rem]"
        >
          {t('catalog.home.story.title')}
        </h2>
        <p className="text-control">{t('catalog.home.story.text')}</p>
      </div>
      <img
        src={story550}
        srcSet={`${story550} 550w, ${story1100} 1100w`}
        sizes="(min-width: 1024px) 525px, 100vw"
        width={1100}
        height={471}
        alt=""
        loading="lazy"
        className="aspect-[7/3] size-full object-cover lg:aspect-auto lg:min-h-[224px]"
      />
    </section>
  );
}
