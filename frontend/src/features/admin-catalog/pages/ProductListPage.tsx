import { keepPreviousData, useQueryClient } from '@tanstack/react-query';
import { ImageOff, Plus, Search } from 'lucide-react';
import { type FormEvent, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router';
import {
  getAdminGetProductQueryKey,
  getAdminListProductsQueryKey,
  useAdminListCategories,
  useAdminListProducts,
  useAdminSetProductActive,
} from '@/shared/api/generated/endpoints/admin-catalog/admin-catalog';
import {
  type AdminListProductsParams,
  type AdminProductSummaryResponse,
  AdminProductStatus,
} from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { mediaUrl } from '@/shared/lib/media-url';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { NativeSelect } from '@/shared/ui/native-select';
import { Skeleton } from '@/shared/ui/skeleton';
import { Switch } from '@/shared/ui/switch';
import { AdminPage } from '../components/AdminPage';
import { ErrorNotice, SuccessNotice } from '../components/Notice';
import { categoryTexts } from '../lib/translations';
import { NEW_PRODUCT_PATH, productEditPath } from '../paths';

const PAGE_SIZE = 20;
const STATUSES = Object.values(AdminProductStatus);

function readStatus(value: string | null): AdminProductStatus {
  return STATUSES.find((status) => status === value) ?? 'all';
}

/** `?page=` counts from 1 for people; the API counts from 0. */
function readPage(value: string | null): number {
  const page = Number(value);
  return Number.isInteger(page) && page >= 1 ? page : 1;
}

/**
 * /admin/urunler (spec F2 §9): search by name or SKU, category and status filters, all in the
 * URL; the active switch of each row publishes or withdraws the product.
 */
export function ProductListPage() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const [searchParams, setSearchParams] = useSearchParams();
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const q = searchParams.get('q') ?? '';
  const category = searchParams.get('category') ?? '';
  const status = readStatus(searchParams.get('status'));
  const page = readPage(searchParams.get('page'));
  const filtered = q !== '' || category !== '' || status !== 'all';

  const params: AdminListProductsParams = { page: page - 1, size: PAGE_SIZE };
  if (q) params.q = q;
  if (category) params.category = category;
  if (status !== 'all') params.status = status;

  const products = useAdminListProducts(params, { query: { placeholderData: keepPreviousData } });
  const categories = useAdminListCategories();
  const setActive = useAdminSetProductActive();

  /** Changes the filters in the URL; any change but paging starts again from the first page. */
  const update = (changes: Record<string, string>) => {
    setNotice(null);
    setError(null);
    setSearchParams((previous) => {
      const next = new URLSearchParams(previous);
      for (const [key, value] of Object.entries(changes)) {
        if (
          value === '' ||
          (key === 'status' && value === 'all') ||
          (key === 'page' && value === '1')
        ) {
          next.delete(key);
        } else {
          next.set(key, value);
        }
      }
      if (!('page' in changes)) {
        next.delete('page');
      }
      return next;
    });
  };

  const onSearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const value = new FormData(event.currentTarget).get('q');
    update({ q: typeof value === 'string' ? value.trim() : '' });
  };

  const toggleActive = async (product: AdminProductSummaryResponse) => {
    setNotice(null);
    setError(null);
    try {
      await setActive.mutateAsync({
        id: product.id,
        data: { isActive: !product.isActive, version: product.version },
      });
      setNotice(
        t(
          product.isActive
            ? 'adminCatalog.products.deactivated'
            : 'adminCatalog.products.activated',
          {
            name: product.name,
          },
        ),
      );
    } catch (failure) {
      // 409 PRODUCT_NO_ACTIVE_VARIANT or CONCURRENT_MODIFICATION: the refetch below shows the
      // current state, so the admin can try again.
      setError(failureMessage(failure));
    } finally {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: getAdminListProductsQueryKey() }),
        queryClient.invalidateQueries({ queryKey: getAdminGetProductQueryKey(product.id) }),
      ]);
    }
  };

  const pendingId = setActive.isPending ? setActive.variables.id : null;
  const list = products.data?.content ?? [];
  const totalPages = products.data?.page.totalPages ?? 0;

  return (
    <AdminPage
      title={t('adminCatalog.products.title')}
      lead={t('adminCatalog.products.lead')}
      action={
        <Button asChild size="lg">
          <Link to={NEW_PRODUCT_PATH}>
            <Plus aria-hidden="true" data-icon="inline-start" />
            {t('adminCatalog.products.new')}
          </Link>
        </Button>
      }
    >
      <section
        aria-label={t('adminCatalog.products.filters')}
        className="grid gap-4 rounded-card border border-line bg-surface p-4 md:grid-cols-[minmax(0,2fr)_minmax(0,1fr)_minmax(0,1fr)] md:items-end md:p-5"
      >
        <form className="flex items-end gap-2" role="search" onSubmit={onSearch}>
          <FormField className="flex-1" label={t('adminCatalog.products.searchLabel')}>
            {(control) => (
              <Input
                {...control}
                key={q}
                name="q"
                type="search"
                defaultValue={q}
                maxLength={100}
                placeholder={t('adminCatalog.products.searchPlaceholder')}
              />
            )}
          </FormField>
          <Button type="submit" variant="outline" className="h-12">
            <Search aria-hidden="true" data-icon="inline-start" />
            {t('adminCatalog.products.search')}
          </Button>
        </form>
        <FormField label={t('adminCatalog.products.category')}>
          {(control) => (
            <NativeSelect
              {...control}
              value={category}
              onChange={(event) => update({ category: event.target.value })}
            >
              <option value="">{t('adminCatalog.products.allCategories')}</option>
              {categories.data?.map((option) => (
                <option key={option.id} value={option.id}>
                  {categoryTexts(option).name}
                </option>
              ))}
            </NativeSelect>
          )}
        </FormField>
        <FormField label={t('adminCatalog.products.status')}>
          {(control) => (
            <NativeSelect
              {...control}
              value={status}
              onChange={(event) => update({ status: event.target.value })}
            >
              {STATUSES.map((option) => (
                <option key={option} value={option}>
                  {t(`adminCatalog.products.statusOption.${option}`)}
                </option>
              ))}
            </NativeSelect>
          )}
        </FormField>
      </section>

      {notice && <SuccessNotice>{notice}</SuccessNotice>}
      {error && <ErrorNotice>{error}</ErrorNotice>}

      {products.isPending ? (
        <ListSkeleton />
      ) : products.isError ? (
        <div className="flex flex-col items-start gap-3">
          <ErrorNotice>{failureMessage(products.error)}</ErrorNotice>
          <Button variant="outline" onClick={() => void products.refetch()}>
            {t('common.retry')}
          </Button>
        </div>
      ) : list.length === 0 ? (
        <div className="flex flex-col items-start gap-3 rounded-card border border-dashed border-line bg-paper p-5">
          <p className="text-body text-muted-foreground">
            {filtered ? t('adminCatalog.products.noResults') : t('adminCatalog.products.empty')}
          </p>
          {filtered && (
            <Button variant="outline" onClick={() => update({ q: '', category: '', status: '' })}>
              {t('adminCatalog.products.clearFilters')}
            </Button>
          )}
        </div>
      ) : (
        <>
          <p className="-mb-3 text-sm text-muted-foreground" role="status">
            {t('adminCatalog.products.count', { count: products.data.page.totalElements })}
          </p>
          <div className="overflow-x-auto rounded-card border border-line bg-surface">
            <table className="w-full min-w-[46rem] text-left text-sm">
              <caption className="sr-only">{t('adminCatalog.products.title')}</caption>
              <thead className="border-b border-line bg-cream/50 text-label font-semibold text-muted-foreground">
                <tr>
                  <th scope="col" className="w-16 px-4 py-3">
                    <span className="sr-only">{t('adminCatalog.products.column.image')}</span>
                  </th>
                  <th scope="col" className="px-4 py-3">
                    {t('adminCatalog.products.column.name')}
                  </th>
                  <th scope="col" className="px-4 py-3">
                    {t('adminCatalog.products.column.type')}
                  </th>
                  <th scope="col" className="px-4 py-3">
                    {t('adminCatalog.products.column.category')}
                  </th>
                  <th scope="col" className="px-4 py-3">
                    {t('adminCatalog.products.column.stock')}
                  </th>
                  <th scope="col" className="px-4 py-3">
                    {t('adminCatalog.products.column.active')}
                  </th>
                  <th scope="col" className="px-4 py-3">
                    <span className="sr-only">{t('adminCatalog.products.column.actions')}</span>
                  </th>
                </tr>
              </thead>
              <tbody className="divide-y divide-line">
                {list.map((product) => (
                  <ProductRow
                    key={product.id}
                    product={product}
                    busy={pendingId === product.id}
                    onToggle={() => void toggleActive(product)}
                  />
                ))}
              </tbody>
            </table>
          </div>
          {totalPages > 1 && (
            <nav
              aria-label={t('adminCatalog.products.pagination')}
              className="flex flex-wrap items-center justify-between gap-3"
            >
              <Button
                variant="outline"
                disabled={page <= 1}
                onClick={() => update({ page: String(page - 1) })}
              >
                {t('adminCatalog.products.previous')}
              </Button>
              <span className="text-sm text-muted-foreground">
                {t('adminCatalog.products.pageOf', { page, total: totalPages })}
              </span>
              <Button
                variant="outline"
                disabled={page >= totalPages}
                onClick={() => update({ page: String(page + 1) })}
              >
                {t('adminCatalog.products.next')}
              </Button>
            </nav>
          )}
        </>
      )}
    </AdminPage>
  );
}

