import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { CreditCard, Lock, TriangleAlert } from 'lucide-react';
import { type ChangeEvent, type ReactNode, useLayoutEffect, useRef, useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { ApiError } from '@/shared/api/api-error';
import { fieldViolations } from '@/shared/api/field-errors';
import { getGetOrderQueryKey } from '@/shared/api/generated/endpoints/orders/orders';
import { startPayment } from '@/shared/api/generated/endpoints/payments/payments';
import type { OrderResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { formatPrice } from '@/shared/lib/money';
import { cn } from '@/shared/lib/utils';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import {
  cardBrand,
  cardSchema,
  digitsOf,
  formatCardNumber,
  formatCvc,
  formatExpiry,
  parseExpiry,
} from '../lib/card';
import { openBankPage } from '../lib/open-bank-page';
import { Panel } from './Panel';

const BRANDS = ['VISA', 'MASTERCARD', 'TROY', 'AMEX'] as const;
const EMPTY = { cardHolderName: '', cardNumber: '', expiry: '', cvc: '' };

/** The API's field for each of the form's; the form has the expiry date in one. */
const FORM_FIELD: Record<string, keyof typeof EMPTY> = {
  cardHolderName: 'cardHolderName',
  cardNumber: 'cardNumber',
  expireMonth: 'expiry',
  expireYear: 'expiry',
  cvc: 'cvc',
};

/** Formats what was typed and keeps the caret behind the digit it was behind. */
function reformat(event: ChangeEvent<HTMLInputElement>, format: (text: string) => string) {
  const input = event.target;
  const caret = input.selectionStart ?? input.value.length;
  const atEnd = caret === input.value.length;
  const digitsBefore = digitsOf(input.value.slice(0, caret)).length;
  input.value = format(input.value);
  if (atEnd) {
    return;
  }
  let position = 0;
  for (let seen = 0; position < input.value.length && seen < digitsBefore; position++) {
    if (/\d/.test(input.value[position]!)) {
      seen++;
    }
  }
  input.setSelectionRange(position, position);
}

type CardFormProps = {
  order: OrderResponse;
  /** The way out beside the button; not while the bank is being asked. */
  cancel: (busy: boolean) => ReactNode;
};

/**
 * The card (Figma "Kart formu"). Its fields live in this form's memory only: not in a store, the
 * query caches, the address bar or a log (spec F4 §9), and they are cleared once sent.
 */
export function CardForm({ order, cancel }: CardFormProps) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const fieldErrorText = useFieldErrorText();
  const [failure, setFailure] = useState<string | null>(null);
  // The browser still shows this page until the bank's has arrived.
  const [leaving, setLeaving] = useState(false);
  const submitting = useRef(false);
  const request = useRef<AbortController | null>(null);
  const form = useForm({ resolver: zodResolver(cardSchema), defaultValues: EMPTY });
  const { errors, isSubmitting } = form.formState;
  const busy = isSubmitting || leaving;
  const brand = cardBrand(useWatch({ control: form.control, name: 'cardNumber' }));
  const { lastFailure } = order.payment;
  const shownFailure = failure ?? (lastFailure && t(`paymentFailure.${lastFailure}`));

  // Whoever has left the page must not be taken to the bank by a late answer. A layout effect ends with the form; a
  // plain one only a moment later, in which the answer could still arrive.
  useLayoutEffect(() => () => request.current?.abort(), []);

  const pay = async ({ cardHolderName, cardNumber, expiry, cvc }: typeof EMPTY) => {
    const { month, year } = parseExpiry(expiry)!;
    const controller = new AbortController();
    request.current = controller;
    setFailure(null);
    try {
      // Not the generated hook: a mutation keeps its variables, here the card, in a cache.
      const { threeDsHtml } = await startPayment(
        order.number,
        { cardHolderName, cardNumber, expireMonth: month, expireYear: year, cvc },
        { headers: { 'Idempotency-Key': crypto.randomUUID() }, signal: controller.signal },
      );
      if (controller.signal.aborted) {
        return;
      }
      form.reset(EMPTY);
      if (openBankPage(threeDsHtml)) {
        setLeaving(true);
      } else {
        setFailure(t('checkout.card.notStarted'));
      }
    } catch (error) {
      if (controller.signal.aborted) {
        return;
      }
      const violations = fieldViolations(error).filter(({ field }) => field in FORM_FIELD);
      if (violations.length > 0) {
        violations.forEach(({ field, code }, index) =>
          form.setError(
            FORM_FIELD[field]!,
            { type: 'server', message: code },
            { shouldFocus: index === 0 },
          ),
        );
        return;
      }
      form.reset(EMPTY);
      setFailure(failureMessage(error));
      if (!(error instanceof ApiError) || error.status === 409) {
        // Perhaps the order is not waiting for a card any more; the page shows what it is doing.
        void queryClient.invalidateQueries({ queryKey: getGetOrderQueryKey(order.number) });
      }
    }
  };

  const number = form.register('cardNumber');
  const expiry = form.register('expiry');
  const cvc = form.register('cvc');

  return (
    <Panel
      title={t('checkout.card.heading')}
      lead={t('checkout.card.lead')}
      action={
        <p className="inline-flex items-center gap-1.5 rounded-full bg-sage px-2.5 py-1.5 text-[0.8125rem] font-semibold text-forest">
          <Lock aria-hidden="true" className="size-4" />
          {t('checkout.card.secure')}
        </p>
      }
    >
      <form
        className="flex flex-col gap-5"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          if (submitting.current || leaving) {
            return;
          }
          submitting.current = true;
          void form
            .handleSubmit(pay)(event)
            .finally(() => {
              submitting.current = false;
            });
        }}
      >
        {shownFailure && (
          <div
            role="alert"
            className="flex items-start gap-3.5 rounded-[16px] border-[1.5px] border-danger bg-danger/5 p-4"
          >
            <span
              aria-hidden="true"
              className="flex size-9 shrink-0 items-center justify-center rounded-full bg-danger text-white"
            >
              <TriangleAlert className="size-4.5" />
            </span>
            <div className="flex min-w-0 flex-col gap-1">
              <p className="text-[1.0625rem] font-semibold text-danger">
                {t('checkout.card.failedTitle')}
              </p>
              <p className="text-control text-ink">{shownFailure}</p>
            </div>
          </div>
        )}
        <FormField label={t('checkout.card.holder')} error={fieldErrorText(errors.cardHolderName)}>
          {(control) => (
            <Input
              {...control}
              {...form.register('cardHolderName')}
              autoComplete="cc-name"
              autoCapitalize="characters"
              spellCheck={false}
              maxLength={100}
            />
          )}
        </FormField>
        <FormField label={t('checkout.card.number')} error={fieldErrorText(errors.cardNumber)}>
          {(control) => (
            <div className="relative">
              <CreditCard
                aria-hidden="true"
                className="pointer-events-none absolute top-1/2 left-3.5 size-5 -translate-y-1/2 text-muted-foreground"
                strokeWidth={1.75}
              />
              <Input
                {...control}
                {...number}
                onChange={(event) => {
                  reformat(event, formatCardNumber);
                  return number.onChange(event);
                }}
                autoComplete="cc-number"
                inputMode="numeric"
                placeholder={t('checkout.card.numberPlaceholder')}
                className="pl-11 sm:pr-40"
              />
              {/* No room for it on a phone; the list of accepted cards below marks it too. */}
              {brand && (
                <span className="pointer-events-none absolute top-1/2 right-3.5 hidden -translate-y-1/2 text-sm font-semibold text-ink sm:block">
                  {t(`order.cardBrand.${brand}`)}
                </span>
              )}
            </div>
          )}
        </FormField>
        <div className="grid grid-cols-2 items-start gap-3 sm:gap-4">
          <FormField label={t('checkout.card.expiry')} error={fieldErrorText(errors.expiry)}>
            {(control) => (
              <Input
                {...control}
                {...expiry}
                onChange={(event) => {
                  reformat(event, formatExpiry);
                  return expiry.onChange(event);
                }}
                autoComplete="cc-exp"
                inputMode="numeric"
                placeholder={t('checkout.card.expiryPlaceholder')}
              />
            )}
          </FormField>
          <FormField
            label={t('checkout.card.cvc')}
            hint={t(brand === 'AMEX' ? 'checkout.card.cvcHintAmex' : 'checkout.card.cvcHint')}
            error={fieldErrorText(errors.cvc)}
          >
            {(control) => (
              <Input
                {...control}
                {...cvc}
                onChange={(event) => {
                  reformat(event, (text) => formatCvc(text, form.getValues('cardNumber')));
                  return cvc.onChange(event);
                }}
                autoComplete="cc-csc"
                inputMode="numeric"
                // Dots without type="password", which password managers would offer to save.
                className="[-webkit-text-security:disc]"
              />
            )}
          </FormField>
        </div>
        <div className="flex flex-wrap items-center gap-2 text-[0.8125rem] text-muted-foreground">
          <p>{t('checkout.card.accepted')}</p>
          <ul className="flex flex-wrap gap-2">
            {BRANDS.map((candidate) => (
              <li
                key={candidate}
                className={cn(
                  'rounded-[6px] border bg-paper px-2 py-0.5 text-label font-semibold',
                  candidate === brand ? 'border-focus text-ink' : 'border-line',
                )}
              >
                {t(`order.cardBrand.${candidate}`)}
              </li>
            ))}
          </ul>
        </div>
        <div className="flex flex-col gap-3 sm:flex-row">
          <Button type="submit" size="lg" className="sm:flex-1" disabled={busy}>
            <Lock aria-hidden="true" data-icon="inline-start" />
            {busy
              ? t('checkout.card.paying')
              : t('checkout.card.pay', { amount: formatPrice(order.grandTotal) })}
          </Button>
          {cancel(busy)}
        </div>
        <p className="text-[0.8125rem] text-muted-foreground">{t('checkout.card.redirectNote')}</p>
      </form>
    </Panel>
  );
}
