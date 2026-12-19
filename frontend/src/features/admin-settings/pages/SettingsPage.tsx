import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import type { ActionNotice } from '@/shared/admin/action';
import { ActionResult } from '@/shared/admin/ActionResult';
import { AdminPage, Panel, PanelTitle } from '@/shared/admin/AdminPage';
import { HistoryLink } from '@/shared/admin/HistoryLink';
import { applyFieldErrors } from '@/shared/api/field-errors';
import {
  getAdminGetShippingSettingsQueryKey,
  useAdminChangeShippingSettings,
  useAdminGetShippingSettings,
} from '@/shared/api/generated/endpoints/admin-settings/admin-settings';
import { getGetCartQueryKey } from '@/shared/api/generated/endpoints/cart/cart';
import { getGetShippingQueryKey } from '@/shared/api/generated/endpoints/shipping/shipping';
import type { ShippingResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { toInputPrice } from '@/shared/lib/price';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { LoadError } from '@/shared/ui/load-error';
import { Skeleton } from '@/shared/ui/skeleton';
import { shippingSchema } from '../schemas';

const FIELDS = ['flatFee', 'freeThreshold'] as const;

const formValues = (settings: ShippingResponse) => ({
  flatFee: toInputPrice(settings.flatFee),
  freeThreshold: toInputPrice(settings.freeThreshold),
});

/** `/admin/ayarlar` (spec F5 §5.7): what shipping costs and from which subtotal on it is free. */
export function SettingsPage() {
  const { t } = useTranslation();
  const settings = useAdminGetShippingSettings({ query: { refetchOnMount: 'always' } });

  return (
    <AdminPage
      title={t('adminSettings.title')}
      lead={t('adminSettings.lead')}
      action={<HistoryLink type="SHIPPING_SETTINGS" />}
    >
      {settings.isPending ? (
        <Skeleton role="status" aria-label={t('common.loading')} className="h-72 rounded-card" />
      ) : settings.data ? (
        <ShippingForm settings={settings.data} />
      ) : (
        <LoadError
          title={t('adminSettings.shipping.loadFailed')}
          error={settings.error}
          onRetry={() => void settings.refetch()}
        />
      )}
    </AdminPage>
  );
}

function ShippingForm({ settings }: { settings: ShippingResponse }) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const errorText = useFieldErrorText();
  const failureMessage = useFailureMessage();
  const change = useAdminChangeShippingSettings();
  const [notice, setNotice] = useState<ActionNotice | null>(null);
  const form = useForm({
    resolver: zodResolver(shippingSchema),
    // Follows what another admin saved meanwhile, except in a field that is being changed here.
    values: formValues(settings),
    resetOptions: { keepDirtyValues: true },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async (data) => {
    setNotice(null);
    try {
      const saved = await change.mutateAsync({ data });
      // What was typed is stored now; without this, reset() would go by resetOptions.
      form.reset(formValues(saved), { keepDirtyValues: false });
      queryClient.setQueryData(getAdminGetShippingSettingsQueryKey(), saved);
      // The storefront in this tab names the new values too.
      void queryClient.invalidateQueries({ queryKey: getGetShippingQueryKey() });
      void queryClient.invalidateQueries({ queryKey: getGetCartQueryKey() });
      setNotice({ tone: 'success', text: t('adminSettings.shipping.saved') });
    } catch (error) {
      if (!applyFieldErrors(error, FIELDS, form.setError)) {
        setNotice({ tone: 'error', text: failureMessage(error) });
      }
    }
  });

  return (
    <Panel aria-labelledby="shipping-settings">
      <div className="flex flex-col gap-1">
        <PanelTitle id="shipping-settings">{t('adminSettings.shipping.title')}</PanelTitle>
        <p className="text-sm text-muted-foreground">{t('adminSettings.shipping.text')}</p>
      </div>
      <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void onSubmit(event)}>
        <ActionResult notice={notice} />
        <div className="grid gap-5 sm:grid-cols-2 sm:gap-4">
          <FormField
            label={t('adminSettings.shipping.flatFee')}
            hint={t('adminSettings.shipping.flatFeeHint')}
            error={errorText(errors.flatFee)}
          >
            {(control) => (
              <Input
                {...control}
                {...form.register('flatFee')}
                inputMode="decimal"
                autoComplete="off"
              />
            )}
          </FormField>
          <FormField
            label={t('adminSettings.shipping.freeThreshold')}
            hint={t('adminSettings.shipping.freeThresholdHint')}
            error={errorText(errors.freeThreshold)}
          >
            {(control) => (
              <Input
                {...control}
                {...form.register('freeThreshold')}
                inputMode="decimal"
                autoComplete="off"
              />
            )}
          </FormField>
        </div>
        <Button type="submit" size="lg" className="self-start" disabled={isSubmitting}>
          {t('adminSettings.shipping.submit')}
        </Button>
      </form>
    </Panel>
  );
}
