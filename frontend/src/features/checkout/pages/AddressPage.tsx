import { ArrowRight, Plus } from 'lucide-react';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { createSearchParams, Link, Navigate, useSearchParams } from 'react-router';
import { MAX_ADDRESSES } from '@/shared/address/address-schema';
import { AddressForm } from '@/shared/address/AddressForm';
import { useListAddresses } from '@/shared/api/generated/endpoints/addresses/addresses';
import type { AddressResponse, CartResponse } from '@/shared/api/generated/model';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { useCart } from '@/shared/cart/use-cart';
import { OrderLines } from '@/shared/order/OrderLines';
import { OrderTotals } from '@/shared/order/OrderTotals';
import { Button } from '@/shared/ui/button';
import { Checkbox } from '@/shared/ui/checkbox';
import { LoadError } from '@/shared/ui/load-error';
import { AddressPicker } from '../components/AddressPicker';
import { BackLink } from '../components/BackLink';
import { CheckoutColumns, CheckoutPage, CheckoutSkeleton } from '../components/CheckoutPage';
import { EmailUnverifiedNotice } from '../components/EmailUnverifiedNotice';
import { Panel } from '../components/Panel';
import { orderableLines } from '../lib/orderable-lines';
import { BILLING_PARAM, CART_PATH, SHIPPING_PARAM, SUMMARY_PATH } from '../lib/paths';

/** `/odeme/adres`: where to send the order and the invoice (Figma "Ödeme · Adres"). */
export function AddressPage() {
  const { t } = useTranslation();
  const noticeId = useId();
  const { cart, error, retry } = useCart();
  const addresses = useListAddresses();
  const { profile } = useCurrentUser();
  const unverified = profile !== undefined && !profile.emailVerified;

  if (cart && orderableLines(cart).length === 0) {
    return <Navigate replace to={CART_PATH} />;
  }

  return (
    <CheckoutPage
      step={1}
      title={t('checkout.address.title')}
      notice={unverified && <EmailUnverifiedNotice id={noticeId} email={profile.email} />}
    >
      {error ? (
        <LoadError title={t('cart.loadFailed')} error={error} onRetry={retry} />
      ) : addresses.isError ? (
        <LoadError
          title={t('checkout.address.loadFailed')}
          error={addresses.error}
          onRetry={() => void addresses.refetch()}
        />
      ) : !cart || !addresses.data ? (
        <CheckoutSkeleton />
      ) : (
        <AddressStep
          cart={cart}
          addresses={addresses.data}
          blockedBy={unverified ? noticeId : undefined}
        />
      )}
    </CheckoutPage>
  );
}

type AddressStepProps = {
  cart: CartResponse;
  addresses: AddressResponse[];
  /** The id of the text that says why the customer cannot go on. */
  blockedBy: string | undefined;
};

/** Which address the form is open for, and whether it is to be the billing address. */
type OpenForm = { address?: AddressResponse; forBilling: boolean };

