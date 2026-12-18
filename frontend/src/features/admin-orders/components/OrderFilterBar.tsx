import { Search } from 'lucide-react';
import { type FormEvent, useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { OrderStatus } from '@/shared/api/generated/model';
import { Button } from '@/shared/ui/button';
import { Checkbox } from '@/shared/ui/checkbox';
import { type FieldControlProps, FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { Label } from '@/shared/ui/label';
import { NativeSelect } from '@/shared/ui/native-select';
import { isDay, type OrderFilters } from '../lib/filters';

const STATUSES = Object.values(OrderStatus);

type OrderFilterBarProps = {
  filters: OrderFilters;
  /** Address bar names and values; '' takes a filter out. */
  onChange: (changes: Record<string, string>) => void;
};

/** Search by number or recipient, state, days and open refunds. */
export function OrderFilterBar({ filters, onChange }: OrderFilterBarProps) {
  const { t } = useTranslation();
  const refundId = useId();

  const onSearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const value = new FormData(event.currentTarget).get('q');
    onChange({ q: typeof value === 'string' ? value.trim() : '' });
  };

  return (
    <section
      aria-label={t('adminOrders.list.filters')}
      className="grid gap-4 rounded-card border border-line bg-surface p-4 sm:grid-cols-2 md:p-5 xl:grid-cols-[minmax(0,2fr)_minmax(0,1.4fr)_minmax(0,1fr)_minmax(0,1fr)] xl:items-end"
    >
      <form
        className="flex items-end gap-2 sm:col-span-2 xl:col-span-1"
        role="search"
        onSubmit={onSearch}
      >
        <FormField className="flex-1" label={t('adminOrders.list.searchLabel')}>
          {(control) => (
            <Input
              {...control}
              key={filters.q}
              name="q"
              type="search"
              defaultValue={filters.q}
              minLength={2}
              maxLength={100}
              placeholder={t('adminOrders.list.searchPlaceholder')}
            />
          )}
        </FormField>
        <Button type="submit" variant="outline" className="h-12">
          <Search aria-hidden="true" data-icon="inline-start" />
          {t('adminOrders.list.search')}
        </Button>
      </form>
      <FormField className="sm:col-span-2 xl:col-span-1" label={t('adminOrders.list.status')}>
        {(control) => (
          <NativeSelect
            {...control}
            value={filters.status}
            onChange={(event) => onChange({ status: event.target.value })}
          >
            <option value="">{t('adminOrders.list.anyStatus')}</option>
            {STATUSES.map((status) => (
              <option key={status} value={status}>
                {t(`order.status.${status}`)}
              </option>
            ))}
          </NativeSelect>
        )}
      </FormField>
      <FormField label={t('adminOrders.list.from')}>
        {(control) => (
          <DayInput
            {...control}
            value={filters.from}
            max={filters.to}
            onDay={(from) => onChange({ from })}
          />
        )}
      </FormField>
      <FormField label={t('adminOrders.list.to')}>
        {(control) => (
          <DayInput
            {...control}
            value={filters.to}
            min={filters.from}
            onDay={(to) => onChange({ to })}
          />
        )}
      </FormField>
      <div className="flex min-h-11 items-center gap-3 sm:col-span-2 xl:col-span-4">
        <Checkbox
          id={refundId}
          checked={filters.refundOpen}
          onCheckedChange={(checked) => onChange({ refund: checked === true ? 'open' : '' })}
        />
        <Label htmlFor={refundId}>{t('adminOrders.list.refundOpenOnly')}</Label>
      </div>
    </section>
  );
}

type DayInputProps = FieldControlProps & {
  value: string;
  min?: string;
  max?: string;
  onDay: (day: string) => void;
};

/** Reports whole days only: while a year is typed, the browser already offers dates like 0202. */
function DayInput({ value, min, max, onDay, ...control }: DayInputProps) {
  const [draft, setDraft] = useState(value);
  const [shown, setShown] = useState(value);
  // The filter changed elsewhere, such as by "back" or "clear".
  if (shown !== value) {
    setShown(value);
    setDraft(value);
  }

  return (
    <Input
      {...control}
      type="date"
      value={draft}
      min={min || undefined}
      max={max || undefined}
      onChange={(event) => {
        const day = event.target.value;
        setDraft(day);
        if (day !== value && (day === '' || isDay(day))) {
          onDay(day);
        }
      }}
    />
  );
}
