import { useQueryClient } from '@tanstack/react-query';
import { useEffect, useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useLocation, useNavigate, useParams } from 'react-router';
import {
  getAdminGetProductQueryKey,
  getAdminListProductsQueryKey,
  useAdminGetProduct,
  useAdminSetProductActive,
} from '@/shared/api/generated/endpoints/admin-catalog/admin-catalog';
import type { AdminProductResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { Button } from '@/shared/ui/button';
import { Label } from '@/shared/ui/label';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { Switch } from '@/shared/ui/switch';
import { AdminPage } from '@/shared/admin/AdminPage';
import { HistoryLink } from '@/shared/admin/HistoryLink';
import { ErrorNotice, SuccessNotice } from '@/shared/ui/notice';
import { ConflictNotice } from '../components/Notice';
import { ProductEditor, type ProductTab } from '../components/ProductEditor';
import { hasCode, isConflict } from '../lib/form-errors';
import { productTexts } from '../lib/translations';
import { arrivedAfterCreate, PRODUCTS_PATH } from '../paths';

/** /admin/urunler/yeni and /admin/urunler/:productId: the product form (spec F2 §9). */
export function ProductFormPage() {
  const { productId } = useParams();
  return productId ? <EditProductPage key={productId} productId={productId} /> : <NewProductPage />;
}

function NewProductPage() {
  const { t } = useTranslation();
  const [tab, setTab] = useState<ProductTab>('general');

  return (
    <AdminPage
      title={t('adminCatalog.productNew.title')}
      lead={t('adminCatalog.productNew.lead')}
      back={{ to: PRODUCTS_PATH, label: t('adminCatalog.productForm.backToList') }}
    >
      <ProductEditor tab={tab} onTabChange={setTab} />
    </AdminPage>
  );
}

function EditProductPage({ productId }: { productId: string }) {
  const { t } = useTranslation();
  const location = useLocation();
  const navigate = useNavigate();
  const failureMessage = useFailureMessage();
  const product = useAdminGetProduct(productId);
  const created = arrivedAfterCreate(location.state);
  const [showCreated] = useState(created);
  // Right after creating, the next steps are images and publishing.
  const [tab, setTab] = useState<ProductTab>(created ? 'images' : 'general');
  /** Bumped by "Yeniden yükle": the forms start again from the reloaded product. */
  const [generation, setGeneration] = useState(0);

  // The notice came with the navigation; drop it so a reload or "back" does not show it again.
  useEffect(() => {
    if (created) {
      void navigate(location.pathname, { replace: true, state: null });
    }
  }, [created, location.pathname, navigate]);

  const reload = () => {
    void product.refetch().then(() => setGeneration((value) => value + 1));
  };

  const back = { to: PRODUCTS_PATH, label: t('adminCatalog.productForm.backToList') };

  if (product.isPending) {
    return (
      <AdminPage title={t('adminCatalog.productEdit.title')} back={back}>
        <LoadingScreen />
      </AdminPage>
    );
  }
  if (product.isError) {
    return (
      <AdminPage title={t('adminCatalog.productEdit.title')} back={back}>
        {hasCode(product.error, 'RESOURCE_NOT_FOUND') ? (
          <ErrorNotice>{t('adminCatalog.productEdit.notFound')}</ErrorNotice>
        ) : (
          <div className="flex flex-col items-start gap-3">
            <ErrorNotice>{failureMessage(product.error)}</ErrorNotice>
            <Button variant="outline" onClick={() => void product.refetch()}>
              {t('common.retry')}
            </Button>
          </div>
        )}
      </AdminPage>
    );
  }

  return (
    <AdminPage
      title={t('adminCatalog.productEdit.title')}
      lead={productTexts(product.data).name}
      action={<HistoryLink type="PRODUCT" id={productId} />}
      back={back}
    >
      {showCreated && <SuccessNotice>{t('adminCatalog.productEdit.created')}</SuccessNotice>}
      <SavedProduct
        key={generation}
        product={product.data}
        tab={tab}
        onTabChange={setTab}
        onReload={reload}
      />
    </AdminPage>
  );
}

/**
 * The active switch and the form of a saved product. Both send the version this admin read
 * (spec F2 §3 "Eşzamanlı düzenleme"): captured when the product was opened or reloaded, then
 * taken only from the answers to their own requests. A background refetch may bring another
 * admin's newer version; sending that with this admin's older values would silently overwrite
 * their change, so the server must see the old version and answer 409.
 */
function SavedProduct({
  product,
  tab,
  onTabChange,
  onReload,
}: {
  product: AdminProductResponse;
  tab: ProductTab;
  onTabChange: (tab: ProductTab) => void;
  onReload: () => void;
}) {
  const [version, setVersion] = useState(product.version);

  return (
    <>
      <ProductActiveSwitch
        product={product}
        version={version}
        onVersion={setVersion}
        onReload={onReload}
      />
      <ProductEditor
        product={product}
        version={version}
        onVersion={setVersion}
        tab={tab}
        onTabChange={onTabChange}
        onReload={onReload}
      />
    </>
  );
}

/** PATCH /products/{id}/active: publishes the product or takes it off the storefront. */
function ProductActiveSwitch({
  product,
  version,
  onVersion,
  onReload,
}: {
  product: AdminProductResponse;
  version: number;
  onVersion: (version: number) => void;
  onReload: () => void;
}) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const setActive = useAdminSetProductActive();
  const switchId = useId();
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [conflict, setConflict] = useState(false);

  const toggle = async (isActive: boolean) => {
    setNotice(null);
    setError(null);
    setConflict(false);
    try {
      const updated = await setActive.mutateAsync({
        id: product.id,
        data: { isActive, version },
      });
      onVersion(updated.version);
      queryClient.setQueryData(getAdminGetProductQueryKey(product.id), updated);
      setNotice(
        updated.isActive
          ? t('adminCatalog.productEdit.activated')
          : t('adminCatalog.productEdit.deactivated'),
      );
      await queryClient.invalidateQueries({ queryKey: getAdminListProductsQueryKey() });
    } catch (failure) {
      if (isConflict(failure)) {
        setConflict(true);
      } else {
        setError(failureMessage(failure));
      }
    }
  };

  return (
    <div className="flex flex-col gap-3">
      <div className="flex items-start gap-3 rounded-card border border-line bg-surface p-4 md:px-6">
        <Switch
          id={switchId}
          className="mt-0.5"
          checked={product.isActive}
          disabled={setActive.isPending}
          aria-describedby={`${switchId}-hint`}
          onCheckedChange={(checked) => void toggle(checked)}
        />
        <div className="flex flex-col gap-0.5">
          <Label htmlFor={switchId}>{t('adminCatalog.productEdit.active')}</Label>
          <p id={`${switchId}-hint`} className="text-label text-muted-foreground">
            {t('adminCatalog.productEdit.activeHint')}
          </p>
        </div>
      </div>
      {notice && <SuccessNotice>{notice}</SuccessNotice>}
      {error && <ErrorNotice>{error}</ErrorNotice>}
      {conflict && <ConflictNotice onReload={onReload} />}
    </div>
  );
}
