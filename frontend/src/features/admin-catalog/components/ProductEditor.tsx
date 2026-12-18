import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { Info, Plus, Trash2 } from 'lucide-react';
import { useId, useState } from 'react';
import {
  Controller,
  type FieldErrors,
  type Path,
  useFieldArray,
  useForm,
  useWatch,
} from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { fieldErrorKey } from '@/shared/api/field-errors';
import {
  getAdminGetProductQueryKey,
  getAdminListProductsQueryKey,
  useAdminCreateProduct,
  useAdminListCategories,
  useAdminUpdateProduct,
} from '@/shared/api/generated/endpoints/admin-catalog/admin-catalog';
import {
  type AdminProductResponse,
  type ProductTranslationRequest,
  ProductType,
} from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { Button } from '@/shared/ui/button';
import { Checkbox } from '@/shared/ui/checkbox';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { Label } from '@/shared/ui/label';
import { NativeSelect } from '@/shared/ui/native-select';
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/shared/ui/tabs';
import { Textarea } from '@/shared/ui/textarea';
import { applyServerFieldErrors, hasCode, isConflict, useFieldMessage } from '../lib/form-errors';
import { slugify } from '../lib/slug';
import { categoryTexts, LOCALE, optional, productTexts } from '../lib/translations';
import { toVariantCreate, VARIANT_FIELDS } from '../lib/variants';
import { CREATED_STATE, productEditPath } from '../paths';
import {
  emptyNewVariant,
  type ProductFormInput,
  type ProductFormOutput,
  productSchema,
  suggestedTaxRate,
  TAX_RATES,
} from '../schemas';
import { ImageManager } from './ImageManager';
import { TEXTAREA_CLASS } from './styles';
import { ErrorNotice, SuccessNotice } from '@/shared/ui/notice';
import { ConflictNotice } from './Notice';
import { VariantFields } from './VariantFields';
import { VariantsEditor } from './VariantsEditor';

export type ProductTab = 'general' | 'details' | 'variants' | 'images';

const GENERAL_FIELDS = [
  'name',
  'slug',
  'categoryId',
  'productType',
  'taxRate',
  'isFeatured',
  'shortDescription',
  'description',
] as const;
const DETAIL_FIELDS = ['originRegion', 'harvestYear', 'storageInfo', 'usageWarnings'] as const;
const VARIANT_PATH = new RegExp(`^variants\\.\\d+\\.(${VARIANT_FIELDS.join('|')})$`);

function isProductField(path: string): path is Path<ProductFormInput> {
  return (
    (GENERAL_FIELDS as readonly string[]).includes(path) ||
    (DETAIL_FIELDS as readonly string[]).includes(path) ||
    VARIANT_PATH.test(path)
  );
}

/** The tab that shows a field, so an error on a hidden tab is brought into view. */
function tabOf(path: string): ProductTab {
  if ((DETAIL_FIELDS as readonly string[]).includes(path)) {
    return 'details';
  }
  return path.startsWith('variants') ? 'variants' : 'general';
}

function firstErrorTab(errors: FieldErrors<ProductFormInput>): ProductTab | undefined {
  const fields = [...GENERAL_FIELDS, ...DETAIL_FIELDS, 'variants'] as const;
  const path = fields.find((name) => errors[name] !== undefined);
  return path ? tabOf(path) : undefined;
}

function toFormValues(product?: AdminProductResponse): ProductFormInput {
  const texts = product ? productTexts(product) : undefined;
  return {
    name: texts?.name ?? '',
    slug: texts?.slug ?? '',
    categoryId: product?.categoryId ?? '',
    productType: product?.productType ?? '',
    taxRate: TAX_RATES.find((rate) => rate === String(product?.taxRate)) ?? '',
    isFeatured: product?.isFeatured ?? false,
    shortDescription: texts?.shortDescription ?? '',
    description: texts?.description ?? '',
    originRegion: product?.originRegion ?? '',
    // An empty field arrives as null, not as a missing key.
    harvestYear: product?.harvestYear == null ? '' : String(product.harvestYear),
    storageInfo: texts?.storageInfo ?? '',
    usageWarnings: texts?.usageWarnings ?? '',
    variants: [],
  };
}

