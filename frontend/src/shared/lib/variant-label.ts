import type { TFunction } from 'i18next';
import type { Packaging } from '@/shared/api/generated/model';

const number = new Intl.NumberFormat('tr-TR', { maximumFractionDigits: 2 });

/** The size and packaging fields every variant shape (storefront and admin) has. */
export interface VariantSize {
  weightGrams?: number | null;
  volumeMl?: number | null;
  packaging?: Packaging | null;
}

/** `250 g`, `1 kg`, `1,5 kg`. */
export function weightLabel(grams: number, t: TFunction): string {
  return grams >= 1000
    ? t('product.unit.kilograms', { value: number.format(grams / 1000) })
    : t('product.unit.grams', { value: number.format(grams) });
}

/**
 * A variant's label (spec F2 §3 "Plan'dan sapmalar": no label column, the client builds it), e.g.
 * `250 g · Cam`, `20 ml`, `1 kg · 250 ml · Teneke`.
 */
export function variantLabel(variant: VariantSize, t: TFunction): string {
  const parts: string[] = [];
  if (variant.weightGrams != null) {
    parts.push(weightLabel(variant.weightGrams, t));
  }
  if (variant.volumeMl != null) {
    parts.push(t('product.unit.milliliters', { value: number.format(variant.volumeMl) }));
  }
  if (variant.packaging != null) {
    parts.push(t(`product.packaging.${variant.packaging}`));
  }
  return parts.join(' · ');
}
