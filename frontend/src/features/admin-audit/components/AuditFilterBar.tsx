import { useTranslation } from 'react-i18next';
import { DayInput } from '@/shared/admin/DayInput';
import { FormField } from '@/shared/ui/form-field';
import { NativeSelect } from '@/shared/ui/native-select';
import type { AuditFilters } from '../lib/filters';
import {
  ACTION_GROUPS,
  actionName,
  ENTITY_TYPES,
  entityTypeName,
  isKnownAction,
  isKnownEntityType,
} from '../lib/names';

type AuditFilterBarProps = {
  filters: AuditFilters;
  /** Address bar names and values; '' takes a filter out. */
  onChange: (changes: Record<string, string>) => void;
};

/** Kind of entity, kind of action and days. The admin and the entity are picked in the list. */
export function AuditFilterBar({ filters, onChange }: AuditFilterBarProps) {
  const { t } = useTranslation();

  return (
    <section
      aria-label={t('adminAudit.filters')}
      className="grid gap-4 rounded-card border border-line bg-surface p-4 sm:grid-cols-2 md:p-5 xl:grid-cols-[minmax(0,1fr)_minmax(0,1.6fr)_minmax(0,1fr)_minmax(0,1fr)]"
    >
      <FormField label={t('adminAudit.entityTypeLabel')}>
        {(control) => (
          <NativeSelect
            {...control}
            value={filters.type}
            // An entity and an action have one type only: with another one the list would be empty.
            onChange={(event) => onChange({ type: event.target.value, entity: '', action: '' })}
          >
            <option value="">{t('adminAudit.anyEntityType')}</option>
            {ENTITY_TYPES.map((type) => (
              <option key={type} value={type}>
                {entityTypeName(t, type)}
              </option>
            ))}
            {filters.type && !isKnownEntityType(filters.type) && (
              <option value={filters.type}>{filters.type}</option>
            )}
          </NativeSelect>
        )}
      </FormField>
      <FormField label={t('adminAudit.actionLabel')}>
        {(control) => (
          <NativeSelect
            {...control}
            value={filters.action}
            onChange={(event) => onChange({ action: event.target.value })}
          >
            <option value="">{t('adminAudit.anyAction')}</option>
            {ACTION_GROUPS.filter(
              (group) =>
                !filters.type ||
                group.entityType === filters.type ||
                group.actions.some((action) => action === filters.action),
            ).map((group) => (
              <optgroup key={group.entityType} label={entityTypeName(t, group.entityType)}>
                {group.actions.map((action) => (
                  <option key={action} value={action}>
                    {actionName(t, action)}
                  </option>
                ))}
              </optgroup>
            ))}
            {filters.action && !isKnownAction(filters.action) && (
              <option value={filters.action}>{filters.action}</option>
            )}
          </NativeSelect>
        )}
      </FormField>
      <FormField label={t('adminAudit.from')}>
        {(control) => (
          <DayInput
            {...control}
            value={filters.from}
            max={filters.to}
            onDay={(from) => onChange({ from })}
          />
        )}
      </FormField>
      <FormField label={t('adminAudit.to')}>
        {(control) => (
          <DayInput
            {...control}
            value={filters.to}
            min={filters.from}
            onDay={(to) => onChange({ to })}
          />
        )}
      </FormField>
    </section>
  );
}
