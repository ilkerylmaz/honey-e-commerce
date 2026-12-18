import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { Plus } from 'lucide-react';
import { useId, useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import {
  getAdminListProductsQueryKey,
  useAdminCreateVariant,
  useAdminSetVariantStock,
  useAdminUpdateVariant,
} from '@/shared/api/generated/endpoints/admin-catalog/admin-catalog';
import type { AdminProductResponse, AdminVariantResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { formatPrice } from '@/shared/lib/money';
import { variantLabel } from '@/shared/lib/variant-label';
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/shared/ui/alert-dialog';
import { Badge } from '@/shared/ui/badge';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { Label } from '@/shared/ui/label';
import { Switch } from '@/shared/ui/switch';
import { fieldsIn, useFieldMessage } from '../lib/form-errors';
import { describeFailure } from '../lib/save-failure';
import {
  replaceCachedVariant,
  sortedVariants,
  toVariantCreate,
  toVariantValues,
  updateCachedProduct,
  VARIANT_FIELDS,
  type VariantFieldName,
  variantBody,
} from '../lib/variants';
import {
  emptyNewVariant,
  type NewVariantInput,
  type NewVariantOutput,
  newVariantSchema,
  stockSchema,
  type VariantUpdateInput,
  type VariantUpdateOutput,
  variantUpdateSchema,
} from '../schemas';
import { ErrorNotice, SuccessNotice } from '@/shared/ui/notice';
import { ConflictNotice } from './Notice';
import { PanelTitle } from '@/shared/admin/AdminPage';
import { VariantFields } from './VariantFields';

type VariantsEditorProps = {
  product: AdminProductResponse;
  /** Reloads the product after a CONCURRENT_MODIFICATION. */
  onReload: () => void;
};

/**
 * The variants of a saved product (spec F2 §9): each row saves its fields with PUT /variants/{id}
 * and its stock with PUT /variants/{id}/stock. Each row sends the version it was filled from and
 * then the one its last answer returned; the answer also replaces the cached variant.
 */
export function VariantsEditor({ product, onReload }: VariantsEditorProps) {
  const { t } = useTranslation();
  const variants = sortedVariants(product);
  const activeCount = variants.filter((variant) => variant.isActive).length;
  const nextSortOrder = variants.reduce((max, variant) => Math.max(max, variant.sortOrder + 1), 0);

  return (
    <div className="flex flex-col gap-5">
      <p className="text-body text-muted-foreground">{t('adminCatalog.variants.leadEdit')}</p>
      {variants.length === 0 ? (
        <p className="rounded-card border border-dashed border-line bg-paper p-5 text-body text-muted-foreground">
          {t('adminCatalog.variants.empty')}
        </p>
      ) : (
        <ul className="flex flex-col gap-4">
          {variants.map((variant) => (
            <li key={variant.id}>
              <VariantRow
                productId={product.id}
                variant={variant}
                lastActive={variant.isActive && activeCount === 1}
                onReload={onReload}
              />
            </li>
          ))}
        </ul>
      )}
      <AddVariantForm productId={product.id} sortOrder={nextSortOrder} onReload={onReload} />
    </div>
  );
}

const isUpdateField = fieldsIn<VariantUpdateInput>([...VARIANT_FIELDS, 'isActive']);
const isStockField = fieldsIn<{ quantity: string }>(['quantity']);
const isNewField = fieldsIn<NewVariantInput>(VARIANT_FIELDS);

function VariantRow({
  productId,
  variant,
  lastActive,
  onReload,
}: {
  productId: string;
  variant: AdminVariantResponse;
  lastActive: boolean;
  onReload: () => void;
}) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const fieldMessage = useFieldMessage();
  const titleId = useId();
  const activeId = useId();
  const updateVariant = useAdminUpdateVariant();
  const setStock = useAdminSetVariantStock();
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [conflict, setConflict] = useState(false);
  const [confirming, setConfirming] = useState<VariantUpdateOutput | null>(null);
  /*
   * The version this row's forms were filled from. A background refetch may bring another
   * admin's newer version; only this row's own answers (or a reload, which remounts it) move it.
   */
  const [version, setVersion] = useState(variant.version);

  const form = useForm<VariantUpdateInput, unknown, VariantUpdateOutput>({
    resolver: zodResolver(variantUpdateSchema),
    defaultValues: toVariantValues(variant),
  });
  const stockForm = useForm<{ quantity: string }, unknown, { quantity: number }>({
    resolver: zodResolver(stockSchema),
    defaultValues: { quantity: String(variant.stockQuantity) },
  });

  const begin = () => {
    setNotice(null);
    setError(null);
    setConflict(false);
  };

  const saved = async (updated: AdminVariantResponse, message: string) => {
    setVersion(updated.version);
    replaceCachedVariant(queryClient, productId, updated);
    setNotice(message);
    await queryClient.invalidateQueries({ queryKey: getAdminListProductsQueryKey() });
  };

  const save = async (values: VariantUpdateOutput) => {
    begin();
    try {
      const updated = await updateVariant.mutateAsync({
        id: variant.id,
        data: {
          ...variantBody(values),
          isActive: values.isActive,
          sortOrder: variant.sortOrder,
          version,
        },
      });
      form.reset(toVariantValues(updated));
      await saved(updated, t('adminCatalog.variants.saved'));
    } catch (failure) {
      const outcome = describeFailure(
        failure,
        {
          isField: isUpdateField,
          setError: form.setError,
          takenCode: { code: 'SKU_TAKEN', field: 'sku' },
        },
        t,
        failureMessage,
      );
      if (outcome.conflict) {
        setConflict(true);
      } else {
        setError(outcome.message);
      }
    }
  };

  const onSubmit = form.handleSubmit(async (values) => {
    // Spec F2 §6.1: allowed, but the product then leaves the storefront.
    if (lastActive && !values.isActive) {
      setConfirming(values);
      return;
    }
    await save(values);
  });

  const onStockSubmit = stockForm.handleSubmit(async ({ quantity }) => {
    begin();
    try {
      const updated = await setStock.mutateAsync({
        id: variant.id,
        data: { quantity, version },
      });
      stockForm.reset({ quantity: String(updated.stockQuantity) });
      await saved(
        updated,
        t('adminCatalog.variants.stockSaved', { quantity: updated.stockQuantity }),
      );
    } catch (failure) {
      const outcome = describeFailure(
        failure,
        { isField: isStockField, setError: stockForm.setError },
        t,
        failureMessage,
      );
      if (outcome.conflict) {
        setConflict(true);
      } else {
        setError(outcome.message);
      }
    }
  });

  const label = variantLabel(variant, t);

  return (
    <article
      aria-labelledby={titleId}
      className="flex flex-col gap-4 rounded-card border border-line bg-paper p-4 md:p-5"
    >
      <div className="flex flex-wrap items-center gap-2">
        <h3 id={titleId} className="font-sans text-base font-semibold text-ink">
          {label || variant.sku}
        </h3>
        <span className="text-sm text-muted-foreground">
          {variant.sku} · {formatPrice(variant.price)}
        </span>
        <Badge variant={variant.stockStatus === 'OUT_OF_STOCK' ? 'destructive' : 'secondary'}>
          {t(`product.stockStatus.${variant.stockStatus}`)}
        </Badge>
        {!variant.isActive && (
          <Badge variant="outline">{t('adminCatalog.variants.inactive')}</Badge>
        )}
      </div>

      {notice && <SuccessNotice>{notice}</SuccessNotice>}
      {error && <ErrorNotice>{error}</ErrorNotice>}
      {conflict && <ConflictNotice onReload={onReload} />}

      <form className="flex flex-col gap-4" noValidate onSubmit={(event) => void onSubmit(event)}>
        <VariantFields
          field={(name: VariantFieldName) =>
            name === 'stockQuantity'
              ? null
              : { register: form.register(name), error: form.formState.errors[name] }
          }
        />
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Controller
            control={form.control}
            name="isActive"
            render={({ field }) => (
              <div className="flex items-center gap-3">
                <Switch
                  id={activeId}
                  ref={field.ref}
                  checked={field.value}
                  onCheckedChange={field.onChange}
                  onBlur={field.onBlur}
                />
                <Label htmlFor={activeId}>{t('adminCatalog.variants.isActive')}</Label>
              </div>
            )}
          />
          <Button type="submit" variant="secondary" disabled={form.formState.isSubmitting}>
            {t('adminCatalog.variants.save')}
          </Button>
        </div>
      </form>

      <form
        className="flex flex-wrap items-end gap-3 border-t border-line pt-4"
        noValidate
        onSubmit={(event) => void onStockSubmit(event)}
      >
        <FormField
          className="w-40"
          label={t('adminCatalog.variants.stockQuantity')}
          error={fieldMessage(stockForm.formState.errors.quantity)}
        >
          {(control) => (
            <Input
              {...control}
              {...stockForm.register('quantity')}
              inputMode="numeric"
              autoComplete="off"
            />
          )}
        </FormField>
        <Button
          type="submit"
          variant="outline"
          className="h-12"
          disabled={stockForm.formState.isSubmitting}
        >
          {t('adminCatalog.variants.stockSave')}
        </Button>
      </form>

      <AlertDialog open={confirming !== null} onOpenChange={(open) => !open && setConfirming(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{t('adminCatalog.variants.lastActiveTitle')}</AlertDialogTitle>
            <AlertDialogDescription>
              {t('adminCatalog.variants.lastActiveText')}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>{t('adminCatalog.cancel')}</AlertDialogCancel>
            <AlertDialogAction
              variant="danger"
              onClick={() => {
                const values = confirming;
                setConfirming(null);
                if (values) {
                  void save(values);
                }
              }}
            >
              {t('adminCatalog.variants.lastActiveConfirm')}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </article>
  );
}

/** POST /products/{id}/variants: a new variant at the end of the list. */
function AddVariantForm({
  productId,
  sortOrder,
  onReload,
}: {
  productId: string;
  sortOrder: number;
  onReload: () => void;
}) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const titleId = useId();
  const createVariant = useAdminCreateVariant();
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [conflict, setConflict] = useState(false);
  const form = useForm<NewVariantInput, unknown, NewVariantOutput>({
    resolver: zodResolver(newVariantSchema),
    defaultValues: emptyNewVariant(),
  });

  const onSubmit = form.handleSubmit(async (values) => {
    setNotice(null);
    setError(null);
    setConflict(false);
    try {
      const created = await createVariant.mutateAsync({
        productId,
        data: toVariantCreate(values, sortOrder),
      });
      updateCachedProduct(queryClient, productId, (product) => ({
        ...product,
        variants: [...product.variants, created],
      }));
      form.reset(emptyNewVariant());
      setNotice(t('adminCatalog.variants.created'));
      await queryClient.invalidateQueries({ queryKey: getAdminListProductsQueryKey() });
    } catch (failure) {
      const outcome = describeFailure(
        failure,
        {
          isField: isNewField,
          setError: form.setError,
          takenCode: { code: 'SKU_TAKEN', field: 'sku' },
        },
        t,
        failureMessage,
      );
      if (outcome.conflict) {
        setConflict(true);
      } else {
        setError(outcome.message);
      }
    }
  });

  return (
    <section
      aria-labelledby={titleId}
      className="flex flex-col gap-4 rounded-card border border-dashed border-control/60 bg-surface p-4 md:p-5"
    >
      <PanelTitle id={titleId}>{t('adminCatalog.variants.addTitle')}</PanelTitle>
      {notice && <SuccessNotice>{notice}</SuccessNotice>}
      {error && <ErrorNotice>{error}</ErrorNotice>}
      {conflict && <ConflictNotice onReload={onReload} />}
      <form className="flex flex-col gap-4" noValidate onSubmit={(event) => void onSubmit(event)}>
        <VariantFields
          field={(name) => ({ register: form.register(name), error: form.formState.errors[name] })}
        />
        <Button type="submit" className="self-start" disabled={form.formState.isSubmitting}>
          <Plus aria-hidden="true" data-icon="inline-start" />
          {t('adminCatalog.variants.add')}
        </Button>
      </form>
    </section>
  );
}
