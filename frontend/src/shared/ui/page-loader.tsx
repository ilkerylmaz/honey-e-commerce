import { useTranslation } from 'react-i18next';
import hive from '@/assets/brand/hive-loader.svg';

/**
 * Stands in for a whole page that cannot be shown yet (Figma "Bal dolan yükleyici"): a hive that fills
 * with honey. For a part of a page use LoadingScreen or a skeleton.
 *
 * The scene and its motion are in the file, not here: the main bundle has no room for them, and
 * index.html fetches the file early.
 */
export function PageLoader() {
  const { t } = useTranslation();

  return (
    <div
      role="status"
      className="flex min-h-svh items-center justify-center in-[main]:min-h-[70svh]"
    >
      <span className="sr-only">{t('common.loading')}</span>
      <picture>
        <source media="(prefers-reduced-motion: no-preference)" srcSet={`${hive}#moving`} />
        {/* The hive is 266, 336 or 364 px wide; the file has 40/364 of that around it for the glow. */}
        <img
          src={hive}
          alt=""
          className="size-[calc(266px*444/364)] max-w-none md:size-[calc(336px*444/364)] lg:size-[444px]"
        />
      </picture>
    </div>
  );
}