function AddressStep({ cart, addresses, blockedBy }: AddressStepProps) {
  const { t } = useTranslation();
  const billingSameId = useId();
  const missingId = useId();
  const [params, setParams] = useSearchParams();
  const [openForm, setOpenForm] = useState<OpenForm | null>(null);
  const find = (id: string | null) => addresses.find((address) => address.id === id);

  const shipping =
    find(params.get(SHIPPING_PARAM)) ??
    addresses.find((address) => address.isDefault) ??
    addresses[0];
  const separateBilling = params.has(BILLING_PARAM);
  const billing = separateBilling ? (find(params.get(BILLING_PARAM)) ?? shipping) : shipping;

  const choose = (param: string, id: string | null) =>
    setParams(
      (current) => {
        const next = new URLSearchParams(current);
        if (id === null) {
          next.delete(param);
        } else {
          next.set(param, id);
        }
        return next;
      },
      { replace: true, preventScrollReset: true },
    );

  // Without an address there is nothing to choose from: the form is the only way on.
  const form = addresses.length === 0 ? { forBilling: false } : openForm;
  const full = addresses.length >= MAX_ADDRESSES;
  const summaryPath =
    shipping &&
    `${SUMMARY_PATH}?${createSearchParams({
      [SHIPPING_PARAM]: shipping.id,
      ...(separateBilling && billing && { [BILLING_PARAM]: billing.id }),
    }).toString()}`;
  const blocked = blockedBy ?? (summaryPath ? undefined : missingId);

  return (
    <CheckoutColumns
      main={
        <>
          <Panel title={t('checkout.address.heading')} lead={t('checkout.address.lead')}>
            {addresses.length === 0 ? (
              <p className="rounded-[16px] border border-dashed border-line bg-paper p-4 text-control text-muted-foreground">
                {t('checkout.address.empty')}
              </p>
            ) : (
              <AddressPicker
                label={t('checkout.address.heading')}
                name="shipping"
                addresses={addresses}
                selectedId={shipping?.id}
                onSelect={(id) => choose(SHIPPING_PARAM, id)}
                onEdit={(address) => setOpenForm({ address, forBilling: false })}
              />
            )}
            {shipping && billing && (
              <div className="flex items-start gap-3 rounded-[16px] bg-cream p-4">
                <Checkbox
                  id={billingSameId}
                  checked={!separateBilling}
                  onCheckedChange={(same) =>
                    choose(BILLING_PARAM, same === true ? null : shipping.id)
                  }
                  className="mt-0.5"
                />
                <div className="flex min-w-0 flex-col gap-1">
                  <label htmlFor={billingSameId} className="text-control text-ink">
                    {t('checkout.address.billingSame')}
                  </label>
                  <p className="text-sm break-words text-muted-foreground">
                    {t('checkout.address.billingNote', {
                      title: billing.title,
                      name: billing.fullName,
                    })}
                  </p>
                </div>
              </div>
            )}
          </Panel>

          {separateBilling && billing && (
            <Panel
              title={t('checkout.address.billingHeading')}
              lead={t('checkout.address.billingLead')}
            >
              <AddressPicker
                label={t('checkout.address.billingHeading')}
                name="billing"
                addresses={addresses}
                selectedId={billing.id}
                onSelect={(id) => choose(BILLING_PARAM, id)}
                onEdit={(address) => setOpenForm({ address, forBilling: true })}
              />
            </Panel>
          )}

          {form ? (
            <Panel
              key={form.address?.id ?? 'new'}
              focusOnMount={openForm !== null}
              title={t(form.address ? 'checkout.address.editTitle' : 'checkout.address.new')}
              lead={t(form.address ? 'checkout.address.editLead' : 'checkout.address.newLead')}
            >
              <AddressForm
                address={form.address}
                submitLabel={t('checkout.address.save')}
                onSaved={(saved) => {
                  choose(form.forBilling ? BILLING_PARAM : SHIPPING_PARAM, saved.id);
                  setOpenForm(null);
                }}
                cancel={
                  addresses.length > 0 && (
                    <Button
                      type="button"
                      variant="outline"
                      size="lg"
                      onClick={() => setOpenForm(null)}
                    >
                      {t('account.addresses.form.cancel')}
                    </Button>
                  )
                }
              />
            </Panel>
          ) : (
            <Panel
              title={t('checkout.address.new')}
              lead={t(full ? 'account.addresses.limitReached' : 'checkout.address.newLead')}
              action={
                <Button
                  size="lg"
                  variant="outline"
                  disabled={full}
                  onClick={() => setOpenForm({ forBilling: false })}
                >
                  <Plus aria-hidden="true" data-icon="inline-start" />
                  {t('checkout.address.open')}
                </Button>
              }
            />
          )}
        </>
      }
      side={
        <>
          <Panel tone="cream" title={t('checkout.summary.title')}>
            <OrderLines lines={orderableLines(cart)} />
            <div className="border-t border-line pt-4">
              <OrderTotals {...cart.summary} />
            </div>
            {shipping ? (
              <p className="rounded-control bg-paper p-3 text-sm break-words text-muted-foreground">
                {t('checkout.summary.deliveryTo', {
                  place: t('checkout.address.place', {
                    title: shipping.title,
                    district: shipping.districtName,
                    city: shipping.cityName,
                  }),
                })}
              </p>
            ) : (
              <p id={missingId} className="text-sm text-muted-foreground">
                {t('checkout.address.chooseFirst')}
              </p>
            )}
            {summaryPath && !blocked ? (
              <Button asChild size="lg">
                <Link to={summaryPath}>
                  {t('checkout.address.continue')}
                  <ArrowRight aria-hidden="true" data-icon="inline-end" />
                </Link>
              </Button>
            ) : (
              <Button size="lg" disabled aria-describedby={blocked}>
                {t('checkout.address.continue')}
                <ArrowRight aria-hidden="true" data-icon="inline-end" />
              </Button>
            )}
          </Panel>
          <BackLink to={CART_PATH}>{t('checkout.backToCart')}</BackLink>
        </>
      }
    />
  );
}
