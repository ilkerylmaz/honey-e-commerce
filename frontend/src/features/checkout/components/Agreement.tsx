import { type ReactNode, useId, useState } from 'react';
import { type Control, useController } from 'react-hook-form';
import { Trans, useTranslation } from 'react-i18next';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { Button } from '@/shared/ui/button';
import { Checkbox } from '@/shared/ui/checkbox';
import { Dialog, DialogClose, DialogContent, DialogTitle } from '@/shared/ui/dialog';
import type { SummaryInput, SummaryValues } from '../lib/summary-schema';
import { LegalDocument, type LegalDocumentName, type LegalOrder } from './LegalDocument';

type AgreementProps = {
  control: Control<SummaryInput, unknown, SummaryValues>;
  name: 'preInformationAccepted' | 'distanceSalesAccepted';
  document: LegalDocumentName;
  order: LegalOrder;
};

const LABELS = {
  preInformation: 'checkout.review.acceptPreInformation',
  distanceSales: 'checkout.review.acceptDistanceSales',
} as const;

/** `children` comes from `Trans`. */
function AcceptLabel({ htmlFor, children }: { htmlFor: string; children?: ReactNode }) {
  return (
    <label htmlFor={htmlFor} className="cursor-pointer">
      {children}
    </label>
  );
}

/** "… okudum ve onaylıyorum", with the document for this very order behind its name. */
export function Agreement({ control, name, document, order }: AgreementProps) {
  const { t } = useTranslation();
  const id = useId();
  const labelId = `${id}-label`;
  const errorId = `${id}-error`;
  const fieldErrorText = useFieldErrorText();
  const [open, setOpen] = useState(false);
  const {
    field: { ref, value, onChange, onBlur },
    fieldState,
  } = useController({ control, name });

  return (
    <div className="flex items-start gap-3">
      <Checkbox
        id={id}
        ref={ref}
        name={name}
        checked={value}
        onCheckedChange={(checked) => onChange(checked === true)}
        onBlur={onBlur}
        aria-labelledby={labelId}
        aria-invalid={fieldState.error ? true : undefined}
        aria-describedby={fieldState.error ? errorId : undefined}
        className="mt-0.5"
      />
      <div className="min-w-0 text-control text-ink">
        {/* The button stands beside the label: a label may not hold a second control. */}
        <p id={labelId}>
          <Trans
            t={t}
            i18nKey={LABELS[document]}
            components={{
              doc: (
                <button
                  type="button"
                  className="link-text relative inline text-left"
                  onClick={() => setOpen(true)}
                />
              ),
              accept: <AcceptLabel htmlFor={id} />,
            }}
          />
        </p>
        {fieldState.error && (
          <p id={errorId} className="text-sm text-danger">
            {fieldErrorText(fieldState.error)}
          </p>
        )}
      </div>
      <Dialog open={open} onOpenChange={setOpen}>
        <DialogContent
          showCloseButton={false}
          aria-describedby={undefined}
          className="flex max-h-[85svh] flex-col gap-4 rounded-card p-5 sm:max-w-2xl md:p-6"
        >
          <DialogTitle className="text-[1.75rem] leading-[1.1] font-normal text-ink">
            {t(`legal.${document}.title`)}
          </DialogTitle>
          {/* Focusable, so that the keyboard can scroll it. */}
          {/* eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex */}
          <div tabIndex={0} className="min-h-0 overflow-y-auto pr-2">
            <LegalDocument name={document} order={order} />
          </div>
          <DialogClose asChild>
            <Button size="lg" variant="outline" className="self-end">
              {t('common.close')}
            </Button>
          </DialogClose>
        </DialogContent>
      </Dialog>
    </div>
  );
}