function toTranslation(values: ProductFormOutput): ProductTranslationRequest {
  return {
    slug: values.slug,
    name: values.name,
    shortDescription: optional(values.shortDescription),
    description: optional(values.description),
    usageWarnings: optional(values.usageWarnings),
    storageInfo: optional(values.storageInfo),
  };
}

type ProductEditorProps = {
  /** The saved product; without it the form creates one. */
  product?: AdminProductResponse;
  tab: ProductTab;
  onTabChange: (tab: ProductTab) => void;
  /** Reloads the product after a CONCURRENT_MODIFICATION. */
  onReload?: () => void;
  /**
   * The version the saved product was read at when this admin opened it (spec F2 §3
   * "Eşzamanlı düzenleme"). Not the cached product's: a background refetch could carry another
   * admin's newer version, and sending it with this form's values would overwrite their change.
   */
  version?: number;
  /** This form saved: the version the answer carries, for the next request. */
  onVersion?: (version: number) => void;
};

/**
 * The product form (spec F2 §9 "Admin ürün formu"). Genel and Ürün bilgisi are one form saved
 * with POST or PUT /products. On a new product the variants go with it; on a saved one the
 * Varyantlar and Görseller tabs save each change on its own.
 */
export function ProductEditor({
  product,
  tab,
  onTabChange,
  onReload,
  version,
  onVersion,
}: ProductEditorProps) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const fieldMessage = useFieldMessage();
  const categories = useAdminListCategories();
  const createProduct = useAdminCreateProduct();
  const updateProduct = useAdminUpdateProduct();
  const [formError, setFormError] = useState<string | null>(null);
  const [conflict, setConflict] = useState(false);
  const [saved, setSaved] = useState(false);
  const featuredId = useId();
  const editing = product !== undefined;
  /** Used when the page does not track the version itself: the one this form was filled from. */
  const [mountedVersion] = useState(product?.version);
  /* Spec F2 §3 "Slug": suggested from the name until the admin types one; never on a saved product. */
  const [slugTyped, setSlugTyped] = useState(editing);
  /* Spec F2 §3 "KDV": suggested by type until the admin picks a rate; never on a saved product. */
  const [taxPicked, setTaxPicked] = useState(editing);

  const form = useForm<ProductFormInput, unknown, ProductFormOutput>({
    resolver: zodResolver(productSchema),
    defaultValues: toFormValues(product),
  });
  const { errors, isSubmitting } = form.formState;
  const variants = useFieldArray({ control: form.control, name: 'variants' });
  const productType = useWatch({ control: form.control, name: 'productType' });

  const onSaved = async (result: AdminProductResponse) => {
    queryClient.setQueryData(getAdminGetProductQueryKey(result.id), result);
    await queryClient.invalidateQueries({ queryKey: getAdminListProductsQueryKey() });
  };

  const onSubmit = form.handleSubmit(
    async (values) => {
      setFormError(null);
      setConflict(false);
      setSaved(false);
      const common = {
        categoryId: values.categoryId,
        productType: values.productType,
        taxRate: values.taxRate,
        originRegion: optional(values.originRegion),
        harvestYear: values.harvestYear,
        isFeatured: values.isFeatured,
        translations: { [LOCALE]: toTranslation(values) },
      };
      try {
        if (product) {
          const updated = await updateProduct.mutateAsync({
            id: product.id,
            data: { ...common, version: version ?? mountedVersion ?? product.version },
          });
          onVersion?.(updated.version);
          form.reset(toFormValues(updated));
          setSaved(true);
          await onSaved(updated);
        } else {
          const created = await createProduct.mutateAsync({
            data: {
              ...common,
              variants: values.variants.map((variant, index) => toVariantCreate(variant, index)),
            },
          });
          await onSaved(created);
          await navigate(productEditPath(created.id), { state: CREATED_STATE });
        }
      } catch (failure) {
        showFailure(failure);
      }
    },
    (invalid) => {
      const target = firstErrorTab(invalid);
      if (target) {
        onTabChange(target);
      }
    },
  );

  const showFailure = (failure: unknown) => {
    if (isConflict(failure)) {
      setConflict(true);
      return;
    }
    if (hasCode(failure, 'PRODUCT_SLUG_TAKEN')) {
      form.setError('slug', { type: 'server', message: 'PRODUCT_SLUG_TAKEN' });
      onTabChange('general');
      return;
    }
    const { fields, unmatched } = applyServerFieldErrors(failure, isProductField, form.setError);
    const [first] = fields;
    if (first) {
      onTabChange(tabOf(first));
      return;
    }
    // SKU_TAKEN and VARIANT_DUPLICATE do not say which of the new variants clashed.
    if (hasCode(failure, 'SKU_TAKEN') || hasCode(failure, 'VARIANT_DUPLICATE')) {
      onTabChange('variants');
    }
    const [code] = unmatched;
    setFormError(code ? t(fieldErrorKey(code)) : failureMessage(failure));
  };

  const nameField = form.register('name', {
    onChange: (event: { target: { value: string } }) => {
      if (!slugTyped) {
        form.setValue('slug', slugify(event.target.value), {
          shouldValidate: form.formState.isSubmitted,
        });
      }
    },
  });
  const slugField = form.register('slug', {
    onChange: (event: { target: { value: string } }) => {
      // Emptying the field hands the slug back to the name.
      setSlugTyped(editing || event.target.value !== '');
    },
  });
  const typeField = form.register('productType', {
    onChange: (event: { target: { value: string } }) => {
      const type = Object.values(ProductType).find((value) => value === event.target.value);
      const suggestion = type && suggestedTaxRate(type);
      if (!taxPicked && suggestion) {
        form.setValue('taxRate', suggestion, { shouldValidate: form.formState.isSubmitted });
      }
    },
  });
  const taxField = form.register('taxRate', {
    onChange: () => {
      setTaxPicked(true);
    },
  });

  const textarea = (
    name: 'shortDescription' | 'description' | 'storageInfo' | 'usageWarnings',
    label: string,
    options: { hint?: string; maxLength: number; rows?: number },
  ) => (
    <FormField label={label} hint={options.hint} error={fieldMessage(errors[name])}>
      {(control) => (
        <Textarea
          {...control}
          {...form.register(name)}
          maxLength={options.maxLength}
          rows={options.rows ?? 3}
          className={TEXTAREA_CLASS}
        />
      )}
    </FormField>
  );

  const submitButton = (
    <div className="flex flex-wrap items-center gap-3 border-t border-line pt-5">
      <Button type="submit" size="lg" disabled={isSubmitting}>
        {isSubmitting
          ? t('adminCatalog.productForm.saving')
          : editing
            ? t('adminCatalog.productForm.submitUpdate')
            : t('adminCatalog.productForm.submitCreate')}
      </Button>
    </div>
  );

  const productFormTab = tab === 'general' || tab === 'details' || (!editing && tab === 'variants');

  return (
    <div className="flex flex-col gap-5">
      {conflict && onReload && <ConflictNotice onReload={onReload} />}
      {formError && <ErrorNotice>{formError}</ErrorNotice>}
      {saved && <SuccessNotice>{t('adminCatalog.productEdit.saved')}</SuccessNotice>}

      <Tabs
        value={tab}
        onValueChange={(value) => onTabChange(value as ProductTab)}
        className="gap-0 rounded-card border border-line bg-surface"
      >
        <TabsList
          variant="line"
          aria-label={t('adminCatalog.productForm.sections')}
          className="h-auto! w-full justify-start gap-1 overflow-x-auto rounded-none border-b border-line px-3 pt-2 pb-0 md:px-5"
        >
          {(['general', 'details', 'variants', 'images'] as const).map((value) => (
            <TabsTrigger
              key={value}
              value={value}
              className="h-11 flex-none px-3.5 text-control font-semibold text-muted-foreground data-active:text-ink"
            >
              {t(`adminCatalog.productForm.tabs.${value}`)}
            </TabsTrigger>
          ))}
        </TabsList>

        <form
          noValidate
          hidden={!productFormTab}
          className="flex flex-col gap-5 p-5 md:p-6"
          onSubmit={(event) => void onSubmit(event)}
        >
          <TabsContent value="general" className="flex flex-col gap-5 text-body">
            <div className="grid gap-5 md:grid-cols-2">
              <FormField
                label={t('adminCatalog.productForm.name')}
                error={fieldMessage(errors.name)}
              >
                {(control) => (
                  <Input
                    {...control}
                    {...nameField}
                    maxLength={200}
                    placeholder={t('adminCatalog.productForm.namePlaceholder')}
                  />
                )}
              </FormField>
              <FormField
                label={t('adminCatalog.productForm.slug')}
                hint={
                  editing
                    ? t('adminCatalog.productForm.slugHintEdit')
                    : t('adminCatalog.productForm.slugHintNew')
                }
                error={fieldMessage(errors.slug)}
              >
                {(control) => (
                  <Input {...control} {...slugField} maxLength={120} autoComplete="off" />
                )}
              </FormField>
            </div>
            <div className="grid gap-5 md:grid-cols-3">
              <FormField
                label={t('adminCatalog.productForm.category')}
                error={
                  categories.isError
                    ? t('adminCatalog.productForm.categoriesFailed')
                    : fieldMessage(errors.categoryId)
                }
              >
                {(control) => (
                  <NativeSelect
                    {...control}
                    {...form.register('categoryId')}
                    disabled={!categories.isSuccess}
                  >
                    <option value="" disabled>
                      {t('adminCatalog.productForm.categoryPlaceholder')}
                    </option>
                    {categories.data?.map((category) => (
                      <option key={category.id} value={category.id}>
                        {category.isActive
                          ? categoryTexts(category).name
                          : t('adminCatalog.productForm.categoryInactive', {
                              name: categoryTexts(category).name,
                            })}
                      </option>
                    ))}
                  </NativeSelect>
                )}
              </FormField>
              <FormField
                label={t('adminCatalog.productForm.type')}
                error={fieldMessage(errors.productType)}
              >
                {(control) => (
                  <NativeSelect {...control} {...typeField}>
                    <option value="" disabled>
                      {t('adminCatalog.productForm.typePlaceholder')}
                    </option>
                    {Object.values(ProductType).map((type) => (
                      <option key={type} value={type}>
                        {t(`product.type.${type}`)}
                      </option>
                    ))}
                  </NativeSelect>
                )}
              </FormField>
              <FormField
                label={t('adminCatalog.productForm.taxRate')}
                hint={t('adminCatalog.productForm.taxRateHint')}
                error={fieldMessage(errors.taxRate)}
              >
                {(control) => (
                  <NativeSelect {...control} {...taxField}>
                    <option value="" disabled>
                      {t('adminCatalog.productForm.taxRatePlaceholder')}
                    </option>
                    {TAX_RATES.map((rate) => (
                      <option key={rate} value={rate}>
                        {t('adminCatalog.productForm.taxRateOption', { rate })}
                      </option>
                    ))}
                  </NativeSelect>
                )}
              </FormField>
            </div>
            <Controller
              control={form.control}
              name="isFeatured"
              render={({ field }) => (
                <div className="flex items-start gap-3">
                  <Checkbox
                    id={featuredId}
                    ref={field.ref}
                    checked={field.value}
                    onCheckedChange={(checked) => field.onChange(checked === true)}
                    onBlur={field.onBlur}
                    aria-describedby={`${featuredId}-hint`}
                    className="mt-0.5"
                  />
                  <div className="flex flex-col gap-0.5">
                    <Label htmlFor={featuredId}>{t('adminCatalog.productForm.featured')}</Label>
                    <p id={`${featuredId}-hint`} className="text-label text-muted-foreground">
                      {t('adminCatalog.productForm.featuredHint')}
                    </p>
                  </div>
                </div>
              )}
            />
            {textarea('shortDescription', t('adminCatalog.productForm.shortDescription'), {
              hint: t('adminCatalog.productForm.shortDescriptionHint'),
              maxLength: 300,
              rows: 2,
            })}
            {textarea('description', t('adminCatalog.productForm.description'), {
              hint: t('adminCatalog.productForm.descriptionHint'),
              maxLength: 10_000,
              rows: 8,
            })}
          </TabsContent>

          <TabsContent value="details" className="flex flex-col gap-5 text-body">
            <p className="text-muted-foreground">{t('adminCatalog.productForm.detailsLead')}</p>
            {productType !== '' && (
              <aside className="flex gap-3 rounded-control bg-cream px-4 py-3 text-sm text-ink">
                <Info aria-hidden="true" className="mt-0.5 size-4 shrink-0" />
                <div className="flex flex-col gap-1">
                  <p className="font-semibold">
                    {t('adminCatalog.productForm.hintTitle', {
                      type: t(`product.type.${productType}`),
                    })}
                  </p>
                  <p>{t(`adminCatalog.productForm.hint.${productType}`)}</p>
                </div>
              </aside>
            )}
            <div className="grid gap-5 md:grid-cols-2">
              <FormField
                label={t('adminCatalog.productForm.originRegion')}
                error={fieldMessage(errors.originRegion)}
              >
                {(control) => (
                  <Input
                    {...control}
                    {...form.register('originRegion')}
                    maxLength={100}
                    placeholder={t('adminCatalog.productForm.originRegionPlaceholder')}
                  />
                )}
              </FormField>
              <FormField
                label={t('adminCatalog.productForm.harvestYear')}
                error={fieldMessage(errors.harvestYear)}
              >
                {(control) => (
                  <Input
                    {...control}
                    {...form.register('harvestYear')}
                    inputMode="numeric"
                    maxLength={4}
                    placeholder={t('adminCatalog.productForm.harvestYearPlaceholder')}
                  />
                )}
              </FormField>
            </div>
            {textarea('storageInfo', t('adminCatalog.productForm.storageInfo'), {
              maxLength: 1000,
            })}
            {textarea('usageWarnings', t('adminCatalog.productForm.usageWarnings'), {
              hint: t('adminCatalog.productForm.usageWarningsHint'),
              maxLength: 1000,
            })}
          </TabsContent>

          {!editing && (
            <TabsContent value="variants" className="flex flex-col gap-5 text-body">
              <p className="text-muted-foreground">{t('adminCatalog.variants.leadNew')}</p>
              {variants.fields.map((item, index) => (
                <fieldset
                  key={item.id}
                  className="relative rounded-card border border-line bg-paper p-4 md:p-5"
                >
                  {/* Floated so the legend sits inside the box instead of on its border. */}
                  <legend className="float-left mb-4 w-full pr-12 font-sans text-base leading-10 font-semibold text-ink">
                    {t('adminCatalog.variants.number', { number: index + 1 })}
                  </legend>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    className="absolute top-4 right-4 text-danger md:top-5 md:right-5"
                    aria-label={t('adminCatalog.variants.remove', { number: index + 1 })}
                    onClick={() => variants.remove(index)}
                  >
                    <Trash2 aria-hidden="true" />
                  </Button>
                  <div className="clear-both">
                    <VariantFields
                      field={(name) => ({
                        register: form.register(`variants.${index}.${name}`),
                        error: errors.variants?.[index]?.[name],
                      })}
                    />
                  </div>
                </fieldset>
              ))}
              <Button
                type="button"
                variant="outline"
                className="self-start"
                onClick={() => variants.append(emptyNewVariant())}
              >
                <Plus aria-hidden="true" data-icon="inline-start" />
                {t('adminCatalog.variants.add')}
              </Button>
            </TabsContent>
          )}

          {submitButton}
        </form>

        {editing && (
          <TabsContent value="variants" className="p-5 text-body md:p-6">
            <VariantsEditor product={product} onReload={onReload ?? (() => {})} />
          </TabsContent>
        )}
        <TabsContent value="images" className="p-5 text-body md:p-6">
          {editing ? (
            <ImageManager product={product} />
          ) : (
            <p className="rounded-card border border-dashed border-line bg-paper p-5 text-muted-foreground">
              {t('adminCatalog.productForm.imagesSaveFirst')}
            </p>
          )}
        </TabsContent>
      </Tabs>
    </div>
  );
}
