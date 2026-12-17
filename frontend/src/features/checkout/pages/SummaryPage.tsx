import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { Lock } from 'lucide-react';
import { useId, useRef, useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { Link, Navigate, useLocation, useNavigate, useSearchParams } from 'react-router';
import { ApiError } from '@/shared/api/api-error';
import { applyFieldErrors, fieldErrorKey, fieldViolations } from '@/shared/api/field-errors';
import {
  getListAddressesQueryKey,
  useListAddresses,
} from '@/shared/api/generated/endpoints/addresses/addresses';
import { getGetCartQueryKey } from '@/shared/api/generated/endpoints/cart/cart';
import { checkout, getGetOrderQueryKey } from '@/shared/api/generated/endpoints/orders/orders';
import type { AddressResponse, CartResponse, CheckoutRequest } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { useCart } from '@/shared/cart/use-cart';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { formatPhone } from '@/shared/lib/phone';
import { OrderLines } from '@/shared/order/OrderLines';
import { OrderTotals } from '@/shared/order/OrderTotals';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { ErrorNotice } from '@/shared/ui/notice';
import { Textarea } from '@/shared/ui/textarea';
import { Agreement } from '../components/Agreement';
import { BackLink } from '../components/BackLink';
import { CheckoutColumns, CheckoutPage, CheckoutSkeleton } from '../components/CheckoutPage';
import { Panel } from '../components/Panel';
import { orderableLines } from '../lib/orderable-lines';
import { ADDRESS_PATH, BILLING_PARAM, cardState, CART_PATH, SHIPPING_PARAM } from '../lib/paths';
import { cardPath } from '@/shared/order/paths';
import { MAX_NOTE, summarySchema, type SummaryValues } from '../lib/summary-schema';

/** The cart is not what the customer was shown: show the new one and ask for the consents again. */
const CART_CHANGED = ['CHECKOUT_TOTAL_CHANGED', 'CART_ITEM_OUT_OF_STOCK', 'CHECKOUT_CART_EMPTY'];

/** `/odeme/ozet`: everything once more, the consents, and the order (Figma "Ödeme · Özet"). */
export function SummaryPage() {
  const { t } = useTranslation();
  const { search } = useLocation();
  const [params] = useSearchParams();
  const { cart, error, retry } = useCart();
  const addresses = useListAddresses();
  const { profile } = useCurrentUser();

  if (cart && orderableLines(cart).length === 0) {
    return <Navigate replace to={CART_PATH} />;
  }

  const find = (id: string | null) => addresses.data?.find((address) => address.id === id);
  const shipping = find(params.get(SHIPPING_PARAM));
  const billing = params.has(BILLING_PARAM) ? find(params.get(BILLING_PARAM)) : shipping;
  if ((addresses.data && (!shipping || !billing)) || profile?.emailVerified === false) {
    return <Navigate replace to={{ pathname: ADDRESS_PATH, search }} />;
  }

  return (
    <CheckoutPage step={2} title={t('checkout.review.title')}>
      {error ? (
        <LoadError title={t('cart.loadFailed')} error={error} onRetry={retry} />
      ) : addresses.isError ? (
        <LoadError
          title={t('checkout.address.loadFailed')}
          error={addresses.error}
          onRetry={() => void addresses.refetch()}
        />
      ) : !cart || !shipping || !billing ? (
        <CheckoutSkeleton />
      ) : (
        <SummaryStep cart={cart} shipping={shipping} billing={billing} email={profile?.email} />
      )}
    </CheckoutPage>
  );
}

type SummaryStepProps = {
  cart: CartResponse;
  shipping: AddressResponse;
  billing: AddressResponse;
  email: string | undefined;
};

function SummaryStep({ cart, shipping, billing, email }: SummaryStepProps) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { search } = useLocation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const fieldErrorText = useFieldErrorText();
  const noteId = useId();
  const [formError, setFormError] = useState<string | null>(null);
  const submitting = useRef(false);
  /** An attempt whose answer never came: repeating it with its key cannot order twice. */
  const unanswered = useRef<{ key: string; body: string } | null>(null);
  const form = useForm({
    resolver: zodResolver(summarySchema),
    defaultValues: {
      customerNote: '',
      preInformationAccepted: false,
      distanceSalesAccepted: false,
    },
  });
  const { errors, isSubmitting } = form.formState;
  const note = useWatch({ control: form.control, name: 'customerNote' });
  const lines = orderableLines(cart);
  const order = { email, shipping, billing, lines, ...cart.summary };
  const addressPath = { pathname: ADDRESS_PATH, search };

  const placeOrder = async ({ customerNote, ...consents }: SummaryValues) => {
    const request: CheckoutRequest = {
      shippingAddressId: shipping.id,
      billingAddressId: billing.id,
      ...(customerNote && { customerNote }),
      ...consents,
      expectedTotal: cart.summary.total,
    };
    const body = JSON.stringify(request);
    const key = unanswered.current?.body === body ? unanswered.current.key : crypto.randomUUID();
    unanswered.current = { key, body };
    setFormError(null);
    try {
      // Not the generated hook: it has no place for a header of each single call.
      const placed = await checkout(request, { headers: { 'Idempotency-Key': key } });
      unanswered.current = null;
      queryClient.setQueryData(getGetOrderQueryKey(placed.number), placed);
      await navigate(cardPath(placed.number), { state: cardState(search) });
    } catch (error) {
      if (!(error instanceof ApiError)) {
        setFormError(failureMessage(error));
        return;
      }
      unanswered.current = null;
      if (error.code && CART_CHANGED.includes(error.code)) {
        form.setValue('preInformationAccepted', false);
        form.setValue('distanceSalesAccepted', false);
        await queryClient.invalidateQueries({ queryKey: getGetCartQueryKey() });
      }
      const addressGone = fieldViolations(error).find(({ field }) => field.endsWith('AddressId'));
      if (addressGone) {
        setFormError(t(fieldErrorKey(addressGone.code)));
        // Without it in the list the page goes back to the address step.
        await queryClient.invalidateQueries({ queryKey: getListAddressesQueryKey() });
        return;
      }
      const onFields = applyFieldErrors(
        error,
        ['customerNote', 'preInformationAccepted', 'distanceSalesAccepted'],
        form.setError,
      );
      if (!onFields) {
        setFormError(failureMessage(error));
      }
    }
  };

  return (
    <form
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        if (submitting.current) {
          return;
        }
        submitting.current = true;
        void form
          .handleSubmit(placeOrder)(event)
          .finally(() => {
            submitting.current = false;
          });
      }}
    >
      <CheckoutColumns
        main={
          <>
            <Panel title={t('checkout.review.addresses')}>
              <div className="grid gap-4 md:grid-cols-2">
                <AddressBlock
                  label={t('checkout.review.shipping')}
                  changeLabel={t('checkout.review.changeShipping')}
                  changeTo={addressPath}
                  title={shipping.title}
                  person={t('checkout.address.person', {
                    name: shipping.fullName,
                    phone: formatPhone(shipping.phone),
                  })}
                  address={shipping}
                />
                <AddressBlock
                  label={t('checkout.review.billing')}
                  changeLabel={t('checkout.review.changeBilling')}
                  changeTo={addressPath}
                  title={
                    billing.id === shipping.id ? t('checkout.review.billingSame') : billing.title
                  }
                  person={t('checkout.review.billingPerson', { name: billing.fullName })}
                  address={billing}
                />
              </div>
            </Panel>
            <Panel
              title={t('checkout.review.items', { count: lines.length })}
              action={
                <Link to={CART_PATH} className="link-text text-sm">
                  {t('checkout.review.editCart')}
                </Link>
              }
            >
              <OrderLines size="md" lines={lines} />
            </Panel>
            <Panel title={t('checkout.review.note')} lead={t('checkout.review.noteLead')}>
              <div className="flex flex-col gap-1.5">
                <Textarea
                  {...form.register('customerNote')}
                  aria-label={t('checkout.review.note')}
                  aria-invalid={errors.customerNote ? true : undefined}
                  aria-describedby={noteId}
                  maxLength={MAX_NOTE}
                  placeholder={t('checkout.review.notePlaceholder')}
                  className="min-h-28 rounded-control bg-surface px-3.5 py-3 text-base md:text-base"
                />
                <div id={noteId} className="flex justify-between gap-4 text-[0.8125rem]">
                  <p className="text-danger">{fieldErrorText(errors.customerNote)}</p>
                  <p className="text-muted-foreground">
                    {t('checkout.review.noteCount', { count: note.length, max: MAX_NOTE })}
                  </p>
                </div>
              </div>
            </Panel>
          </>
        }
        side={
          <>
            <Panel tone="cream" title={t('checkout.summary.title')}>
              <OrderTotals {...cart.summary} />
              <fieldset className="flex flex-col gap-3 border-t border-line pt-4">
                <legend className="sr-only">{t('checkout.review.agreements')}</legend>
                <Agreement
                  control={form.control}
                  name="preInformationAccepted"
                  document="preInformation"
                  order={order}
                />
                <Agreement
                  control={form.control}
                  name="distanceSalesAccepted"
                  document="distanceSales"
                  order={order}
                />
              </fieldset>
              {formError && <ErrorNotice>{formError}</ErrorNotice>}
              <Button type="submit" size="lg" disabled={isSubmitting}>
                {t(isSubmitting ? 'checkout.review.confirming' : 'checkout.review.confirm')}
              </Button>
              <p className="flex items-start gap-2 text-[0.8125rem] text-muted-foreground">
                <Lock aria-hidden="true" className="mt-0.5 size-4 shrink-0" />
                {t('checkout.review.secureNote')}
              </p>
            </Panel>
            <BackLink to={`${ADDRESS_PATH}${search}`}>
              {t('checkout.review.backToAddress')}
            </BackLink>
          </>
        }
      />
    </form>
  );
}

type AddressBlockProps = {
  label: string;
  changeLabel: string;
  changeTo: { pathname: string; search: string };
  title: string;
  person: string;
  address: AddressResponse;
};

function AddressBlock({ label, changeLabel, changeTo, title, person, address }: AddressBlockProps) {
  const { t } = useTranslation();
  return (
    <section
      aria-label={label}
      className="flex min-w-0 flex-col gap-1 rounded-[16px] border border-line bg-paper p-4"
    >
      <div className="flex items-center justify-between gap-3">
        <h3 className="eyebrow font-sans">{label}</h3>
        <Link to={changeTo} aria-label={changeLabel} className="link-text text-sm">
          {t('checkout.review.change')}
        </Link>
      </div>
      <p className="font-semibold break-words text-ink">{title}</p>
      <p className="text-sm break-words text-muted-foreground">{person}</p>
      <p className="text-control break-words text-ink">
        {t('checkout.address.full', {
          line: address.addressLine,
          district: address.districtName,
          city: address.cityName,
        })}
      </p>
    </section>
  );
}
