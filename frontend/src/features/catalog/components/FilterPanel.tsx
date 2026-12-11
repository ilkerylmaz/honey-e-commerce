import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import type { ProductFiltersResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { weightLabel } from '@/shared/lib/variant-label';
import { Button } from '@/shared/ui/button';
import { Checkbox } from '@/shared/ui/checkbox';
import { Skeleton } from '@/shared/ui/skeleton';
import {
  FILTER_KEYS,
  type FilterKey,
  type FilterValue,
  hasActiveFilters,
  type ListingFilters,
} from '../lib/listing-params';

type FilterPanelProps = {
  options: ProductFiltersResponse | undefined;
  filters: ListingFilters;
  onToggle: (key: FilterKey, value: FilterValue) => void;
  onClear: () => void;
  /** Set when the filter values could not be loaded. */
  error?: unknown;
  onRetry?: () => void;
};

const OPTION_KEYS: Record<FilterKey, keyof ProductFiltersResponse> = {
  type: 'types',
  weight: 'weights',
  packaging: 'packagings',
  origin: 'origins',
  harvestYear: 'harvestYears',
};

/**
 * The list filters (spec F2 §9 "Liste"): one group of checkboxes per filter, with the values the
 * API reports for the scope. A picked value stays listed even when it is no longer offered, so it
 * can be unticked.
 */
export function FilterPanel({
  options,
  filters,
  onToggle,
  onClear,
  error,
  onRetry,
}: FilterPanelProps) {
  const { t } = useTranslation();
  const failureMessage = useFailureMessage();
  const id = useId();

  if (!options && error) {
    return (
      <div role="alert" className="flex flex-col items-start gap-2 text-sm">
        <p className="font-semibold text-danger">{t('catalog.listing.filtersFailed')}</p>
        <p className="text-muted-foreground">{failureMessage(error)}</p>
        {onRetry && (
          <Button variant="outline" onClick={onRetry}>
            {t('common.retry')}
          </Button>
        )}
      </div>
    );
  }

  if (!options) {
    return (
      <div className="flex flex-col gap-3" aria-hidden="true">
        <Skeleton className="h-5 w-1/2" />
        <Skeleton className="h-5 w-3/4" />
        <Skeleton className="h-5 w-2/3" />
      </div>
    );
  }

  const label = (key: FilterKey, value: FilterValue): string => {
    switch (key) {
      case 'type':
        return t(`product.type.${value as (typeof filters.type)[number]}`);
      case 'packaging':
        return t(`product.packaging.${value as (typeof filters.packaging)[number]}`);
      case 'weight':
        return weightLabel(value as number, t);
      default:
        return String(value);
    }
  };

  const groups = FILTER_KEYS.map((key) => {
    const offered = options[OPTION_KEYS[key]] as FilterValue[];
    const picked = filters[key] as FilterValue[];
    const values = [...offered, ...picked.filter((value) => !offered.includes(value))];
    return { key, values, picked };
    // A single product type is no choice, but a picked value is always shown so it can be unticked.
  }).filter(
    ({ key, values, picked }) => picked.length > 0 || values.length > (key === 'type' ? 1 : 0),
  );

  return (
    <div className="flex flex-col gap-6">
      {groups.map(({ key, values, picked }) => (
        <fieldset key={key} className="flex flex-col gap-3">
          <legend className="mb-3 text-sm font-semibold text-ink">
            {t(`catalog.listing.groups.${key}`)}
          </legend>
          {values.map((value) => {
            const inputId = `${id}-${key}-${value}`;
            return (
              <div key={String(value)} className="flex items-center gap-3">
                <Checkbox
                  id={inputId}
                  checked={picked.includes(value)}
                  onCheckedChange={() => onToggle(key, value)}
                />
                <label htmlFor={inputId} className="cursor-pointer text-body text-ink">
                  {label(key, value)}
                </label>
              </div>
            );
          })}
        </fieldset>
      ))}
      {groups.length === 0 && (
        <p className="text-sm text-muted-foreground">{t('catalog.listing.noFilters')}</p>
      )}
      {hasActiveFilters(filters) && (
        <Button variant="outline" className="self-start" onClick={onClear}>
          {t('catalog.listing.clearFilters')}
        </Button>
      )}
    </div>
  );
}
