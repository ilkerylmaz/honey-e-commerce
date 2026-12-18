import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { useId, useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import {
  getAdminListCategoriesQueryKey,
  getAdminListProductsQueryKey,
  useAdminCreateCategory,
  useAdminUpdateCategory,
} from '@/shared/api/generated/endpoints/admin-catalog/admin-catalog';
import type { AdminCategoryResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { Button } from '@/shared/ui/button';
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/shared/ui/dialog';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { Label } from '@/shared/ui/label';
import { Switch } from '@/shared/ui/switch';
import { Textarea } from '@/shared/ui/textarea';
import { fieldsIn, useFieldMessage } from '../lib/form-errors';
import { describeFailure } from '../lib/save-failure';
import { slugify } from '../lib/slug';
import { categoryTexts, LOCALE, optional } from '../lib/translations';
import { type CategoryFormInput, type CategoryFormOutput, categorySchema } from '../schemas';
import { ErrorNotice } from '@/shared/ui/notice';
import { ConflictNotice } from './Notice';
import { TEXTAREA_CLASS } from './styles';

const isCategoryField = fieldsIn<CategoryFormInput>([
  'name',
  'slug',
  'description',
  'sortOrder',
  'isActive',
]);

function toFormValues(category: AdminCategoryResponse | undefined, nextSortOrder: number) {
  const texts = category ? categoryTexts(category) : undefined;
  return {
    name: texts?.name ?? '',
    slug: texts?.slug ?? '',
    description: texts?.description ?? '',
    sortOrder: String(category?.sortOrder ?? nextSortOrder),
    isActive: category?.isActive ?? true,
  };
}

type CategoryDialogProps = {
  /** The category to edit; without it the dialog creates one. */
  category?: AdminCategoryResponse;
  /** Suggested position of a new category: after the last one. */
  nextSortOrder: number;
  onClose: () => void;
  onSaved: (name: string) => void;
  /** Reloads the list after a CONCURRENT_MODIFICATION; the dialog reopens on the fresh copy. */
  onReload: () => void;
};

/** Create or edit a category (spec F2 §6, §9 "Admin kategori"). */
export function CategoryDialog({
  category,
  nextSortOrder,
  onClose,
  onSaved,
  onReload,
}: CategoryDialogProps) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const fieldMessage = useFieldMessage();
  const createCategory = useAdminCreateCategory();
  const updateCategory = useAdminUpdateCategory();
  const activeId = useId();
  const [error, setError] = useState<string | null>(null);
  const [conflict, setConflict] = useState(false);
  const [slugTyped, setSlugTyped] = useState(category !== undefined);
  const editing = category !== undefined;
  /** The version the dialog was filled from; a background refetch of the list does not move it. */
  const [version] = useState(category?.version);

  const form = useForm<CategoryFormInput, unknown, CategoryFormOutput>({
    resolver: zodResolver(categorySchema),
    defaultValues: toFormValues(category, nextSortOrder),
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async (values) => {
    setError(null);
    setConflict(false);
    const body = {
      sortOrder: values.sortOrder,
      isActive: values.isActive,
      translations: {
        [LOCALE]: {
          slug: values.slug,
          name: values.name,
          description: optional(values.description),
        },
      },
    };
    try {
      if (category) {
        await updateCategory.mutateAsync({
          id: category.id,
          data: { ...body, version: version ?? category.version },
        });
      } else {
        await createCategory.mutateAsync({ data: body });
      }
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: getAdminListCategoriesQueryKey() }),
        queryClient.invalidateQueries({ queryKey: getAdminListProductsQueryKey() }),
      ]);
      onSaved(values.name);
    } catch (failure) {
      const outcome = describeFailure(
        failure,
        {
          isField: isCategoryField,
          setError: form.setError,
          takenCode: { code: 'CATEGORY_SLUG_TAKEN', field: 'slug' },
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
      setSlugTyped(editing || event.target.value !== '');
    },
  });

  const title = editing
    ? t('adminCatalog.categories.form.editTitle')
    : t('adminCatalog.categories.form.createTitle');

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent
        showCloseButton={false}
        className="max-h-[calc(100dvh-2rem)] gap-5 overflow-y-auto rounded-card p-5 sm:max-w-lg md:p-6"
      >
        <DialogHeader>
          <DialogTitle className="font-heading text-2xl font-normal text-ink">{title}</DialogTitle>
          <DialogDescription>{t('adminCatalog.categories.lead')}</DialogDescription>
        </DialogHeader>
        {error && <ErrorNotice>{error}</ErrorNotice>}
        {conflict && <ConflictNotice onReload={onReload} />}
        <form
          id="category-form"
          className="flex flex-col gap-5"
          noValidate
          onSubmit={(event) => void onSubmit(event)}
        >
          <FormField
            label={t('adminCatalog.categories.form.name')}
            error={fieldMessage(errors.name)}
          >
            {(control) => (
              <Input
                {...control}
                {...nameField}
                maxLength={100}
                placeholder={t('adminCatalog.categories.form.namePlaceholder')}
              />
            )}
          </FormField>
          <FormField
            label={t('adminCatalog.categories.form.slug')}
            hint={
              editing
                ? t('adminCatalog.categories.form.slugHintEdit')
                : t('adminCatalog.categories.form.slugHintNew')
            }
            error={fieldMessage(errors.slug)}
          >
            {(control) => <Input {...control} {...slugField} maxLength={120} autoComplete="off" />}
          </FormField>
          <FormField
            label={t('adminCatalog.categories.form.description')}
            error={fieldMessage(errors.description)}
          >
            {(control) => (
              <Textarea
                {...control}
                {...form.register('description')}
                maxLength={500}
                rows={3}
                className={TEXTAREA_CLASS}
              />
            )}
          </FormField>
          <FormField
            className="sm:w-40"
            label={t('adminCatalog.categories.form.sortOrder')}
            hint={t('adminCatalog.categories.form.sortOrderHint')}
            error={fieldMessage(errors.sortOrder)}
          >
            {(control) => (
              <Input {...control} {...form.register('sortOrder')} inputMode="numeric" />
            )}
          </FormField>
          <Controller
            control={form.control}
            name="isActive"
            render={({ field }) => (
              <div className="flex items-start gap-3">
                <Switch
                  id={activeId}
                  ref={field.ref}
                  className="mt-0.5"
                  checked={field.value}
                  onCheckedChange={field.onChange}
                  onBlur={field.onBlur}
                  aria-describedby={`${activeId}-hint`}
                />
                <div className="flex flex-col gap-0.5">
                  <Label htmlFor={activeId}>{t('adminCatalog.categories.form.isActive')}</Label>
                  <p id={`${activeId}-hint`} className="text-label text-muted-foreground">
                    {t('adminCatalog.categories.form.isActiveHint')}
                  </p>
                </div>
              </div>
            )}
          />
        </form>
        <DialogFooter className="mx-0 mb-0 rounded-none border-t-0 bg-transparent p-0">
          <DialogClose asChild>
            <Button type="button" variant="outline" size="lg">
              {t('adminCatalog.cancel')}
            </Button>
          </DialogClose>
          <Button type="submit" form="category-form" size="lg" disabled={isSubmitting}>
            {isSubmitting
              ? t('adminCatalog.categories.form.saving')
              : t('adminCatalog.categories.form.submit')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
