import type { FieldError, UseFormRegisterReturn } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { Packaging } from '@/shared/api/generated/model';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { NativeSelect } from '@/shared/ui/native-select';
import { useFieldMessage } from '../lib/form-errors';
import type { VariantFieldName } from '../lib/variants';

export type VariantFieldBinding = { register: UseFormRegisterReturn; error?: FieldError };

type VariantFieldsProps = {
  /** The binding of each field, or null for a field the form does not have (stock on edit). */
  field: (name: VariantFieldName) => VariantFieldBinding | null;
};

/**
 * The size, packaging, price and stock inputs of one variant (spec F2 §6.2), shared by the
 * new-product form, the add-variant form and the rows of saved variants.
 */
export function VariantFields({ field }: VariantFieldsProps) {
  const { t } = useTranslation();
  const fieldMessage = useFieldMessage();

  const text = (
    name: VariantFieldName,
    label: string,
    options: {
      hint?: string;
      inputMode?: 'numeric' | 'decimal';
      placeholder?: string;
      maxLength?: number;
    } = {},
  ) => {
    const binding = field(name);
    if (!binding) {
      return null;
    }
    return (
      <FormField label={label} hint={options.hint} error={fieldMessage(binding.error)}>
        {(control) => (
          <Input
            {...control}
            {...binding.register}
            inputMode={options.inputMode}
            placeholder={options.placeholder}
            maxLength={options.maxLength}
            autoComplete="off"
          />
        )}
      </FormField>
    );
  };

  const packaging = field('packaging');

  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
      {text('sku', t('adminCatalog.variants.sku'), {
        hint: t('adminCatalog.variants.skuHint'),
        maxLength: 64,
      })}
      {text('weightGrams', t('adminCatalog.variants.weightGrams'), { inputMode: 'numeric' })}
      {text('volumeMl', t('adminCatalog.variants.volumeMl'), { inputMode: 'numeric' })}
      {packaging && (
        <FormField
          label={t('adminCatalog.variants.packaging')}
          error={fieldMessage(packaging.error)}
        >
          {(control) => (
            <NativeSelect {...control} {...packaging.register}>
              <option value="">{t('adminCatalog.variants.packagingNone')}</option>
              {Object.values(Packaging).map((option) => (
                <option key={option} value={option}>
                  {t(`product.packaging.${option}`)}
                </option>
              ))}
            </NativeSelect>
          )}
        </FormField>
      )}
      {text('price', t('adminCatalog.variants.price'), {
        inputMode: 'decimal',
        placeholder: t('adminCatalog.variants.pricePlaceholder'),
      })}
      {text('compareAtPrice', t('adminCatalog.variants.compareAtPrice'), {
        inputMode: 'decimal',
        hint: t('adminCatalog.variants.compareAtPriceHint'),
      })}
      {text('stockQuantity', t('adminCatalog.variants.stockQuantity'), { inputMode: 'numeric' })}
      {text('lowStockThreshold', t('adminCatalog.variants.lowStockThreshold'), {
        inputMode: 'numeric',
      })}
    </div>
  );
}