function ProductRow({
  product,
  busy,
  onToggle,
}: {
  product: AdminProductSummaryResponse;
  busy: boolean;
  onToggle: () => void;
}) {
  const { t } = useTranslation();
  const cover = mediaUrl(product.coverImage?.url);

  return (
    <tr className="align-middle">
      <td className="px-4 py-3">
        {cover ? (
          <img
            src={cover}
            alt=""
            loading="lazy"
            className="size-12 rounded-[10px] border border-line object-cover"
          />
        ) : (
          <span className="flex size-12 items-center justify-center rounded-[10px] border border-dashed border-line bg-paper text-muted-foreground">
            <ImageOff aria-hidden="true" className="size-4" />
            <span className="sr-only">{t('adminCatalog.products.noImage')}</span>
          </span>
        )}
      </td>
      <td className="px-4 py-3">
        <Link
          className="font-semibold break-words text-ink hover:text-link"
          to={productEditPath(product.id)}
        >
          {product.name}
        </Link>
        <p className="text-label break-all text-muted-foreground">{product.slug}</p>
      </td>
      <td className="px-4 py-3">{t(`product.type.${product.productType}`)}</td>
      <td className="px-4 py-3">{product.categoryName}</td>
      <td className="px-4 py-3">
        <p className="font-semibold text-ink">
          {t('adminCatalog.products.stockTotal', { count: product.totalStock })}
        </p>
        <p className="text-label text-muted-foreground">
          {t('adminCatalog.products.variantCount', { count: product.variantCount })}
        </p>
        {product.outOfStockVariantCount > 0 && (
          <p className="text-label font-semibold text-danger">
            {t('adminCatalog.products.outOfStockVariants', {
              count: product.outOfStockVariantCount,
            })}
          </p>
        )}
      </td>
      <td className="px-4 py-3">
        <Switch
          checked={product.isActive}
          disabled={busy}
          aria-label={t('adminCatalog.products.activeLabel', { name: product.name })}
          onCheckedChange={onToggle}
        />
      </td>
      <td className="px-4 py-3 text-right">
        <Button asChild variant="outline">
          <Link to={productEditPath(product.id)}>
            {t('adminCatalog.products.edit')}
            <span className="sr-only">: {product.name}</span>
          </Link>
        </Button>
      </td>
    </tr>
  );
}

function ListSkeleton() {
  const { t } = useTranslation();
  return (
    <div className="flex flex-col gap-2" role="status" aria-label={t('common.loading')}>
      {Array.from({ length: 5 }, (_, index) => (
        <Skeleton key={index} className="h-16 w-full rounded-control" />
      ))}
    </div>
  );
}
