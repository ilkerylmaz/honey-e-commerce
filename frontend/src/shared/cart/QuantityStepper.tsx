import { Minus, Plus } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { cn } from '@/shared/lib/utils';
import { Button } from '@/shared/ui/button';
import { MAX_QUANTITY } from './guest-cart-store';

type QuantityStepperProps = {
  value: number;
  onChange: (value: number) => void;
  /** What is counted, for screen readers. */
  label: string;
  disabled?: boolean;
  className?: string;
};

/** "− 1 +" (Figma), from 1 to the limit per line. */
export function QuantityStepper({
  value,
  onChange,
  label,
  disabled = false,
  className,
}: QuantityStepperProps) {
  const { t } = useTranslation();
  const steps = [
    { name: t('cart.quantity.decrease'), icon: Minus, next: value - 1, atLimit: value <= 1 },
    {
      name: t('cart.quantity.increase'),
      icon: Plus,
      next: value + 1,
      atLimit: value >= MAX_QUANTITY,
    },
  ].map(({ name, icon: Icon, next, atLimit }) => (
    <Button
      key={name}
      type="button"
      variant="ghost"
      size="icon"
      className="h-full w-11 aria-disabled:opacity-40"
      disabled={disabled}
      // Not `disabled` at a limit: the button would lose the focus it was pressed with.
      aria-disabled={atLimit || undefined}
      aria-label={name}
      onClick={() => {
        if (!atLimit) {
          onChange(next);
        }
      }}
    >
      <Icon aria-hidden="true" />
    </Button>
  ));

  return (
    <div
      role="group"
      aria-label={label}
      className={cn(
        'inline-flex h-12 items-center rounded-control border border-line bg-surface',
        className,
      )}
    >
      {steps[0]}
      <span
        aria-live="polite"
        className={cn(
          'w-8 text-center text-control font-semibold text-ink',
          disabled && 'opacity-50',
        )}
      >
        {value}
      </span>
      {steps[1]}
    </div>
  );
}
