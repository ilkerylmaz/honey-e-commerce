import { Search } from 'lucide-react';
import type { FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { UserStatus } from '@/shared/api/generated/model';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { NativeSelect } from '@/shared/ui/native-select';
import type { UserFilters } from '../lib/filters';
import { roleName, ROLES } from '../lib/roles';

const STATUSES = Object.values(UserStatus);

type UserFilterBarProps = {
  filters: UserFilters;
  /** Address bar names and values; '' takes a filter out. */
  onChange: (changes: Record<string, string>) => void;
};

/** Search by name or e-mail, state and role. */
export function UserFilterBar({ filters, onChange }: UserFilterBarProps) {
  const { t } = useTranslation();

  const onSearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const value = new FormData(event.currentTarget).get('q');
    onChange({ q: typeof value === 'string' ? value.trim() : '' });
  };

  return (
    <section
      aria-label={t('adminUsers.list.filters')}
      className="grid gap-4 rounded-card border border-line bg-surface p-4 sm:grid-cols-2 md:p-5 xl:grid-cols-[minmax(0,2fr)_minmax(0,1fr)_minmax(0,1fr)] xl:items-end"
    >
      <form
        className="flex items-end gap-2 sm:col-span-2 xl:col-span-1"
        role="search"
        onSubmit={onSearch}
      >
        <FormField className="flex-1" label={t('adminUsers.list.searchLabel')}>
          {(control) => (
            <Input
              {...control}
              key={filters.q}
              name="q"
              type="search"
              defaultValue={filters.q}
              minLength={2}
              maxLength={100}
              placeholder={t('adminUsers.list.searchPlaceholder')}
            />
          )}
        </FormField>
        <Button type="submit" variant="outline" className="h-12">
          <Search aria-hidden="true" data-icon="inline-start" />
          {t('adminUsers.list.search')}
        </Button>
      </form>
      <FormField label={t('adminUsers.list.status')}>
        {(control) => (
          <NativeSelect
            {...control}
            value={filters.status}
            onChange={(event) => onChange({ status: event.target.value })}
          >
            <option value="">{t('adminUsers.list.anyStatus')}</option>
            {STATUSES.map((status) => (
              <option key={status} value={status}>
                {t(`adminUsers.status.${status}`)}
              </option>
            ))}
          </NativeSelect>
        )}
      </FormField>
      <FormField label={t('adminUsers.list.role')}>
        {(control) => (
          <NativeSelect
            {...control}
            value={filters.role}
            onChange={(event) => onChange({ role: event.target.value })}
          >
            <option value="">{t('adminUsers.list.anyRole')}</option>
            {ROLES.map((role) => (
              <option key={role} value={role}>
                {roleName(t, role)}
              </option>
            ))}
          </NativeSelect>
        )}
      </FormField>
    </section>
  );
}
