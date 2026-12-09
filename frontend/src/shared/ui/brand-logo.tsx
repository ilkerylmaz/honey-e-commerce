import { useTranslation } from 'react-i18next';
import logoMarkUrl from '@/assets/brand/logo-mark.svg';
import { cn } from '@/shared/lib/utils';

type BrandLogoProps = {
  className?: string;
  /** Colour classes of the hexagon mark; it is drawn with `currentColor`. */
  markClassName?: string;
};

/** The hexagon mark and the "kovan" wordmark set in Fraunces. */
export function BrandLogo({ className, markClassName = 'text-link' }: BrandLogoProps) {
  const { t } = useTranslation();

  return (
    <span className={cn('inline-flex items-center gap-2.5', className)}>
      <span
        aria-hidden="true"
        className={cn('inline-block size-[30px] bg-current', markClassName)}
        style={{
          mask: `url("${logoMarkUrl}") center / contain no-repeat`,
          WebkitMask: `url("${logoMarkUrl}") center / contain no-repeat`,
        }}
      />
      <span className="font-heading text-[2.5rem] leading-none tracking-[-0.02em]">
        {t('app.wordmark')}
      </span>
    </span>
  );
}
