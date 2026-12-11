import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import type { VariantResponse } from '@/shared/api/generated/model';
import { cn } from '@/shared/lib/utils';
import { variantLabel } from '@/shared/lib/variant-label';

type VariantSelectorProps = {
  variants: VariantResponse[];
  value: string;
  onChange: (variantId: string) => void;
};

/**
 * Size and packaging choice (spec F2 §9 "Detay"): native radio buttons, so arrow keys move
 * between options. A sold-out variant can still be picked to see its price.
 */
export function VariantSelector({ variants, value, onChange }: VariantSelectorProps) {
  const { t } = useTranslation();
  const name = useId();

  return (
    <fieldset className="flex flex-col gap-3">
      <legend className="mb-3 text-sm font-semibold text-ink">
        {t('catalog.product.variant')}
      </legend>
      <div className="flex flex-wrap gap-2">
        {variants.map((variant) => {
          const soldOut = variant.stockStatus === 'OUT_OF_STOCK';
          return (
            <label
              key={variant.id}
              className={cn(
                'relative flex min-h-12 cursor-pointer flex-col justify-center rounded-control border border-line bg-surface px-4 py-2 text-control font-semibold text-ink',
                'hover:border-control has-checked:border-honey has-checked:bg-honey',
                'has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-focus',
              )}
            >
              <input
                type="radio"
                name={name}
                value={variant.id}
                checked={variant.id === value}
                onChange={() => onChange(variant.id)}
                className="sr-only"
              />
              <span>{variantLabel(variant, t)}</span>
              {soldOut && (
                <span className="text-xs font-normal text-muted-foreground">
                  {t('product.stockStatus.OUT_OF_STOCK')}
                </span>
              )}
            </label>
          );
        })}
      </div>
    </fieldset>
  );
}
