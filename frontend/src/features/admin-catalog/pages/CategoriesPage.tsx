import { useQueryClient } from '@tanstack/react-query';
import { Plus } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  getAdminListCategoriesQueryKey,
  useAdminDeleteCategory,
  useAdminListCategories,
} from '@/shared/api/generated/endpoints/admin-catalog/admin-catalog';
import type { AdminCategoryResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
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
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { AdminPage } from '@/shared/admin/AdminPage';
import { CategoryDialog } from '../components/CategoryDialog';
import { ErrorNotice, SuccessNotice } from '@/shared/ui/notice';
import { categoryTexts } from '../lib/translations';

const DELETE_NOTE_ID = 'category-delete-note';

/**
 * /admin/kategoriler (spec F2 §9 "Admin kategori"): all categories, inactive ones included, in
 * storefront order. A category with products cannot be deleted, only deactivated.
 */
export function CategoriesPage() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const categories = useAdminListCategories();
  const deleteCategory = useAdminDeleteCategory();
  /** The category in the dialog: its id, 'new', or null when closed. */
  const [editing, setEditing] = useState<string | null>(null);
  /**
   * Counts openings and reloads of the dialog: its key. Not the category's version, so a
   * background refetch does not reset what the admin is typing.
   */
  const [opened, setOpened] = useState(0);
  const open = (id: string) => {
    setNotice(null);
    setEditing(id);
    setOpened((count) => count + 1);
  };
  const [deleting, setDeleting] = useState<AdminCategoryResponse | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const list = categories.data ?? [];
  const nextSortOrder = list.reduce((max, category) => Math.max(max, category.sortOrder + 1), 0);
  const editedCategory = list.find((category) => category.id === editing);
  const anyNotEmpty = list.some((category) => category.productCount > 0);

  const remove = async (category: AdminCategoryResponse) => {
    setNotice(null);
    setError(null);
    try {
      await deleteCategory.mutateAsync({ id: category.id });
      setNotice(t('adminCatalog.categories.deleted', { name: categoryTexts(category).name }));
    } catch (failure) {
      // 409 CATEGORY_NOT_EMPTY: a product was added since the list was read.
      setError(failureMessage(failure));
    } finally {
      await queryClient.invalidateQueries({ queryKey: getAdminListCategoriesQueryKey() });
    }
  };

  return (
    <AdminPage
      title={t('adminCatalog.categories.title')}
      lead={t('adminCatalog.categories.lead')}
      action={
        categories.isSuccess ? (
          <Button size="lg" onClick={() => open('new')}>
            <Plus aria-hidden="true" data-icon="inline-start" />
            {t('adminCatalog.categories.new')}
          </Button>
        ) : undefined
      }
    >
      {notice && <SuccessNotice>{notice}</SuccessNotice>}
      {error && <ErrorNotice>{error}</ErrorNotice>}

      {categories.isPending ? (
        <LoadingScreen />
      ) : categories.isError ? (
        <div className="flex flex-col items-start gap-3">
          <ErrorNotice>{failureMessage(categories.error)}</ErrorNotice>
          <Button variant="outline" onClick={() => void categories.refetch()}>
            {t('common.retry')}
          </Button>
        </div>
      ) : list.length === 0 ? (
        <p className="rounded-card border border-dashed border-line bg-paper p-5 text-body text-muted-foreground">
          {t('adminCatalog.categories.empty')}
        </p>
      ) : (
        <>
          {anyNotEmpty && (
            <p id={DELETE_NOTE_ID} className="-mb-2 text-sm text-muted-foreground">
              {t('adminCatalog.categories.deleteDisabled')}
            </p>
          )}
          <div className="relative overflow-x-auto rounded-card border border-line bg-surface">
            <table className="w-full min-w-[42rem] text-left text-sm">
              <caption className="sr-only">{t('adminCatalog.categories.title')}</caption>
              <thead className="border-b border-line bg-cream/50 text-label font-semibold text-muted-foreground">
                <tr>
                  <th scope="col" className="px-4 py-3">
                    {t('adminCatalog.categories.column.name')}
                  </th>
                  <th scope="col" className="px-4 py-3">
                    {t('adminCatalog.categories.column.slug')}
                  </th>
                  <th scope="col" className="px-4 py-3 text-right">
                    {t('adminCatalog.categories.column.sortOrder')}
                  </th>
                  <th scope="col" className="px-4 py-3">
                    {t('adminCatalog.categories.column.status')}
                  </th>
                  <th scope="col" className="px-4 py-3 text-right">
                    {t('adminCatalog.categories.column.productCount')}
                  </th>
                  <th scope="col" className="px-4 py-3">
                    <span className="sr-only">{t('adminCatalog.categories.column.actions')}</span>
                  </th>
                </tr>
              </thead>
              <tbody className="divide-y divide-line">
                {list.map((category) => {
                  const texts = categoryTexts(category);
                  const notEmpty = category.productCount > 0;
                  return (
                    <tr key={category.id}>
                      <th scope="row" className="px-4 py-3 text-left font-semibold text-ink">
                        {texts.name}
                      </th>
                      <td className="px-4 py-3 break-all text-muted-foreground">{texts.slug}</td>
                      <td className="px-4 py-3 text-right tabular-nums">{category.sortOrder}</td>
                      <td className="px-4 py-3">
                        <Badge variant={category.isActive ? 'secondary' : 'outline'}>
                          {category.isActive
                            ? t('adminCatalog.categories.active')
                            : t('adminCatalog.categories.inactive')}
                        </Badge>
                      </td>
                      <td className="px-4 py-3 text-right tabular-nums">{category.productCount}</td>
                      <td className="px-4 py-3">
                        <div className="flex justify-end gap-2">
                          <Button variant="outline" onClick={() => open(category.id)}>
                            {t('adminCatalog.categories.edit')}
                            <span className="sr-only">: {texts.name}</span>
                          </Button>
                          <Button
                            variant="outline"
                            className="text-danger"
                            disabled={notEmpty}
                            aria-describedby={notEmpty ? DELETE_NOTE_ID : undefined}
                            onClick={() => setDeleting(category)}
                          >
                            {t('adminCatalog.categories.delete')}
                            <span className="sr-only">: {texts.name}</span>
                          </Button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </>
      )}

      {editing !== null && (editing === 'new' || editedCategory) && (
        <CategoryDialog
          key={`${editing}-${opened}`}
          category={editedCategory}
          nextSortOrder={nextSortOrder}
          onClose={() => setEditing(null)}
          onSaved={(name) => {
            setEditing(null);
            setNotice(t('adminCatalog.categories.saved', { name }));
          }}
          onReload={() =>
            // The dialog starts again from the reloaded copy, its version included.
            void categories.refetch().then(() => setOpened((count) => count + 1))
          }
        />
      )}

      <AlertDialog open={deleting !== null} onOpenChange={(open) => !open && setDeleting(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>
              {t('adminCatalog.categories.deleteTitle', {
                name: deleting ? categoryTexts(deleting).name : '',
              })}
            </AlertDialogTitle>
            <AlertDialogDescription>
              {t('adminCatalog.categories.deleteText')}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>{t('adminCatalog.cancel')}</AlertDialogCancel>
            <AlertDialogAction
              variant="danger"
              onClick={() => {
                const category = deleting;
                setDeleting(null);
                if (category) {
                  void remove(category);
                }
              }}
            >
              {t('adminCatalog.categories.deleteConfirm')}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </AdminPage>
  );
}
